import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ProcInstItem } from '@/api/types'

vi.mock('@/api/procOps', () => ({
  listProcOpsDefinitions: vi.fn(),
  listProcOpsUserTasks: vi.fn(),
  listProcOpsInstanceUserTasks: vi.fn(),
  listProcOpsActiveTasks: vi.fn(),
  terminateProcInst: vi.fn(),
  reassignProcTask: vi.fn(),
  jumpProcInst: vi.fn(),
  startProcAt: vi.fn(),
  listProcOpsAudit: vi.fn()
}))

vi.mock('@/utils/feedback', () => ({
  showError: vi.fn()
}))

import {
  jumpProcInst,
  listProcOpsActiveTasks,
  listProcOpsAudit,
  listProcOpsDefinitions,
  listProcOpsInstanceUserTasks,
  listProcOpsUserTasks,
  reassignProcTask,
  startProcAt,
  terminateProcInst
} from '@/api/procOps'
import { showError } from '@/utils/feedback'
import { useProcOps } from './useProcOps'

const INST: ProcInstItem = {
  procInstId: 'pi-1',
  systemName: '演示',
  procName: '报销',
  startUser: 'admin',
  busKey: 'BIZ-1',
  submitUser: 'admin',
  startTime: '2026-12-21 10:00:00',
  endTime: null,
  curNode: '审批',
  runStat: '1',
  modelId: '1'
}

function setup() {
  const message = {
    success: vi.fn(),
    warning: vi.fn(),
    error: vi.fn()
  }
  const reload = vi.fn().mockResolvedValue(undefined)
  const ops = useProcOps(message, reload)
  return { ops, message, reload }
}

describe('useProcOps', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('终止实例：原因与二次确认必填，成功后关闭并刷新列表', async () => {
    const { ops, message, reload } = setup()
    ops.openTerminate(INST)
    expect(ops.terminateVisible.value).toBe(true)

    await ops.submitTerminate()
    expect(message.warning).toHaveBeenCalledWith('请填写操作原因')
    expect(terminateProcInst).not.toHaveBeenCalled()

    ops.terminateReason.value = '重复流程'
    await ops.submitTerminate()
    expect(message.warning).toHaveBeenCalledWith('请勾选确认终止该流程实例')
    expect(terminateProcInst).not.toHaveBeenCalled()

    vi.mocked(terminateProcInst).mockResolvedValueOnce({ ended: true })
    ops.terminateConfirm.value = true
    await ops.submitTerminate()
    expect(terminateProcInst).toHaveBeenCalledWith('pi-1', '重复流程')
    expect(message.success).toHaveBeenCalledWith('流程实例已终止')
    expect(ops.terminateVisible.value).toBe(false)
    expect(reload).toHaveBeenCalled()
  })

  it('活动任务与改派：按任务 ID 精准改派并刷新任务与列表', async () => {
    const { ops, message, reload } = setup()
    const task = {
      id: 't-1',
      name: '初审',
      taskDefinitionKey: 'review',
      processInstanceId: 'pi-1',
      processDefinitionId: 'def:1',
      assignee: 'ZHANGSAN',
      owner: null
    }
    vi.mocked(listProcOpsActiveTasks).mockResolvedValueOnce({
      instance: {
        id: 'pi-1',
        processDefinitionId: 'def:1',
        processDefinitionKey: 'demo',
        businessKey: 'BIZ-1',
        name: '报销',
        ended: false,
        suspended: false
      },
      tasks: [task]
    })
    await ops.openTasks(INST)
    expect(listProcOpsActiveTasks).toHaveBeenCalledWith('pi-1')
    expect(ops.activeTasks.value).toHaveLength(1)

    vi.mocked(listProcOpsActiveTasks).mockResolvedValue({
      instance: {
        id: 'pi-1',
        processDefinitionId: 'def:1',
        processDefinitionKey: 'demo',
        businessKey: 'BIZ-1',
        name: '报销',
        ended: false,
        suspended: false
      },
      tasks: [{ ...task, assignee: 'LISI' }]
    })
    ops.openReassign(task)
    await ops.submitReassign()
    expect(message.warning).toHaveBeenCalledWith('请填写操作原因')

    vi.mocked(reassignProcTask).mockResolvedValueOnce({
      procInstId: 'pi-1',
      taskId: 't-1',
      assignee: 'LISI'
    })
    ops.reassignAssignee.value = 'LISI'
    ops.reassignReason.value = '休假'
    await ops.submitReassign()
    expect(reassignProcTask).toHaveBeenCalledWith('pi-1', 't-1', { assignee: 'LISI', reason: '休假' })
    expect(ops.reassignVisible.value).toBe(false)
    expect(listProcOpsActiveTasks).toHaveBeenCalledTimes(2)
    expect(reload).toHaveBeenCalled()
  })

  it('节点跳转：过滤多实例节点，要求目标/办理人/原因/确认齐全', async () => {
    const { ops, message, reload } = setup()
    vi.mocked(listProcOpsInstanceUserTasks).mockResolvedValueOnce({
      userTasks: [
        { id: 'review', name: '初审', multiInstance: false },
        { id: 'countersign', name: '会签', multiInstance: true }
      ]
    })
    await ops.openJump(INST)
    expect(ops.jumpNodes.value).toHaveLength(2)
    expect(ops.jumpSelectableNodes.value.map((n) => n.id)).toEqual(['review'])
    expect(ops.jumpMultiCount.value).toBe(1)

    await ops.submitJump()
    expect(message.warning).toHaveBeenCalledWith('请选择目标节点')

    ops.jumpTargetActivityId.value = 'review'
    ops.jumpAssignee.value = 'WANGWU'
    ops.jumpReason.value = '补材料'
    await ops.submitJump()
    expect(message.warning).toHaveBeenCalledWith('请勾选确认执行节点跳转')
    expect(jumpProcInst).not.toHaveBeenCalled()

    vi.mocked(jumpProcInst).mockResolvedValueOnce({
      procInstId: 'pi-1',
      targetActivityId: 'review',
      assignee: 'WANGWU',
      taskIds: ['t-2']
    })
    ops.jumpConfirm.value = true
    await ops.submitJump()
    expect(jumpProcInst).toHaveBeenCalledWith('pi-1', {
      targetActivityId: 'review',
      assignee: 'WANGWU',
      reason: '补材料'
    })
    expect(ops.jumpVisible.value).toBe(false)
    expect(reload).toHaveBeenCalled()
  })

  it('按节点启动：加载定义与节点、过滤多实例并提交', async () => {
    const { ops, message, reload } = setup()
    vi.mocked(listProcOpsDefinitions).mockResolvedValueOnce([
      { id: 'def:1', deploymentId: 'd1', key: 'demo', name: '报销', version: 1 }
    ])
    vi.mocked(listProcOpsUserTasks).mockResolvedValueOnce({
      userTasks: [
        { id: 'review', name: '初审', multiInstance: false },
        { id: 'mi', name: '会签', multiInstance: true }
      ]
    })
    await ops.openStart()
    expect(ops.startDefinitions.value).toHaveLength(1)
    await ops.handleStartProcDefChange('demo')
    expect(listProcOpsUserTasks).toHaveBeenCalledWith('demo')
    expect(ops.startSelectableNodes.value.map((n) => n.id)).toEqual(['review'])
    expect(ops.startMultiCount.value).toBe(1)

    ops.startProcDefKey.value = 'demo'
    ops.startActivityId.value = 'review'
    ops.startAssignee.value = 'ZHANGSAN'
    ops.startReason.value = '补录'
    ops.startConfirm.value = true
    vi.mocked(startProcAt).mockResolvedValueOnce({
      procInstId: 'pi-9',
      procDefId: 'def:1',
      activityId: 'review',
      assignee: 'ZHANGSAN'
    })
    await ops.submitStart()
    expect(startProcAt).toHaveBeenCalledWith({
      procDefKey: 'demo',
      activityId: 'review',
      assignee: 'ZHANGSAN',
      businessKey: undefined,
      reason: '补录'
    })
    expect(message.success).toHaveBeenCalledWith('已启动流程实例 pi-9')
    expect(ops.startVisible.value).toBe(false)
    expect(reload).toHaveBeenCalled()
  })

  it('运维审计：按选中实例过滤，失败走统一错误提示', async () => {
    const { ops } = setup()
    vi.mocked(listProcOpsAudit).mockResolvedValueOnce([
      {
        id: 'a1',
        operator: 'ADMIN',
        procInstId: 'pi-1',
        procDefId: 'def:1',
        taskId: 't-1',
        action: 'REASSIGN',
        target: 'LISI',
        reason: '休假',
        result: 'SUCCESS',
        errorMessage: null,
        clientIp: '127.0.0.1',
        createdAt: '2026-12-21 10:00:00'
      }
    ])
    await ops.openAudit(INST)
    expect(listProcOpsAudit).toHaveBeenCalledWith({ procInstId: 'pi-1', limit: 50 })
    expect(ops.auditRows.value).toHaveLength(1)

    vi.mocked(listProcOpsAudit).mockRejectedValueOnce(new Error('无权访问'))
    await ops.loadAudit()
    expect(showError).toHaveBeenCalledWith(expect.anything(), '无权访问')
  })
})