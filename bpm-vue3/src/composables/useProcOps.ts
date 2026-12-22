import { computed, ref } from 'vue'
import { showError } from '@/utils/feedback'
import type { ProcInstItem } from '@/api/types'
import {
  jumpProcInst,
  listProcOpsActiveTasks,
  listProcOpsAudit,
  listProcOpsDefinitions,
  listProcOpsInstanceUserTasks,
  listProcOpsUserTasks,
  reassignProcTask,
  startProcAt,
  terminateProcInst,
  type ProcOpsAuditItem,
  type ProcOpsDefinition,
  type ProcOpsTask,
  type ProcOpsUserTask
} from '@/api/procOps'

export interface ProcOpsMessage {
  success: (text: string) => void
  warning: (text: string) => void
  error: (text: string) => void
}

/**
 * 四期 Q-27~Q-30：流程实例管理页“管理员流程运维”组合式函数。
 *
 * <p>统一管理终止、活动任务改派、节点跳转、按节点启动、运维审计的弹窗状态与接口调用；
 * 所有变更操作均要求填写原因，危险操作额外勾选确认。</p>
 */
export function useProcOps(message: ProcOpsMessage, reload: () => void | Promise<void>) {
  const submitting = ref(false)

  const terminateVisible = ref(false)
  const terminateTarget = ref<ProcInstItem | null>(null)
  const terminateReason = ref('')
  const terminateConfirm = ref(false)

  const tasksVisible = ref(false)
  const tasksInstId = ref('')
  const tasksLoading = ref(false)
  const activeTasks = ref<ProcOpsTask[]>([])

  const reassignVisible = ref(false)
  const reassignTarget = ref<ProcOpsTask | null>(null)
  const reassignAssignee = ref('')
  const reassignReason = ref('')

  const jumpVisible = ref(false)
  const jumpInstId = ref('')
  const jumpNodesLoading = ref(false)
  const jumpNodes = ref<ProcOpsUserTask[]>([])
  const jumpTargetActivityId = ref('')
  const jumpAssignee = ref('')
  const jumpReason = ref('')
  const jumpConfirm = ref(false)
  const jumpSelectableNodes = computed(() => jumpNodes.value.filter((node) => !node.multiInstance))
  const jumpMultiCount = computed(() => jumpNodes.value.filter((node) => node.multiInstance).length)

  const startVisible = ref(false)
  const startDefinitions = ref<ProcOpsDefinition[]>([])
  const startProcDefKey = ref<string>('')
  const startNodes = ref<ProcOpsUserTask[]>([])
  const startActivityId = ref<string>('')
  const startAssignee = ref('')
  const startBusinessKey = ref('')
  const startReason = ref('')
  const startConfirm = ref(false)
  const startSelectableNodes = computed(() => startNodes.value.filter((node) => !node.multiInstance))
  const startMultiCount = computed(() => startNodes.value.filter((node) => node.multiInstance).length)

  const auditVisible = ref(false)
  const auditLoading = ref(false)
  const auditRows = ref<ProcOpsAuditItem[]>([])
  const auditScope = ref<string | null>(null)

  function errorText(err: unknown, fallback: string): string {
    return err instanceof Error && err.message ? err.message : fallback
  }

  /** 终止实例弹窗（仅运行中实例可用） */
  function openTerminate(row: ProcInstItem): void {
    terminateTarget.value = row
    terminateReason.value = ''
    terminateConfirm.value = false
    terminateVisible.value = true
  }

  async function submitTerminate(): Promise<void> {
    const row = terminateTarget.value
    if (!row) return
    const reason = terminateReason.value.trim()
    if (!reason) {
      message.warning('请填写操作原因')
      return
    }
    if (!terminateConfirm.value) {
      message.warning('请勾选确认终止该流程实例')
      return
    }
    submitting.value = true
    try {
      await terminateProcInst(row.procInstId, reason)
      message.success('流程实例已终止')
      terminateVisible.value = false
      await reload()
    } catch (err) {
      showError(message, errorText(err, '终止流程实例失败'))
    } finally {
      submitting.value = false
    }
  }

  /** 活动任务列表/改派 */
  async function openTasks(row: ProcInstItem): Promise<void> {
    tasksInstId.value = row.procInstId
    activeTasks.value = []
    tasksVisible.value = true
    await loadTasks()
  }

  async function loadTasks(): Promise<void> {
    if (!tasksInstId.value) return
    tasksLoading.value = true
    try {
      const res = await listProcOpsActiveTasks(tasksInstId.value)
      activeTasks.value = res.tasks ?? []
    } catch (err) {
      showError(message, errorText(err, '加载活动任务失败'))
    } finally {
      tasksLoading.value = false
    }
  }

  function openReassign(task: ProcOpsTask): void {
    reassignTarget.value = task
    reassignAssignee.value = task.assignee ?? ''
    reassignReason.value = ''
    reassignVisible.value = true
  }

  async function submitReassign(): Promise<void> {
    const task = reassignTarget.value
    if (!task || !tasksInstId.value) return
    const assignee = reassignAssignee.value.trim()
    const reason = reassignReason.value.trim()
    if (!assignee) {
      message.warning('请填写目标办理人账号')
      return
    }
    if (!reason) {
      message.warning('请填写操作原因')
      return
    }
    submitting.value = true
    try {
      await reassignProcTask(tasksInstId.value, task.id, { assignee, reason })
      message.success('任务办理人已改派')
      reassignVisible.value = false
      await loadTasks()
      await reload()
    } catch (err) {
      showError(message, errorText(err, '改派任务失败'))
    } finally {
      submitting.value = false
    }
  }

  /** 节点跳转 */
  async function openJump(row: ProcInstItem): Promise<void> {
    jumpInstId.value = row.procInstId
    jumpNodes.value = []
    jumpTargetActivityId.value = ''
    jumpAssignee.value = ''
    jumpReason.value = ''
    jumpConfirm.value = false
    jumpVisible.value = true
    jumpNodesLoading.value = true
    try {
      const res = await listProcOpsInstanceUserTasks(row.procInstId)
      jumpNodes.value = res.userTasks ?? []
    } catch (err) {
      showError(message, errorText(err, '加载流程节点失败'))
    } finally {
      jumpNodesLoading.value = false
    }
  }

  async function submitJump(): Promise<void> {
    if (!jumpInstId.value) return
    const targetActivityId = jumpTargetActivityId.value
    const assignee = jumpAssignee.value.trim()
    const reason = jumpReason.value.trim()
    if (!targetActivityId) {
      message.warning('请选择目标节点')
      return
    }
    if (!assignee) {
      message.warning('请填写目标办理人账号')
      return
    }
    if (!reason) {
      message.warning('请填写操作原因')
      return
    }
    if (!jumpConfirm.value) {
      message.warning('请勾选确认执行节点跳转')
      return
    }
    submitting.value = true
    try {
      await jumpProcInst(jumpInstId.value, { targetActivityId, assignee, reason })
      message.success('节点跳转成功')
      jumpVisible.value = false
      await reload()
    } catch (err) {
      showError(message, errorText(err, '节点跳转失败'))
    } finally {
      submitting.value = false
    }
  }

  /** 按节点启动新实例 */
  async function openStart(): Promise<void> {
    startDefinitions.value = []
    startProcDefKey.value = ''
    startNodes.value = []
    startActivityId.value = ''
    startAssignee.value = ''
    startBusinessKey.value = ''
    startReason.value = ''
    startConfirm.value = false
    startVisible.value = true
    try {
      startDefinitions.value = await listProcOpsDefinitions()
    } catch (err) {
      showError(message, errorText(err, '加载流程定义失败'))
    }
  }

  async function handleStartProcDefChange(key: string): Promise<void> {
    startProcDefKey.value = key
    startActivityId.value = ''
    startNodes.value = []
    if (!key) return
    try {
      const res = await listProcOpsUserTasks(key)
      startNodes.value = res.userTasks ?? []
    } catch (err) {
      showError(message, errorText(err, '加载流程节点失败'))
    }
  }

  async function submitStart(): Promise<void> {
    const procDefKey = startProcDefKey.value
    const activityId = startActivityId.value
    const assignee = startAssignee.value.trim()
    const reason = startReason.value.trim()
    if (!procDefKey) {
      message.warning('请选择流程定义')
      return
    }
    if (!activityId) {
      message.warning('请选择启动节点')
      return
    }
    if (!assignee) {
      message.warning('请填写目标办理人账号')
      return
    }
    if (!reason) {
      message.warning('请填写操作原因')
      return
    }
    if (!startConfirm.value) {
      message.warning('请勾选确认按节点启动流程')
      return
    }
    submitting.value = true
    try {
      const res = await startProcAt({
        procDefKey,
        activityId,
        assignee,
        businessKey: startBusinessKey.value.trim() || undefined,
        reason
      })
      message.success(`已启动流程实例 ${res.procInstId}`)
      startVisible.value = false
      await reload()
    } catch (err) {
      showError(message, errorText(err, '按节点启动失败'))
    } finally {
      submitting.value = false
    }
  }

  /** 运维审计查询 */
  async function openAudit(row?: ProcInstItem): Promise<void> {
    auditScope.value = row ? row.procInstId : null
    auditRows.value = []
    auditVisible.value = true
    await loadAudit()
  }

  async function loadAudit(): Promise<void> {
    auditLoading.value = true
    try {
      auditRows.value = await listProcOpsAudit({
        procInstId: auditScope.value || undefined,
        limit: 50
      })
    } catch (err) {
      showError(message, errorText(err, '加载运维审计失败'))
    } finally {
      auditLoading.value = false
    }
  }

  return {
    submitting,
    terminateVisible,
    terminateTarget,
    terminateReason,
    terminateConfirm,
    openTerminate,
    submitTerminate,
    tasksVisible,
    tasksInstId,
    tasksLoading,
    activeTasks,
    openTasks,
    loadTasks,
    reassignVisible,
    reassignTarget,
    reassignAssignee,
    reassignReason,
    openReassign,
    submitReassign,
    jumpVisible,
    jumpInstId,
    jumpNodesLoading,
    jumpNodes,
    jumpTargetActivityId,
    jumpAssignee,
    jumpReason,
    jumpConfirm,
    jumpSelectableNodes,
    jumpMultiCount,
    openJump,
    submitJump,
    startVisible,
    startDefinitions,
    startProcDefKey,
    startNodes,
    startActivityId,
    startAssignee,
    startBusinessKey,
    startReason,
    startConfirm,
    startSelectableNodes,
    startMultiCount,
    openStart,
    handleStartProcDefChange,
    submitStart,
    auditVisible,
    auditLoading,
    auditRows,
    auditScope,
    openAudit,
    loadAudit
  }
}