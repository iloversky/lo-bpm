import { ref } from 'vue'
import { findHistory, recallTask } from '@/api/task'
import type { ApprovedItem, HistoryItem, TaskResult } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import {
  DEFAULT_RECALL_HISTORY_ERROR,
  NO_PENDING_TASK_ERROR,
  normalizeRecallError
} from './useStartedRecall'

/** 撤回确认弹窗说明文案（我的已办：撤回至本人节点） */
export const DONE_RECALL_CONFIRM_TIP =
  '确认撤回该流程至你最近一次审批的节点？仅下一环节未处理时可撤回，下一环节已处理时将撤回失败。'
/** 找不到本人已办节点 */
export const NO_OWN_NODE_ERROR = '未找到你在该流程中的已办节点，无法撤回'
/** 当前已在本人已办节点 */
export const ALREADY_AT_OWN_NODE_ERROR = '流程当前已在你的已办节点，无需撤回'
/** 未取到登录人 */
export const NO_LOGIN_USER_ERROR = '未获取到当前登录人，无法撤回'

/**
 * 从审批历史解析「撤回至本人节点」的目标与当前待办（C-12）。
 *
 * <p>目标 = submitUser 为当前登录人、已提交（submitDate 非空）记录中**时间最新**的 nodeId；
 * 当前待办 = submitDate 为空的记录 taskId；同时返回本人的全部已办节点便于上层判断。</p>
 */
export function analyzeDoneRecallHistory(
  history: HistoryItem[],
  loginUser: string
): {
  targetNodeId: string
  targetNodeName: string
  pendingTaskIds: string[]
  pendingNodeIds: string[]
  ownNodeIds: string[]
} {
  const user = (loginUser ?? '').trim().toUpperCase()
  const rows = Array.isArray(history) ? history : []
  const ownSubmitted = rows
    .filter((item) => {
      const submitUser = (item?.submitUser ?? '').trim().toUpperCase()
      const submitDate = (item?.submitDate ?? '').trim()
      const nodeId = (item?.nodeId ?? '').trim()
      return Boolean(user && submitUser === user && submitDate && nodeId)
    })
    .slice()
    .sort((a, b) => String(a.submitDate).localeCompare(String(b.submitDate)))
  const target = ownSubmitted[ownSubmitted.length - 1]

  const pending = rows.filter((item) => {
    const taskId = (item?.taskId ?? '').trim()
    const submitDate = (item?.submitDate ?? '').trim()
    return Boolean(taskId && !submitDate)
  })

  return {
    targetNodeId: (target?.nodeId ?? '').trim(),
    targetNodeName: (target?.nodeName ?? '').trim(),
    pendingTaskIds: pending.map((item) => (item.taskId ?? '').trim()),
    pendingNodeIds: pending.map((item) => (item.nodeId ?? '').trim()),
    ownNodeIds: ownSubmitted.map((item) => (item.nodeId ?? '').trim())
  }
}

/**
 * 我的已办「撤回」逻辑（U-10）。
 *
 * <p>prepare 调 findHistory(procInstId)，取当前登录人最新已提交记录 nodeId 为目标、
 * 无 submitDate 的待办 taskId 为撤回对象；确认后复用 recallTask（back + action=Recall），
 * nextUser 传当前登录人。失败经 normalizeRecallError 转中文。</p>
 */
export function useDoneRecall() {
  const authStore = useAuthStore()
  const preparing = ref(false)
  const recalling = ref(false)
  const prepareError = ref<string | null>(null)
  const recallError = ref<string | null>(null)
  const targetNodeId = ref('')
  const targetNodeName = ref('')
  const pendingTaskIds = ref<string[]>([])
  const loginUser = ref('')

  /** 请求序号：丢弃过期的 prepare 响应 */
  let prepareSeq = 0

  /** 准备撤回：加载审批历史并解析目标节点与当前待办；成功才打开确认弹窗 */
  async function prepare(row: ApprovedItem): Promise<boolean> {
    const seq = ++prepareSeq
    preparing.value = true
    prepareError.value = null
    recallError.value = null
    targetNodeId.value = ''
    targetNodeName.value = ''
    pendingTaskIds.value = []
    loginUser.value = ''

    const procInstId = (row?.procInstId ?? '').trim()
    if (!procInstId) {
      prepareError.value = '缺少流程实例号，无法撤回'
      preparing.value = false
      return false
    }
    const user = (authStore.username ?? '').trim()
    if (!user) {
      prepareError.value = NO_LOGIN_USER_ERROR
      preparing.value = false
      return false
    }
    loginUser.value = user
    try {
      const result: TaskResult<unknown[]> = await findHistory(procInstId)
      if (seq !== prepareSeq) return false
      if (!result.ok) {
        prepareError.value = result.message || DEFAULT_RECALL_HISTORY_ERROR
        return false
      }
      const history = Array.isArray(result.data) ? (result.data as HistoryItem[]) : []
      const analyzed = analyzeDoneRecallHistory(history, user)
      if (!analyzed.targetNodeId) {
        prepareError.value = NO_OWN_NODE_ERROR
        return false
      }
      if (analyzed.pendingTaskIds.length === 0) {
        prepareError.value = NO_PENDING_TASK_ERROR
        return false
      }
      if (analyzed.pendingNodeIds.length > 0 &&
          analyzed.pendingNodeIds.every((nodeId) => nodeId === analyzed.targetNodeId)) {
        prepareError.value = ALREADY_AT_OWN_NODE_ERROR
        return false
      }
      targetNodeId.value = analyzed.targetNodeId
      targetNodeName.value = analyzed.targetNodeName
      pendingTaskIds.value = analyzed.pendingTaskIds
      return true
    } catch (err) {
      if (seq !== prepareSeq) return false
      prepareError.value = err instanceof Error ? err.message : DEFAULT_RECALL_HISTORY_ERROR
      return false
    } finally {
      if (seq === prepareSeq) preparing.value = false
    }
  }

  /** 执行撤回：成功返回 true；失败把中文原因写入 recallError */
  async function recall(_row: ApprovedItem, comment?: string): Promise<boolean> {
    if (recalling.value) return false
    recallError.value = null
    if (!targetNodeId.value || pendingTaskIds.value.length === 0 || !loginUser.value) {
      recallError.value = '缺少撤回所需的任务信息，请重新打开撤回'
      return false
    }
    recalling.value = true
    try {
      const result = await recallTask({
        taskIds: pendingTaskIds.value,
        targetNodeId: targetNodeId.value,
        comment: (comment ?? '').trim(),
        nextUser: loginUser.value
      })
      if (!result.ok) {
        recallError.value = normalizeRecallError(result.message)
        return false
      }
      return true
    } catch (err) {
      recallError.value = normalizeRecallError(err instanceof Error ? err.message : '')
      return false
    } finally {
      recalling.value = false
    }
  }

  /** 关闭/重置：使进行中的 prepare 失效并清空状态 */
  function reset(): void {
    prepareSeq++
    preparing.value = false
    recalling.value = false
    prepareError.value = null
    recallError.value = null
    targetNodeId.value = ''
    targetNodeName.value = ''
    pendingTaskIds.value = []
    loginUser.value = ''
  }

  return {
    preparing,
    recalling,
    prepareError,
    recallError,
    targetNodeId,
    targetNodeName,
    pendingTaskIds,
    loginUser,
    prepare,
    recall,
    reset
  }
}
