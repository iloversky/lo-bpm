import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

const push = vi.fn()

vi.mock('vue-router', () => ({
  useRouter: () => ({ push })
}))

import { useModelView } from './useModelView'

const row: ModelItem = {
  modelId: 41,
  systemId: 4,
  systemName: '演示',
  modelName: '报销流程',
  creUserName: 'ADMIN',
  creTime: '2026-12-15 10:00:00',
  depStatus: '1',
  instCount: '2',
  instId: null,
  defId: 'demo:41:1'
}

describe('useModelView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('跳转设计器查看态：携带 modelId 与 mode=view', () => {
    const { view } = useModelView()

    view(row)

    expect(push).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith({
      name: 'designer',
      query: { modelId: '41', mode: 'view' }
    })
  })

  it('已部署/有运行实例的流程也可查看，不做状态拦截', () => {
    const { view } = useModelView()

    expect(() => view({ ...row, depStatus: '1', instCount: '5' })).not.toThrow()
    expect(push).toHaveBeenCalledTimes(1)
  })

  it('modelId 非法时抛出可展示的中文错误且不跳转', () => {
    const { view } = useModelView()

    expect(() => view({ ...row, modelId: Number.NaN })).toThrow(
      '流程缺少模型 ID，无法查看流程图'
    )
    expect(push).not.toHaveBeenCalled()
  })
})

describe('useModelView 新版设计器分流（P3 D-21）', () => {
  it('bpmn2 模型进入 /designer 只读查看态（不走 iframe）', () => {
    const { view } = useModelView()
    view({ ...row, category: 'bpmn2' })
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'view', modelId: '41' } })
  })
})

