import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))

import { useModelEdit } from './useModelEdit'

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41, systemId: 4, systemName: '演示', modelName: '报销流程',
    creUserName: 'ADMIN', creTime: '2026-12-15 10:00:00', depStatus: '0',
    instCount: '0', instId: null, defId: null, ...overrides
  }
}

describe('useModelEdit（Q-09 经典设计器下线后统一走新版）', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    push.mockResolvedValue(undefined)
  })

  it('已部署流程本地拦截，不跳转', async () => {
    const s = useModelEdit()
    await expect(s.edit(makeRow({ depStatus: '1' }))).rejects.toThrow('流程已部署无法编辑，请先下线该流程！')
    expect(push).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('未部署流程直接进入新版设计器编辑态', async () => {
    const s = useModelEdit()
    await s.edit(makeRow())
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'edit', modelId: '41' } })
    expect(s.submitting.value).toBe(false)
  })

  it('bpmn2 模型同样进入新版设计器编辑态', async () => {
    const s = useModelEdit()
    await s.edit(makeRow({ category: 'bpmn2' }))
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'edit', modelId: '41' } })
  })
})
