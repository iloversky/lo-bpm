import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('@/api/legacy', () => ({ LEGACY_SUCCESS: 'success', checkDupProcName: vi.fn() }))
vi.mock('@/api/designer', () => ({
  createDesignerModel: vi.fn(), getDesignerModelXml: vi.fn(), saveDesignerModelXml: vi.fn()
}))

import { LEGACY_SUCCESS, checkDupProcName } from '@/api/legacy'
import { createDesignerModel, getDesignerModelXml, saveDesignerModelXml } from '@/api/designer'
import { useModelCopy } from './useModelCopy'

const mockedCheckDup = vi.mocked(checkDupProcName)
const mockedCreate = vi.mocked(createDesignerModel)
const mockedGetXml = vi.mocked(getDesignerModelXml)
const mockedSaveXml = vi.mocked(saveDesignerModelXml)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41, systemId: 4, systemName: '演示', modelName: '报销流程',
    creUserName: 'ADMIN', creTime: '2026-12-15 10:00:00', depStatus: '0',
    instCount: '0', instId: null, defId: null, category: 'bpmn2', ...overrides
  }
}

describe('useModelCopy（统一走新版复制链路）', () => {
  const onSuccess = vi.fn()
  beforeEach(() => {
    vi.resetAllMocks()
    push.mockResolvedValue(undefined)
    mockedCheckDup.mockResolvedValue(LEGACY_SUCCESS)
    mockedCreate.mockResolvedValue(120)
    mockedGetXml.mockResolvedValue({ modelId: 41, name: '报销流程', description: null, systemId: 4, category: 'bpmn2', deployed: false, xml: '<definitions/>' })
    mockedSaveXml.mockResolvedValue({ modelId: 120, name: '报销流程_copy', description: '', systemId: 4, category: 'bpmn2', deployed: false, xml: '<definitions/>' })
  })

  it('open 预填系统别与 _copy 名称，校验必填项', () => {
    const s = useModelCopy(onSuccess)
    expect(s.validate()).toBe('请选择一条记录')
    s.open(makeRow())
    expect(s.form.systemId).toBe('4')
    expect(s.form.modelName).toBe('报销流程_copy')
    expect(s.validate()).toBeNull()
    s.form.modelName = '  '
    expect(s.validate()).toBe('请输入流程名称')
    s.close()
    expect(s.visible.value).toBe(false)
  })

  it('完整流程：重名校验 → 读源 XML → 新建并保存 → 跳新版设计器', async () => {
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    s.form.modelName = '  报销流程_copy  '
    s.form.modelDesc = '  副本  '
    const id = await s.submit()
    expect(mockedCheckDup).toHaveBeenCalledWith('报销流程_copy', '4')
    expect(mockedGetXml).toHaveBeenCalledWith(41)
    expect(mockedCreate).toHaveBeenCalledWith({ name: '报销流程_copy', description: '副本', systemId: 4 })
    expect(mockedSaveXml).toHaveBeenCalledWith(120, { name: '报销流程_copy', description: '副本', xml: '<definitions/>' })
    expect(id).toBe('120')
    expect(onSuccess).toHaveBeenCalled()
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'edit', modelId: '120' } })
  })

  it('重名失败时不创建', async () => {
    mockedCheckDup.mockResolvedValueOnce('流程名称重复，操作失败！')
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    await expect(s.submit()).rejects.toThrow('流程名称重复，操作失败！')
    expect(mockedCreate).not.toHaveBeenCalled()
  })

  it('读取源 XML 失败时错误上抛，不关弹层不跳转', async () => {
    mockedGetXml.mockRejectedValueOnce(new Error('源流程不存在'))
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    await expect(s.submit()).rejects.toThrow('源流程不存在')
    expect(s.visible.value).toBe(true)
    expect(push).not.toHaveBeenCalled()
  })
})
