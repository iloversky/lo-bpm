import { ref } from 'vue'
import { findHistory, recallTask } from '@/api/task'
import type { HistoryItem, StartedItem, TaskResult } from '@/api/types'

/** 撤回失败兜底文案 */
export const DEFAULT_RECALL_ERROR = '撤回失败'
/** 加载历史失败兜底文案 */
export const DEFAULT_RECALL_HISTORY_ERROR = '加载审批历史失败，无法撤回'
/** 撤回确认弹窗说明文案 */
export const RECALL_CONFIRM_TIP =
  '确认撤回该流程至发起人节点？仅下一环节未处理时可撤回，下一环节已处理时将撤回失败。'
/** 无待办可撤回时提示 */
export const NO_PENDING_TASK_ERROR = '当前没有可撤回的待办任务（下一环节可能已处理）'
/** 已处于发起人节点提示 */
export const ALREADY_AT_START_NODE_ERROR = '流程当前已在发起人节点，无需撤回'
/** 无发起人节点提示 */
export const NO_TARGET_NODE_ERROR = '无法确定发起人节点，无法撤回'

/**
 * 把撤回接口的英文错误映射为中文提示（C-08 已确认口径）。
 *
 * <p>后端 submitTo 撤回校验失败返回 `Recall Failed: Task has been processed...` 等英文消息；
 * 命中 `Recall Failed` 前缀转中文，其余错误原样显示。</p>
 */
export function normalizeRecallError(message: string | null | undefined): string {
  const text = (message ?? '').trim()
  if (!text) return DEFAULT_RECALL_ERROR
  if (/^Recall Failed/i.test(text)) {
    if (/processed/i.test(text)) {
      return '撤回失败：下一环节已处理，无法撤回'
    }
    return '撤回失败：任务已被处理，无法撤回'
  }
  return text
}

/** 从审批历史解析撤回目标节点与当前待办任务 */
export function analyzeRecallHistory(history: HistoryItem[]): {
  targetNodeId: string
  pendingTaskIds: string[]
  pendingNodeIds: string[]
} {
  const target = history.find((item) => {
    const nodeId = (item?.nodeId ?? '').trim()
    const submitDate = (item?.submitDate ?? '').trim()
    return Boolean(nodeId && submitDate)
  })
  const pending = history.filter((item) => {
    const taskId = (item?.taskId ?? '').trim()
    const submitDate = (item?.submitDate ?? '').trim()
    return Boolean(taskId && !submitDate)
  })
  return {
    targetNodeId: (target?.nodeId ?? '').trim(),
    pendingTaskIds: pending.map((item) => (item.taskId ?? '').trim()),
    pendingNodeIds: pending.map((item) => (item.nodeId ?? '').trim())
  }
}

/**
 * 我的发起「撤回」逻辑（U-14）。
 *
 * <p>打开前 prepare 调 findHistory(procInstId)：目标节点取第一条已提交记录的 nodeId（发起人节点），
 * 当前全部未提交待办的 taskId 拼成列表；确认后 recallTask 调 back + variables.action=Recall，
 * nextUser 取发起人（任务无固定办理人时回到发起人）。失败经 normalizeRecallError 转中文。</p>
 */
export function useStartedRecall() {
  const preparing = ref(false)
  const recalling = ref(false)
  const prepareError = ref<string | null>(null)
  const recallError = ref<string | null>(null)
  const targetNodeId = ref('')
  const pendingTaskIds = ref<string[]>([])

  /** 请求序号：丢弃过期的 prepare 响应 */
  let prepareSeq = 0

  /**
   * 准备撤回：加载审批历史并解析目标节点与当前待办。
   * 返回是否可继续打开确认弹窗；不可继续时错误写入 prepareError。
   */
  async function prepare(row: StartedItem): Promise<boolean> {
    const seq = ++prepareSeq
    preparing.value = true
    prepareError.value = null
    recallError.value = null
    targetNodeId.value = ''
    pendingTaskIds.value = []
    const procInstId = (row?.procInstId ?? '').trim()
    if (!procInstId) {
      prepareError.value = '缺少流程实例号，无法撤回'
      preparing.value = false
      return false
    }
    try {
      const result: TaskResult<unknown[]> = await findHistory(procInstId)
      if (seq !== prepareSeq) return false
      if (!result.ok) {
        prepareError.value = result.message || DEFAULT_RECALL_HISTORY_ERROR
        return false
      }
      const history = Array.isArray(result.data) ? (result.data as HistoryItem[]) : []
      const analyzed = analyzeRecallHistory(history)
      if (!analyzed.targetNodeId) {
        prepareError.value = NO_TARGET_NODE_ERROR
        return false
      }
      if (analyzed.pendingTaskIds.length === 0) {
        prepareError.value = NO_PENDING_TASK_ERROR
        return false
      }
      if (analyzed.pendingNodeIds.every((nodeId) => nodeId === analyzed.targetNodeId)) {
        prepareError.value = ALREADY_AT_START_NODE_ERROR
        return false
      }
      targetNodeId.value = analyzed.targetNodeId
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

  /**
   * 执行撤回。成功返回 true；失败把中文原因写入 recallError。
   */
  async function recall(row: StartedItem, comment?: string): Promise<boolean> {
    if (recalling.value) return false
    recallError.value = null
    if (!targetNodeId.value || pendingTaskIds.value.length === 0) {
      recallError.value = '缺少撤回所需的任务信息，请重新打开撤回'
      return false
    }
    const nextUser = (row?.startUser ?? '').trim()
    recalling.value = true
    try {
      const result = await recallTask({
        taskIds: pendingTaskIds.value,
        targetNodeId: targetNodeId.value,
        comment: (comment ?? '').trim(),
        ...(nextUser ? { nextUser } : {})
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
    pendingTaskIds.value = []
  }

  return {
    preparing,
    recalling,
    prepareError,
    recallError,
    targetNodeId,
    pendingTaskIds,
    prepare,
    recall,
    reset
  }
}
