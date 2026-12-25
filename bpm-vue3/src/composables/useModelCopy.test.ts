import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('@/api/designer', () => ({ copyDesignerModel: vi.fn() }))

import { copyDesignerModel } from '@/api/designer'
import { useModelCopy } from './useModelCopy'

const mockedCopy = vi.mocked(copyDesignerModel)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41, systemId: 4, systemName: '演示', modelName: '报销流程',
    creUserName: 'ADMIN', creTime: '2026-12-15 10:00:00', depStatus: '0',
    instCount: '0', instId: null, defId: null, category: 'bpmn2', ...overrides
  }
}

describe('useModelCopy（调用后端 copy 接口）', () => {
  const onSuccess = vi.fn()
  beforeEach(() => {
    vi.resetAllMocks()
    push.mockResolvedValue(undefined)
    mockedCopy.mockResolvedValue(120)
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

  it('完整流程：一次 copy 调用 → 跳新版设计器', async () => {
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    s.form.modelName = '  报销流程_copy  '
    s.form.modelDesc = '  副本  '
    const id = await s.submit()
    expect(mockedCopy).toHaveBeenCalledWith(41, {
      name: '报销流程_copy',
      description: '副本',
      systemId: 4
    })
    expect(id).toBe('120')
    expect(s.visible.value).toBe(false)
    expect(onSuccess).toHaveBeenCalled()
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'edit', modelId: '120' } })
  })

  it('后端重名报错时原样上抛，不关弹层不跳转', async () => {
    mockedCopy.mockRejectedValueOnce(new Error('流程名称重复，操作失败！'))
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    await expect(s.submit()).rejects.toThrow('流程名称重复，操作失败！')
    expect(s.visible.value).toBe(true)
    expect(push).not.toHaveBeenCalled()
  })

  it('复制失败时错误上抛，不关弹层不跳转', async () => {
    mockedCopy.mockRejectedValueOnce(new Error('源流程不存在'))
    const s = useModelCopy(onSuccess)
    s.open(makeRow())
    await expect(s.submit()).rejects.toThrow('源流程不存在')
    expect(s.visible.value).toBe(true)
    expect(push).not.toHaveBeenCalled()
  })
})