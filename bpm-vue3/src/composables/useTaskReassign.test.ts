import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { TodoItem } from '@/api/types'

const assignTask = vi.fn()
const consultTask = vi.fn()
const taskAssign = vi.fn()
const listUsers = vi.fn()

vi.mock('@/api/task', () => ({
  assignTask: (...args: unknown[]) => assignTask(...args),
  consultTask: (...args: unknown[]) => consultTask(...args),
  taskAssign: (...args: unknown[]) => taskAssign(...args),
  listUsers: (...args: unknown[]) => listUsers(...args)
}))

import {
  reassignHint,
  useTaskReassign,
  usersToOptions
} from './useTaskReassign'

const row: TodoItem = {
  taskId: 'T1',
  procInstId: 'PI-1',
  nodeId: 'Leader'
}

const ok = (data: unknown = null) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('usersToOptions / reassignHint', () => {
  it('候选用户转下拉项：label 为「姓名（账号）」，同账号去重，缺姓名用账号', () => {
    expect(
      usersToOptions([
        { username: 'ZHANGSAN', realname: '张三' },
        { username: 'LISI', realname: 'LISI' },
        { username: 'WANGWU', realname: '' },
        { username: 'ZHANGSAN', realname: '重复' },
        { username: '' }
      ])
    ).toEqual([
      { label: '张三（ZHANGSAN）', value: 'ZHANGSAN' },
      { label: 'LISI', value: 'LISI' },
      { label: 'WANGWU', value: 'WANGWU' }
    ])
  })

  it('三种方式提示文案都写明「不含多人并行会签」', () => {
    expect(reassignHint('assign')).toContain('当前为分办')
    expect(reassignHint('assign')).toContain('不含多人并行会签')
    expect(reassignHint('consult')).toContain('当前为委派')
    expect(reassignHint('consult')).toContain('不含多人并行会签')
    expect(reassignHint('taskAssign')).toContain('当前为转办')
    expect(reassignHint('taskAssign')).toContain('不含多人并行会签')
  })
})

describe('useTaskReassign（U-07 加签）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loadUsers：成功填充候选并转下拉项；失败透传错误', async () => {
    listUsers.mockResolvedValue(
      ok([
        { username: 'ZHANGSAN', realname: '张三' },
        { username: 'LISI', realname: '李四' }
      ])
    )
    const s = useTaskReassign()
    await s.loadUsers('张')

    expect(listUsers).toHaveBeenCalledWith('张')
    expect(s.userOptions.value).toEqual([
      { label: '张三（ZHANGSAN）', value: 'ZHANGSAN' },
      { label: '李四（LISI）', value: 'LISI' }
    ])
    expect(s.usersError.value).toBeNull()

    listUsers.mockResolvedValueOnce(fail('查询用户失败'))
    await s.loadUsers()
    expect(s.usersError.value).toBe('查询用户失败')

    listUsers.mockRejectedValueOnce(new Error('网络异常'))
    await s.loadUsers()
    expect(s.usersError.value).toBe('网络异常')
    expect(s.usersLoading.value).toBe(false)
  })

  it('分办调 assignTask，variables 含 comment 与 nextUser', async () => {
    assignTask.mockResolvedValue(ok())
    const s = useTaskReassign()
    const done = await s.reassign(row, { mode: 'assign', nextUser: 'ZHANGSAN', opinion: '请办理' })

    expect(done).toBe(true)
    expect(assignTask).toHaveBeenCalledWith({
      procInstId: 'PI-1',
      taskId: 'T1',
      variables: { comment: '请办理', nextUser: 'ZHANGSAN' }
    })
    expect(s.reassigning.value).toBe(false)
  })

  it('委派调 consultTask，variables 含 comment 与 nextUser', async () => {
    consultTask.mockResolvedValue(ok())
    const s = useTaskReassign()
    const done = await s.reassign(row, { mode: 'consult', nextUser: 'LISI', opinion: '请先审核' })

    expect(done).toBe(true)
    expect(consultTask).toHaveBeenCalledWith({
      procInstId: 'PI-1',
      taskId: 'T1',
      variables: { comment: '请先审核', nextUser: 'LISI' }
    })
  })

  it('转办调 taskAssign，优先携带 taskId 与 procInstId 精确定位任务', async () => {
    taskAssign.mockResolvedValue(ok())
    const s = useTaskReassign()
    const done = await s.reassign(row, { mode: 'taskAssign', nextUser: 'WANGWU', opinion: '转你处理' })

    expect(done).toBe(true)
    expect(taskAssign).toHaveBeenCalledWith({ procInstId: 'PI-1', taskId: 'T1', userToId: 'WANGWU' })
  })

  it('校验：处理人必填、缺少实例/任务信息时不发请求', async () => {
    const s = useTaskReassign()
    expect(await s.reassign(row, { mode: 'assign', nextUser: '  ', opinion: '' })).toBe(false)
    expect(s.reassignError.value).toBe('请选择处理人')
    expect(assignTask).not.toHaveBeenCalled()

    expect(
      await s.reassign({ taskId: 'T1' }, { mode: 'consult', nextUser: 'LISI', opinion: '' })
    ).toBe(false)
    expect(s.reassignError.value).toBe('缺少流程实例或任务信息，无法加签')

    expect(
      await s.reassign({ taskId: '' }, { mode: 'taskAssign', nextUser: 'LISI', opinion: '' })
    ).toBe(false)
    expect(s.reassignError.value).toBe('缺少流程实例或任务信息，无法转办')
    // 仅有 taskId 也允许转办（后端按 taskId 精确定位并行任务）
    taskAssign.mockResolvedValue(ok())
    expect(
      await s.reassign({ taskId: 'T1' }, { mode: 'taskAssign', nextUser: 'LISI', opinion: '' })
    ).toBe(true)
    expect(taskAssign).toHaveBeenCalledWith({ procInstId: '', taskId: 'T1', userToId: 'LISI' })
    expect(consultTask).not.toHaveBeenCalled()
  })

  it('失败透传中文错误/异常，兜底默认文案；reset 清空错误', async () => {
    assignTask.mockResolvedValueOnce(fail('无权操作该任务'))
    const s = useTaskReassign()
    expect(await s.reassign(row, { mode: 'assign', nextUser: 'LISI', opinion: '' })).toBe(false)
    expect(s.reassignError.value).toBe('无权操作该任务')

    assignTask.mockResolvedValueOnce(fail(''))
    expect(await s.reassign(row, { mode: 'assign', nextUser: 'LISI', opinion: '' })).toBe(false)
    expect(s.reassignError.value).toBe('加签失败')

    assignTask.mockRejectedValueOnce(new Error('网络异常'))
    expect(await s.reassign(row, { mode: 'assign', nextUser: 'LISI', opinion: '' })).toBe(false)
    expect(s.reassignError.value).toBe('网络异常')

    s.reset()
    expect(s.reassignError.value).toBeNull()
  })
})
