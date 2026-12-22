import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ProcInstItem } from '@/api/types'

const push = vi.fn()

vi.mock('vue-router', () => ({
  useRouter: () => ({ push })
}))

import { useProcInstTrace } from './useProcInstTrace'

const ROW: ProcInstItem = {
  procInstId: '5032',
  systemName: '演示',
  procName: '测试流程',
  startUser: 'admin',
  busKey: '20261127001',
  submitUser: 'admin',
  startTime: '2026-11-27 20:27:43',
  endTime: null,
  curNode: '审批',
  runStat: '1',
  modelId: '2503'
}

describe('useProcInstTrace', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    push.mockResolvedValue(undefined)
  })

  it('跳转设计器追踪态：携带 mode=trace、modelId、procInstId', () => {
    const { viewTrace } = useProcInstTrace()

    viewTrace(ROW)

    expect(push).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith({
      name: 'designer',
      query: { mode: 'trace', modelId: '2503', procInstId: '5032' }
    })
  })

  it('modelId 为 null/空串/"null" 时抛错且不跳转', () => {
    const { viewTrace } = useProcInstTrace()

    expect(() => viewTrace({ ...ROW, modelId: null })).toThrow(
      '流程实例缺少模型信息，无法查看流程轨迹'
    )
    expect(() => viewTrace({ ...ROW, modelId: 'null' })).toThrow(
      '流程实例缺少模型信息，无法查看流程轨迹'
    )
    expect(push).not.toHaveBeenCalled()
  })

  it('procInstId 为空时抛错且不跳转', () => {
    const { viewTrace } = useProcInstTrace()

    expect(() => viewTrace({ ...ROW, procInstId: '  ' })).toThrow(
      '流程实例号缺失，无法查看流程轨迹'
    )
    expect(push).not.toHaveBeenCalled()
  })
})

describe('useProcInstTrace 新版设计器分流（P3 D-21）', () => {
  it('实例所属模型为 bpmn2 时进入 /designer 追踪态', () => {
    const { viewTrace } = useProcInstTrace()
    viewTrace({ ...ROW, modelCategory: 'bpmn2' })
    expect(push).toHaveBeenCalledWith({
      name: 'designer',
      query: { mode: 'trace', modelId: '2503', procInstId: '5032' }
    })
  })
})
