import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { HistoryItem, StartedItem } from '@/api/types'

const findHistory = vi.fn()
const recallTask = vi.fn()

vi.mock('@/api/task', () => ({
  findHistory: (...args: unknown[]) => findHistory(...args),
  recallTask: (...args: unknown[]) => recallTask(...args)
}))

import {
  ALREADY_AT_START_NODE_ERROR,
  DEFAULT_RECALL_ERROR,
  DEFAULT_RECALL_HISTORY_ERROR,
  NO_PENDING_TASK_ERROR,
  NO_TARGET_NODE_ERROR,
  analyzeRecallHistory,
  normalizeRecallError,
  useStartedRecall
} from './useStartedRecall'

const ok = (data: unknown = true) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

const row: StartedItem = { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }

/** 正常审批历史：首条已提交（发起节点 First），末条未提交（当前待办 9001 在 Leader） */
const normalHistory: HistoryItem[] = [
  { taskId: '8801', nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN', submitDate: '2026-12-18 09:00:00' },
  { taskId: '9001', nodeId: 'Leader', nodeName: '直线领导审批', submitUser: 'ADMIN', submitDate: null }
]

describe('normalizeRecallError（C-08 中文映射）', () => {
  it('Recall Failed 且含 processed → 下一环节已处理文案', () => {
    expect(normalizeRecallError('Recall Failed: Task has been processed.')).toBe(
      '撤回失败：下一环节已处理，无法撤回'
    )
    expect(normalizeRecallError('  recall failed: task PROCESSED  ')).toBe(
      '撤回失败：下一环节已处理，无法撤回'
    )
  })

  it('Recall Failed 不含 processed → 任务已被处理文案', () => {
    expect(normalizeRecallError('Recall Failed: something else')).toBe('撤回失败：任务已被处理，无法撤回')
  })

  it('空文案 → 兜底；非 Recall 错误原样透传', () => {
    expect(normalizeRecallError('')).toBe(DEFAULT_RECALL_ERROR)
    expect(normalizeRecallError(null)).toBe(DEFAULT_RECALL_ERROR)
    expect(normalizeRecallError('   ')).toBe(DEFAULT_RECALL_ERROR)
    expect(normalizeRecallError('No permission to process task 25173')).toBe(
      'No permission to process task 25173'
    )
  })
})

describe('analyzeRecallHistory', () => {
  it('目标节点取首条已提交记录，待办取全部未提交记录', () => {
    const analyzed = analyzeRecallHistory(normalHistory)
    expect(analyzed).toEqual({
      targetNodeId: 'First',
      pendingTaskIds: ['9001'],
      pendingNodeIds: ['Leader']
    })
  })

  it('跳过未提交/空节点/空任务号记录', () => {
    const analyzed = analyzeRecallHistory([
      { taskId: null, nodeId: 'First', submitDate: null },
      { taskId: '1', nodeId: '  ', submitDate: '2026-12-18 09:00:00' },
      { taskId: '2', nodeId: 'First', submitDate: '2026-12-18 09:00:00' },
      { taskId: '  ', nodeId: 'Leader', submitDate: null },
      { taskId: '3', nodeId: 'Leader', submitDate: '  ' },
      { taskId: '4', nodeId: 'Boss', submitDate: null }
    ])
    expect(analyzed).toEqual({
      targetNodeId: 'First',
      pendingTaskIds: ['3', '4'],
      pendingNodeIds: ['Leader', 'Boss']
    })
  })

  it('空历史返回空目标与空待办', () => {
    expect(analyzeRecallHistory([])).toEqual({
      targetNodeId: '',
      pendingTaskIds: [],
      pendingNodeIds: []
    })
  })
})

describe('useStartedRecall（U-14 撤回）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('prepare 成功：调 findHistory 并解析目标节点与待办，返回 true', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    const s = useStartedRecall()

    const ready = await s.prepare(row)

    expect(ready).toBe(true)
    expect(findHistory).toHaveBeenCalledWith('27501')
    expect(s.targetNodeId.value).toBe('First')
    expect(s.pendingTaskIds.value).toEqual(['9001'])
    expect(s.prepareError.value).toBeNull()
    expect(s.preparing.value).toBe(false)
  })

  it('prepare 本地校验：缺实例号不发请求', async () => {
    const s = useStartedRecall()

    expect(await s.prepare({ ...row, procInstId: '  ' })).toBe(false)
    expect(s.prepareError.value).toBe('缺少流程实例号，无法撤回')
    expect(findHistory).not.toHaveBeenCalled()
  })

  it('prepare 失败：findHistory 业务失败透传或兜底；异常取 Error.message 或兜底', async () => {
    const s = useStartedRecall()
    findHistory.mockResolvedValueOnce(fail('查询审批历史异常'))
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe('查询审批历史异常')

    findHistory.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(DEFAULT_RECALL_HISTORY_ERROR)

    findHistory.mockRejectedValueOnce(new Error('网络异常'))
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe('网络异常')

    findHistory.mockRejectedValueOnce('boom')
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(DEFAULT_RECALL_HISTORY_ERROR)
  })

  it('prepare 历史无已提交节点 → 无法确定发起人节点', async () => {
    findHistory.mockResolvedValue(
      ok([{ taskId: '9001', nodeId: 'Leader', submitDate: null }])
    )
    const s = useStartedRecall()

    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(NO_TARGET_NODE_ERROR)
    expect(s.targetNodeId.value).toBe('')
  })

  it('prepare 无未提交待办 → 提示无可撤回待办', async () => {
    findHistory.mockResolvedValue(
      ok([{ taskId: '8801', nodeId: 'First', submitDate: '2026-12-18 09:00:00' }])
    )
    const s = useStartedRecall()

    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(NO_PENDING_TASK_ERROR)
  })

  it('prepare 待办全在发起人节点 → 提示无需撤回', async () => {
    findHistory.mockResolvedValue(
      ok([
        { taskId: '8801', nodeId: 'First', submitDate: '2026-12-18 09:00:00' },
        { taskId: '9001', nodeId: 'First', submitDate: null }
      ])
    )
    const s = useStartedRecall()

    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(ALREADY_AT_START_NODE_ERROR)
  })

  it('并发 prepare：丢弃过期响应，以最后一次为准', async () => {
    let resolveFirst: (value: unknown) => void = () => {}
    let resolveSecond: (value: unknown) => void = () => {}
    findHistory
      .mockImplementationOnce(() => new Promise((r) => (resolveFirst = r)))
      .mockImplementationOnce(() => new Promise((r) => (resolveSecond = r)))
    const s = useStartedRecall()

    const first = s.prepare(row)
    const second = s.prepare({ ...row, procInstId: '27502' })
    expect(findHistory).toHaveBeenLastCalledWith('27502')

    resolveSecond(
      ok([
        { taskId: '8802', nodeId: 'Start2', submitDate: '2026-12-18 10:00:00' },
        { taskId: '9002', nodeId: 'Leader2', submitDate: null }
      ])
    )
    expect(await second).toBe(true)
    expect(s.targetNodeId.value).toBe('Start2')
    expect(s.pendingTaskIds.value).toEqual(['9002'])

    resolveFirst(ok(normalHistory))
    expect(await first).toBe(false)
    expect(s.targetNodeId.value).toBe('Start2')
    expect(s.pendingTaskIds.value).toEqual(['9002'])
    expect(s.preparing.value).toBe(false)
  })

  it('recall 未 prepare：本地拦截不发请求', async () => {
    const s = useStartedRecall()

    expect(await s.recall(row, '说明')).toBe(false)
    expect(s.recallError.value).toBe('缺少撤回所需的任务信息，请重新打开撤回')
    expect(recallTask).not.toHaveBeenCalled()
  })

  it('recall 成功：传 taskIds/目标节点/trim 后说明/发起人 nextUser', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    recallTask.mockResolvedValue(ok())
    const s = useStartedRecall()
    await s.prepare(row)

    const done = await s.recall(row, '  请核对后重新提交  ')

    expect(done).toBe(true)
    expect(recallTask).toHaveBeenCalledWith({
      taskIds: ['9001'],
      targetNodeId: 'First',
      comment: '请核对后重新提交',
      nextUser: 'ADMIN'
    })
    expect(s.recallError.value).toBeNull()
    expect(s.recalling.value).toBe(false)
  })

  it('recall 发起人缺失时不传 nextUser', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    recallTask.mockResolvedValue(ok())
    const s = useStartedRecall()
    await s.prepare(row)

    await s.recall({ ...row, startUser: '' })

    expect(recallTask).toHaveBeenCalledWith({
      taskIds: ['9001'],
      targetNodeId: 'First',
      comment: ''
    })
  })

  it('recall 失败：Recall Failed 映射中文，其余错误原样显示', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    const s = useStartedRecall()
    await s.prepare(row)

    recallTask.mockResolvedValueOnce(fail('Recall Failed: Task has been processed.'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('撤回失败：下一环节已处理，无法撤回')

    recallTask.mockResolvedValueOnce(fail('No permission to process task 25173'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('No permission to process task 25173')

    recallTask.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe(DEFAULT_RECALL_ERROR)
  })

  it('recall 异常：映射中文或兜底', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    const s = useStartedRecall()
    await s.prepare(row)

    recallTask.mockRejectedValueOnce(new Error('Recall Failed: Task has been processed.'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('撤回失败：下一环节已处理，无法撤回')

    recallTask.mockRejectedValueOnce(new Error('网络异常'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('网络异常')

    recallTask.mockRejectedValueOnce('boom')
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe(DEFAULT_RECALL_ERROR)
  })

  it('重复点击：recalling 为 true 时直接返回 false，不重复请求', async () => {
    findHistory.mockResolvedValue(ok(normalHistory))
    let resolve: (value: unknown) => void = () => {}
    recallTask.mockImplementationOnce(() => new Promise((r) => (resolve = r)))
    const s = useStartedRecall()
    await s.prepare(row)

    const first = s.recall(row)
    expect(s.recalling.value).toBe(true)
    expect(await s.recall(row)).toBe(false)
    expect(recallTask).toHaveBeenCalledTimes(1)

    resolve(ok())
    expect(await first).toBe(true)
    expect(s.recalling.value).toBe(false)
  })

  it('reset 清空状态并使进行中的 prepare 失效', async () => {
    let resolve: (value: unknown) => void = () => {}
    findHistory.mockImplementationOnce(() => new Promise((r) => (resolve = r)))
    const s = useStartedRecall()
    const pending = s.prepare(row)

    s.reset()
    expect(s.targetNodeId.value).toBe('')
    expect(s.pendingTaskIds.value).toEqual([])
    expect(s.prepareError.value).toBeNull()
    expect(s.recallError.value).toBeNull()
    expect(s.preparing.value).toBe(false)

    resolve(ok(normalHistory))
    expect(await pending).toBe(false)
    expect(s.targetNodeId.value).toBe('')
    expect(s.pendingTaskIds.value).toEqual([])
  })
})
