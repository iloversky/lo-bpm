import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/utils/request', () => ({
  get: vi.fn(),
  post: vi.fn()
}))

import { get, post } from '@/utils/request'
import {
  PROC_OPS_BASE,
  jumpProcInst,
  listProcOpsActiveTasks,
  listProcOpsAudit,
  listProcOpsDefinitions,
  listProcOpsInstanceUserTasks,
  listProcOpsUserTasks,
  reassignProcTask,
  startProcAt,
  terminateProcInst
} from './procOps'

const mockedGet = vi.mocked(get)
const mockedPost = vi.mocked(post)

describe('procOps api', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('GET 接口路径正确且对动态参数编码', async () => {
    mockedGet.mockResolvedValue([])
    await listProcOpsDefinitions()
    expect(mockedGet).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/definitions`)

    await listProcOpsUserTasks('key / 1')
    expect(mockedGet).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/definitions/key%20%2F%201/user-tasks`)

    await listProcOpsInstanceUserTasks('pi-1')
    expect(mockedGet).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/instances/pi-1/user-tasks`)

    await listProcOpsActiveTasks('pi-1')
    expect(mockedGet).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/instances/pi-1/tasks`)

    await listProcOpsAudit({ procInstId: 'pi-1', limit: 50 })
    expect(mockedGet).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/audit`, {
      procInstId: 'pi-1',
      limit: 50
    })
  })

  it('POST 变更接口携带 reason 与目标参数', async () => {
    mockedPost.mockResolvedValue({})
    await terminateProcInst('pi-1', '清理')
    expect(mockedPost).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/instances/pi-1/terminate`, {
      reason: '清理'
    })

    await reassignProcTask('pi-1', 't-1', { assignee: 'LISI', reason: '请假' })
    expect(mockedPost).toHaveBeenLastCalledWith(
      `${PROC_OPS_BASE}/instances/pi-1/tasks/t-1/reassign`,
      { assignee: 'LISI', reason: '请假' }
    )

    await jumpProcInst('pi-1', { targetActivityId: 'review', assignee: 'LISI', reason: '修正' })
    expect(mockedPost).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/instances/pi-1/jump`, {
      targetActivityId: 'review',
      assignee: 'LISI',
      reason: '修正'
    })

    await startProcAt({
      procDefKey: 'demo',
      activityId: 'approve',
      assignee: 'ZHANGSAN',
      businessKey: 'BIZ-1',
      reason: '补录'
    })
    expect(mockedPost).toHaveBeenLastCalledWith(`${PROC_OPS_BASE}/instances/start-at`, {
      procDefKey: 'demo',
      activityId: 'approve',
      assignee: 'ZHANGSAN',
      businessKey: 'BIZ-1',
      reason: '补录'
    })
  })
})