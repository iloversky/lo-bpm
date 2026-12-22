import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { TodoItem } from '@/api/types'

const getPreNodeInfo = vi.fn()
const backTask = vi.fn()
const listUsers = vi.fn()

vi.mock('@/api/task', () => ({
  getPreNodeInfo: (...args: unknown[]) => getPreNodeInfo(...args),
  backTask: (...args: unknown[]) => backTask(...args),
  listUsers: (...args: unknown[]) => listUsers(...args)
}))

import {
  DEFAULT_BACK_ERROR,
  DEFAULT_PRE_NODE_ERROR,
  NO_PRE_NODE_ERROR,
  preNodeParticipants,
  preNodesToOptions,
  useTaskBack
} from './useTaskBack'

const row: TodoItem = {
  taskId: 'T1',
  nodeId: 'Dept_Leader',
  procInstId: 'PI-1',
  procDefId: 'PD-1'
}

const preNodesOk = (data: unknown[] = []) => ({ ok: true, data, count: data.length, message: '' })
const usersOk = (
  data: unknown[] = [
    { username: 'ADMIN', realname: 'admin' },
    { username: 'LISI', realname: '李四' }
  ]
) => ({ ok: true, data, count: data.length, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('preNodesToOptions', () => {
  it('映射 nodeId/nodeName 并去重，缺 nodeName 用 nodeId 兜底', () => {
    expect(
      preNodesToOptions([
        { nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN' },
        { nodeId: 'Leader', nodeName: '' },
        { nodeId: 'First', nodeName: '重复节点' },
        { nodeId: '' }
      ])
    ).toEqual([
      { label: '提交工单', value: 'First' },
      { label: 'Leader', value: 'Leader' }
    ])
  })
})

describe('preNodeParticipants', () => {
  it('按节点取最新处理人（submitUser）为唯一参与人；缺处理人节点映射为空数组', () => {
    expect(
      preNodeParticipants([
        { nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN' },
        { nodeId: 'Leader', nodeName: '直线领导审批', submitUser: 'ZHANGSAN' },
        { nodeId: 'Leader', nodeName: '重复节点', submitUser: 'LISI' },
        { nodeId: 'Empty', nodeName: '未处理节点' },
        { nodeId: '' }
      ])
    ).toEqual({
      First: [{ label: 'ADMIN', value: 'ADMIN' }],
      Leader: [{ label: 'ZHANGSAN', value: 'ZHANGSAN' }],
      Empty: []
    })
  })

  it('空数组返回空对象', () => {
    expect(preNodeParticipants([])).toEqual({})
  })
})

describe('useTaskBack（U-06 回退）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listUsers.mockResolvedValue(usersOk())
  })

  it('prepare：拉取可退回节点并生成下拉项与各节点最新处理人；均有处理人不加载兜底用户', async () => {
    getPreNodeInfo.mockResolvedValue(
      preNodesOk([
        { nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN' },
        { nodeId: 'Leader', nodeName: '直线领导审批', submitUser: 'ZHANGSAN' }
      ])
    )
    const s = useTaskBack()
    const ok = await s.prepare(row)

    expect(ok).toBe(true)
    expect(getPreNodeInfo).toHaveBeenCalledWith('T1')
    expect(s.targetNodes.value).toEqual([
      { label: '提交工单', value: 'First' },
      { label: '直线领导审批', value: 'Leader' }
    ])
    expect(s.nodeParticipants.value).toEqual({
      First: [{ label: 'ADMIN', value: 'ADMIN' }],
      Leader: [{ label: 'ZHANGSAN', value: 'ZHANGSAN' }]
    })
    expect(s.fallbackUsers.value).toEqual([])
    expect(listUsers).not.toHaveBeenCalled()
    expect(s.preparing.value).toBe(false)
  })

  it('prepare：某可退回节点无最新处理人时加载系统前 10 用户兜底', async () => {
    getPreNodeInfo.mockResolvedValue(
      preNodesOk([
        { nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN' },
        { nodeId: 'Empty', nodeName: '历史节点' }
      ])
    )
    const s = useTaskBack()
    const ok = await s.prepare(row)

    expect(ok).toBe(true)
    expect(s.nodeParticipants.value).toEqual({
      First: [{ label: 'ADMIN', value: 'ADMIN' }],
      Empty: []
    })
    expect(s.fallbackUsers.value).toEqual([
      { label: 'admin', value: 'ADMIN' },
      { label: '李四', value: 'LISI' }
    ])
    expect(listUsers).toHaveBeenCalledTimes(1)
  })

  it('prepare：无可退回节点返回 false 并给出中文提示', async () => {
    getPreNodeInfo.mockResolvedValue(preNodesOk([]))
    const s = useTaskBack()
    const ok = await s.prepare(row)

    expect(ok).toBe(false)
    expect(s.prepareError.value).toBe(NO_PRE_NODE_ERROR)
    expect(s.targetNodes.value).toEqual([])
    expect(listUsers).not.toHaveBeenCalled()
  })

  it('prepare：业务失败/异常写入错误，不抛出', async () => {
    getPreNodeInfo.mockResolvedValueOnce(fail('任务不存在'))
    const s = useTaskBack()
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe('任务不存在')

    getPreNodeInfo.mockResolvedValueOnce(fail(''))
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe(DEFAULT_PRE_NODE_ERROR)

    getPreNodeInfo.mockRejectedValueOnce(new Error('网络异常'))
    expect(await s.prepare(row)).toBe(false)
    expect(s.prepareError.value).toBe('网络异常')
  })

  it('back：未选目标节点只给本地错误，不发请求', async () => {
    const s = useTaskBack()
    const ok = await s.back(row, { opinion: '退回' })
    expect(ok).toBe(false)
    expect(s.backError.value).toBe('请选择退回的目标节点')
    expect(backTask).not.toHaveBeenCalled()
  })

  it('back：传给后端的 nextUser 默认取目标节点历史处理人，comment 为回退原因', async () => {
    getPreNodeInfo.mockResolvedValue(
      preNodesOk([{ nodeId: 'First', nodeName: '提交工单', submitUser: 'ADMIN' }])
    )
    const s = useTaskBack()
    await s.prepare(row)
    backTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })

    const ok = await s.back(row, { opinion: '信息不全', targetNodeId: 'First' })

    expect(ok).toBe(true)
    expect(backTask).toHaveBeenCalledWith({
      taskId: 'T1',
      nextNodeId: 'First',
      variables: { comment: '信息不全', nextUser: 'ADMIN' }
    })
  })

  it('back：显式 nextUser 优先；历史记录无处理人时不带 nextUser', async () => {
    getPreNodeInfo.mockResolvedValue(preNodesOk([{ nodeId: 'First', nodeName: '提交工单' }]))
    const s = useTaskBack()
    await s.prepare(row)
    backTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })

    await s.back(row, { opinion: '退回', targetNodeId: 'First', nextUser: 'LISI' })
    expect(backTask).toHaveBeenLastCalledWith({
      taskId: 'T1',
      nextNodeId: 'First',
      variables: { comment: '退回', nextUser: 'LISI' }
    })

    await s.back(row, { opinion: '退回', targetNodeId: 'First' })
    expect(backTask).toHaveBeenLastCalledWith({
      taskId: 'T1',
      nextNodeId: 'First',
      variables: { comment: '退回' }
    })
  })

  it('back：失败透传中文错误，兜底默认文案', async () => {
    getPreNodeInfo.mockResolvedValue(preNodesOk([{ nodeId: 'First', nodeName: '提交工单' }]))
    const s = useTaskBack()
    await s.prepare(row)

    backTask.mockResolvedValueOnce(fail('退回失败：下一环节已处理'))
    expect(await s.back(row, { opinion: '退回', targetNodeId: 'First' })).toBe(false)
    expect(s.backError.value).toBe('退回失败：下一环节已处理')

    backTask.mockResolvedValueOnce(fail(''))
    expect(await s.back(row, { opinion: '退回', targetNodeId: 'First' })).toBe(false)
    expect(s.backError.value).toBe(DEFAULT_BACK_ERROR)

    backTask.mockRejectedValueOnce(new Error('网络异常'))
    expect(await s.back(row, { opinion: '退回', targetNodeId: 'First' })).toBe(false)
    expect(s.backError.value).toBe('网络异常')
  })

  it('reset 清空节点、参与人、兜底用户与错误', async () => {
    getPreNodeInfo.mockResolvedValue(preNodesOk([{ nodeId: 'First', nodeName: '提交工单' }]))
    const s = useTaskBack()
    await s.prepare(row)
    expect(s.fallbackUsers.value).toEqual([
      { label: 'admin', value: 'ADMIN' },
      { label: '李四', value: 'LISI' }
    ])
    s.reset()
    expect(s.targetNodes.value).toEqual([])
    expect(s.preNodes.value).toEqual([])
    expect(s.nodeParticipants.value).toEqual({})
    expect(s.fallbackUsers.value).toEqual([])
    expect(s.prepareError.value).toBeNull()
  })
})
