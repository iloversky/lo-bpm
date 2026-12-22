import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/legacy', () => ({
  LEGACY_SUCCESS: 'success',
  joinModelIdAndName: vi.fn(),
  checkModelStat: vi.fn(),
  exportModel: vi.fn()
}))

vi.mock('@/api/designer', () => ({ exportDesignerModel: vi.fn() }))

vi.mock('@/utils/download', () => ({
  triggerBlobDownload: vi.fn()
}))

import { checkModelStat, exportModel, joinModelIdAndName } from '@/api/legacy'
import { exportDesignerModel } from '@/api/designer'
import { triggerBlobDownload } from '@/utils/download'
import { EXPORT_STAT_ERROR, useModelExport } from './useModelExport'

const mockedJoin = vi.mocked(joinModelIdAndName)
const mockedCheckStat = vi.mocked(checkModelStat)
const mockedExport = vi.mocked(exportModel)
const mockedDownload = vi.mocked(triggerBlobDownload)
const mockedDesignerExport = vi.mocked(exportDesignerModel)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '1',
    instCount: '0',
    instId: null,
    defId: 'demo:1:1',
    ...overrides
  }
}

describe('useModelExport', () => {
  const blob = new Blob(['<definitions/>'])

  beforeEach(() => {
    vi.resetAllMocks()
    mockedJoin.mockImplementation((id, name) => `${id}:${name}`)
    mockedCheckStat.mockResolvedValue('success')
    mockedExport.mockResolvedValue({ blob, filename: '报销流程.bpmn' })
  })

  it('校验通过后导出并触发下载，返回文件名', async () => {
    const s = useModelExport()

    const filename = await s.exportFlow(makeRow())

    expect(mockedJoin).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedCheckStat).toHaveBeenCalledWith('41:报销流程', true, false)
    expect(mockedExport).toHaveBeenCalledWith('41:报销流程', '报销流程')
    expect(mockedDownload).toHaveBeenCalledWith(blob, '报销流程.bpmn')
    expect(filename).toBe('报销流程.bpmn')
    expect(s.submitting.value).toBe(false)
  })

  it('新版 bpmn2 模型走新版导出接口，不调用旧校验与旧导出', async () => {
    mockedDesignerExport.mockResolvedValueOnce({ blob, filename: '报销流程.bpmn20.xml' })
    const s = useModelExport()
    const filename = await s.exportFlow(makeRow({ category: 'bpmn2' }))
    expect(mockedDesignerExport).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedCheckStat).not.toHaveBeenCalled()
    expect(mockedExport).not.toHaveBeenCalled()
    expect(mockedDownload).toHaveBeenCalledWith(blob, '报销流程.bpmn20.xml')
    expect(filename).toBe('报销流程.bpmn20.xml')
  })
  it('状态校验返回中文错误时原样抛出，不导出也不触发下载', async () => {
    mockedCheckStat.mockResolvedValueOnce('该流程不存在，操作失败！')
    const s = useModelExport()

    await expect(s.exportFlow(makeRow())).rejects.toThrow('该流程不存在，操作失败！')

    expect(mockedExport).not.toHaveBeenCalled()
    expect(mockedDownload).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('状态校验返回空串时用兜底文案，不静默成功', async () => {
    mockedCheckStat.mockResolvedValueOnce('')
    const s = useModelExport()

    await expect(s.exportFlow(makeRow())).rejects.toThrow(EXPORT_STAT_ERROR)
    expect(mockedExport).not.toHaveBeenCalled()
  })

  it('导出请求失败时向上抛出并复位 submitting，不触发下载', async () => {
    mockedExport.mockRejectedValueOnce(new Error('导出失败，未获取到流程定义文件'))
    const s = useModelExport()

    await expect(s.exportFlow(makeRow())).rejects.toThrow('导出失败，未获取到流程定义文件')

    expect(mockedDownload).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })
})

