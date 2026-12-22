import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ApprovedItem, HistoryItem } from '@/api/types'

const findHistory = vi.fn()
const recallTask = vi.fn()
const username = vi.fn(() => 'ADMIN')

vi.mock('@/api/task', () => ({
  findHistory: (...args: unknown[]) => findHistory(...args),
  recallTask: (...args: unknown[]) => recallTask(...args)
}))

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ username: username() })
}))

import {
  ALREADY_AT_OWN_NODE_ERROR,
  DONE_RECALL_CONFIRM_TIP,
  NO_LOGIN_USER_ERROR,
  NO_OWN_NODE_ERROR,
  analyzeDoneRecallHistory,
  useDoneRecall
} from './useDoneRecall'
import { NO_PENDING_TASK_ERROR } from './useStartedRecall'

const row: ApprovedItem = { procInstId: '30094', startUser: 'ADMIN', endTime: null }
const ok = (data: unknown) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

const history: HistoryItem[] = [
  { taskId: '30100', nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN', submitDate: '2026-12-18 11:09:35' },
  { taskId: '30108', nodeId: 'Leader', nodeName: '直线领导审批', submitUser: 'ADMIN', submitDate: '2026-12-18 11:09:44' },
  { taskId: '30120', nodeId: 'Dept_Leader', nodeName: '部门领导审批', submitUser: 'ADMIN', submitDate: '2026-12-18 11:09:54' },
  { taskId: '30130', nodeId: 'Boss', nodeName: '总经理审批', submitUser: 'LISI', submitDate: null }
]

describe('analyzeDoneRecallHistory', () => {
  beforeEach(() => {
    username.mockReturnValue('ADMIN')
  })

  it('目标取登录人最新已提交记录（按 submitDate），待办取无 submitDate 的项，忽略他人已办', () => {
    const result = analyzeDoneRecallHistory(history, 'ADMIN')
    expect(result.targetNodeId).toBe('Dept_Leader')
    expect(result.targetNodeName).toBe('部门领导审批')
    expect(result.pendingTaskIds).toEqual(['30130'])
    expect(result.pendingNodeIds).toEqual(['Boss'])
    expect(result.ownNodeIds).toEqual(['First', 'Leader', 'Dept_Leader'])
  })

  it('用户名大小写不敏感，空历史/非数组返回空目标与空待办', () => {
    expect(analyzeDoneRecallHistory(history, ' admin ').targetNodeId).toBe('Dept_Leader')
    expect(analyzeDoneRecallHistory([], 'ADMIN').targetNodeId).toBe('')
    expect(analyzeDoneRecallHistory(null as unknown as HistoryItem[], 'ADMIN').pendingTaskIds).toEqual([])
  })

  it('登录人为空时没有目标节点', () => {
    expect(analyzeDoneRecallHistory(history, '').targetNodeId).toBe('')
  })
})

describe('useDoneRecall（U-10 已办撤回）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    username.mockReturnValue('ADMIN')
    recallTask.mockResolvedValue(ok(null))
  })

  it('prepare 成功：解析本人最新节点与当前待办', async () => {
    findHistory.mockResolvedValue(ok(history))
    const s = useDoneRecall()
    expect(await s.prepare(row)).toBe(true)

    expect(findHistory).toHaveBeenCalledWith('30094')
    expect(s.targetNodeId.value).toBe('Dept_Leader')
    expect(s.targetNodeName.value).toBe('部门领导审批')
    expect(s.pendingTaskIds.value).toEqual(['30130'])
    expect(s.loginUser.value).toBe('ADMIN')
    expect(s.preparing.value).toBe(false)
    expect(s.prepareError.value).toBeNull()
  })

  it('prepare：无本人已办节点时提示，不打开弹窗', async () => {
    findHistory.mockResolvedValue(ok([{ taskId: 'T1', nodeId: 'Boss', submitUser: 'LISI', submitDate: 'x' }]))
    const s = useDoneRecall()
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(NO_OWN_NODE_ERROR)
  })

  it('prepare：无待办提示下一环节已处理', async () => {
    findHistory.mockResolvedValue(ok(history.slice(0, 3)))
    const s = useDoneRecall()
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(NO_PENDING_TASK_ERROR)
  })

  it('prepare：当前待办就在本人节点时提示无需撤回', async () => {
    findHistory.mockResolvedValue(
      ok([
        { taskId: 'T1', nodeId: 'Dept_Leader', submitUser: 'ADMIN', submitDate: '2026-12-18 11:09:54' },
        { taskId: 'T2', nodeId: 'Dept_Leader', submitUser: 'ADMIN', submitDate: null }
      ])
    )
    const s = useDoneRecall()
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(ALREADY_AT_OWN_NODE_ERROR)
  })

  it('prepare：空实例号/无登录人/历史失败/异常均写入中文错误', async () => {
    const s = useDoneRecall()
    expect(await s.prepare({ ...row, procInstId: '' })).toBe(false)
    expect(s.prepareError.value).toBe('缺少流程实例号，无法撤回')

    // useDoneRecall 在实例化时读取登录人，切换登录人需新建 composable
    username.mockReturnValue('')
    const noLogin = useDoneRecall()
    expect(await noLogin.prepare(row)).toBe(false)
    expect(noLogin.prepareError.value).toBe(NO_LOGIN_USER_ERROR)

    username.mockReturnValue('ADMIN')
    findHistory.mockResolvedValueOnce(fail('历史查询失败'))
    const failed = useDoneRecall()
    expect(await failed.prepare(row)).toBe(false)
    expect(failed.prepareError.value).toBe('历史查询失败')

    findHistory.mockRejectedValueOnce(new Error('网络异常'))
    const errored = useDoneRecall()
    expect(await errored.prepare(row)).toBe(false)
    expect(errored.prepareError.value).toBe('网络异常')
  })

  it('recall 成功：taskIds/目标节点/nextUser=登录人/说明透传', async () => {
    findHistory.mockResolvedValue(ok(history))
    const s = useDoneRecall()
    await s.prepare(row)
    expect(await s.recall(row, '  下一环节未处理，撤回  ')).toBe(true)

    expect(recallTask).toHaveBeenCalledWith({
      taskIds: ['30130'],
      targetNodeId: 'Dept_Leader',
      comment: '下一环节未处理，撤回',
      nextUser: 'ADMIN'
    })
    expect(s.recallError.value).toBeNull()
  })

  it('recall 失败：Recall Failed 映射中文，其余错误原样显示', async () => {
    findHistory.mockResolvedValue(ok(history))
    recallTask.mockResolvedValue(fail('Recall Failed: Task has been processed.'))
    const s = useDoneRecall()
    await s.prepare(row)
    expect(await s.recall(row, 'x')).toBe(false)
    expect(s.recallError.value).toBe('撤回失败：下一环节已处理，无法撤回')

    recallTask.mockResolvedValue(fail('任务不存在'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('任务不存在')

    recallTask.mockRejectedValue(new Error('Recall Failed: timeout'))
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('撤回失败：任务已被处理，无法撤回')
  })

  it('未 prepare 直接 recall 被拦截；reset 清空状态并使进行中的 prepare 失效', async () => {
    const s = useDoneRecall()
    expect(await s.recall(row)).toBe(false)
    expect(s.recallError.value).toBe('缺少撤回所需的任务信息，请重新打开撤回')

    findHistory.mockResolvedValue(ok(history))
    await s.prepare(row)
    s.reset()
    expect(s.targetNodeId.value).toBe('')
    expect(s.pendingTaskIds.value).toEqual([])
    expect(s.loginUser.value).toBe('')
    expect(s.prepareError.value).toBeNull()
  })

  it('过期响应被丢弃：后发请求先返回时只采用最新结果', async () => {
    let resolveFirst: (value: unknown) => void = () => {}
    let resolveSecond: (value: unknown) => void = () => {}
    findHistory
      .mockImplementationOnce(() => new Promise((resolve) => (resolveFirst = resolve)))
      .mockImplementationOnce(() => new Promise((resolve) => (resolveSecond = resolve)))

    const s = useDoneRecall()
    const first = s.prepare(row)
    const second = s.prepare(row)
    resolveSecond(ok(history))
    await second
    resolveFirst(ok([]))
    await first

    expect(s.targetNodeId.value).toBe('Dept_Leader')
    expect(s.preparing.value).toBe(false)
  })

  it('确认提示文案说明撤回至本人节点且下一环节已处理会失败', () => {
    expect(DONE_RECALL_CONFIRM_TIP).toContain('你最近一次审批的节点')
    expect(DONE_RECALL_CONFIRM_TIP).toContain('下一环节已处理')
  })
})
