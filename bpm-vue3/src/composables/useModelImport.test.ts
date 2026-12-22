import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/legacy', () => ({
  IMPORT_MAX_FILE_SIZE: 10 * 1024 * 1024
}))

vi.mock('@/api/designer', () => ({
  importDesignerModel: vi.fn()
}))

import { importDesignerModel } from '@/api/designer'
import {
  IMPORT_EXT_ERROR,
  IMPORT_FILE_REQUIRED,
  IMPORT_SIZE_ERROR,
  IMPORT_SYSTEM_REQUIRED,
  useModelImport,
  validateImportFileName
} from './useModelImport'

const mockedImport = vi.mocked(importDesignerModel)

function makeFile(name = '报销流程.bpmn', size = 100): File {
  return { name, size, text: vi.fn().mockResolvedValue('<definitions/>') } as unknown as File
}

describe('validateImportFileName', () => {
  it('接受 .bpmn 与 .bpmn20.xml', () => {
    expect(validateImportFileName('报销流程.bpmn')).toBeNull()
    expect(validateImportFileName('报销流程.bpmn20.xml')).toBeNull()
  })

  it('拒绝空名、路径分隔符与非法扩展名', () => {
    expect(validateImportFileName('')).toBe(IMPORT_FILE_REQUIRED)
    expect(validateImportFileName('   ')).toBe(IMPORT_FILE_REQUIRED)
    expect(validateImportFileName('dir/报销流程.bpmn')).toBe(IMPORT_EXT_ERROR)
    expect(validateImportFileName('dir\\报销流程.bpmn')).toBe(IMPORT_EXT_ERROR)
    expect(validateImportFileName('报销流程.xml')).toBe(IMPORT_EXT_ERROR)
    expect(validateImportFileName('报销流程.bpmn.exe')).toBe(IMPORT_EXT_ERROR)
  })
})

describe('useModelImport', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedImport.mockResolvedValue(88)
  })

  it('未选系统别时提示且不发请求', async () => {
    const s = useModelImport()
    await expect(s.submit('', makeFile())).rejects.toThrow(IMPORT_SYSTEM_REQUIRED)
    expect(mockedImport).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('未选文件时提示且不发请求', async () => {
    const s = useModelImport()
    await expect(s.submit('4', null)).rejects.toThrow(IMPORT_FILE_REQUIRED)
    expect(mockedImport).not.toHaveBeenCalled()
  })

  it('扩展名不合规时本地拦截', async () => {
    const s = useModelImport()
    await expect(s.submit('4', makeFile('报销流程.xml'))).rejects.toThrow(IMPORT_EXT_ERROR)
    expect(mockedImport).not.toHaveBeenCalled()
  })

  it('文件超过 10MB 时本地拦截', async () => {
    const s = useModelImport()
    await expect(s.submit('4', makeFile('报销流程.bpmn', 10 * 1024 * 1024 + 1))).rejects.toThrow(IMPORT_SIZE_ERROR)
    expect(mockedImport).not.toHaveBeenCalled()
  })

  it('预校验通过后调用新版导入接口并落 bpmn2', async () => {
    const s = useModelImport()
    const file = makeFile('报销流程.bpmn20.xml')
    const result = await s.submit('4', file)
    expect(mockedImport).toHaveBeenCalledWith({
      name: '报销流程',
      fileName: '报销流程.bpmn20.xml',
      systemId: 4,
      xml: '<definitions/>'
    })
    expect(result).toBe('导入成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('请求层抛中文错误时原样抛出并复位 submitting', async () => {
    mockedImport.mockRejectedValueOnce(new Error('流程名称已存在：报销流程'))
    const s = useModelImport()
    await expect(s.submit('4', makeFile())).rejects.toThrow('流程名称已存在：报销流程')
    expect(s.submitting.value).toBe(false)
  })
})
