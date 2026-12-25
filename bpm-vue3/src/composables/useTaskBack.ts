import { ref } from 'vue'
import type { SelectOption } from 'naive-ui'
import { backTask, getPreNodeInfo } from '@/api/task'
import type { ApprovalPayload, PreNodeItem, TaskResult, TaskVariables, TodoItem } from '@/api/types'
import { loadFallbackUsers } from '@/utils/participants'

/** 获取可退回节点失败兜底文案 */
export const DEFAULT_PRE_NODE_ERROR = '获取可退回节点失败'
/** 回退失败兜底文案 */
export const DEFAULT_BACK_ERROR = '回退失败'
/** 没有历史节点可退回时的提示 */
export const NO_PRE_NODE_ERROR = '当前节点没有可退回的历史节点'

/**
 * 可退回节点历史 → 下拉选项：value=nodeId，label 优先 nodeName。
 * 同一节点多次流转时按出现顺序去重（保留最早一条）。
 */
export function preNodesToOptions(nodes: PreNodeItem[]): SelectOption[] {
  const options: SelectOption[] = []
  const seen = new Set<string>()
  for (const node of nodes) {
    const value = (node?.nodeId ?? '').trim()
    if (!value || seen.has(value)) continue
    seen.add(value)
    options.push({ label: (node?.nodeName ?? '').trim() || value, value })
  }
  return options
}

/**
 * 可退回节点 → 该节点参与人（最新处理人）。
 *
 * <p>getPreNodeInfo 对每个前置节点保留最新一条审批记录，其 `submitUser` 即被退回节点的
 * 最新处理人；返回 `nodeId → [最新处理人]`，无处理人时映射为空数组（供上层用系统前 10 用户兜底）。</p>
 */
export function preNodeParticipants(nodes: PreNodeItem[]): Record<string, SelectOption[]> {
  const map: Record<string, SelectOption[]> = {}
  for (const node of nodes ?? []) {
    const nodeId = (node?.nodeId ?? '').trim()
    if (!nodeId || map[nodeId]) continue
    const handler = (node?.submitUser ?? '').trim()
    map[nodeId] = handler ? [{ label: handler, value: handler }] : []
  }
  return map
}

/**
 * 待办「回退」逻辑（U-06）。
 *
 * <p>打开前调 GET /api/v1/flow/tasks/{taskId}/previous-nodes?taskId= 取可退回节点；确认后
 * POST /api/v1/flow/tasks/{taskId}/back（taskId、nextNodeId、variables.comment）。
 * 回退到的节点若未配置固定处理人，需传 nextUser 否则任务无处理人；
 * 这里默认取该历史记录的原处理人（submitUser）接办。</p>
 */
export function useTaskBack() {
  const preparing = ref(false)
  const backing = ref(false)
  const prepareError = ref<string | null>(null)
  const backError = ref<string | null>(null)
  const preNodes = ref<PreNodeItem[]>([])
  const targetNodes = ref<SelectOption[]>([])
  /** 可退回节点 → 该节点最新处理人 */
  const nodeParticipants = ref<Record<string, SelectOption[]>>({})
  /** 节点取不到最新处理人时兜底的系统前 10 个用户 */
  const fallbackUsers = ref<SelectOption[]>([])

  /** 请求序号：丢弃过期的 prepare 响应 */
  let prepareSeq = 0

  /**
   * 拉取可退回节点。返回是否可继续打开弹窗；不可继续时错误写入 prepareError。
   */
  async function prepare(row: TodoItem): Promise<boolean> {
    const seq = ++prepareSeq
    preparing.value = true
    prepareError.value = null
    backError.value = null
    preNodes.value = []
    targetNodes.value = []
    nodeParticipants.value = {}
    fallbackUsers.value = []
    try {
      const result: TaskResult<unknown[]> = await getPreNodeInfo(row.taskId)
      if (seq !== prepareSeq) return false
      if (!result.ok) {
        prepareError.value = result.message || DEFAULT_PRE_NODE_ERROR
        return false
      }
      const nodes = Array.isArray(result.data) ? (result.data as PreNodeItem[]) : []
      preNodes.value = nodes
      targetNodes.value = preNodesToOptions(nodes)
      if (targetNodes.value.length === 0) {
        prepareError.value = NO_PRE_NODE_ERROR
        return false
      }
      nodeParticipants.value = preNodeParticipants(nodes)
      const needFallback = targetNodes.value.some(
        (node) => (nodeParticipants.value[String(node.value)] ?? []).length === 0
      )
      if (needFallback) {
        fallbackUsers.value = await loadFallbackUsers()
        if (seq !== prepareSeq) return false
      }
      return true
    } catch (err) {
      if (seq !== prepareSeq) return false
      prepareError.value = err instanceof Error ? err.message : DEFAULT_PRE_NODE_ERROR
      return false
    } finally {
      if (seq === prepareSeq) preparing.value = false
    }
  }

  /**
   * 执行回退。成功返回 true；失败把中文原因写入 backError。
   */
  async function back(row: TodoItem, payload: ApprovalPayload): Promise<boolean> {
    if (backing.value) return false
    const nextNodeId = (payload.targetNodeId ?? '').trim()
    if (!nextNodeId) {
      backError.value = '请选择退回的目标节点'
      return false
    }
    backing.value = true
    backError.value = null
    try {
      const target = preNodes.value.find((node) => (node.nodeId ?? '').trim() === nextNodeId)
      const nextUser = (payload.nextUser ?? '').trim() || (target?.submitUser ?? '').trim()
      const variables: TaskVariables = { comment: payload.opinion }
      if (nextUser) variables.nextUser = nextUser
      const result = await backTask({ taskId: row.taskId, nextNodeId, variables })
      if (!result.ok) {
        backError.value = result.message || DEFAULT_BACK_ERROR
        return false
      }
      return true
    } catch (err) {
      backError.value = err instanceof Error ? err.message : DEFAULT_BACK_ERROR
      return false
    } finally {
      backing.value = false
    }
  }

  /** 关闭/重置：使进行中的 prepare 失效 */
  function reset(): void {
    prepareSeq++
    preparing.value = false
    backing.value = false
    prepareError.value = null
    backError.value = null
    preNodes.value = []
    targetNodes.value = []
    nodeParticipants.value = {}
    fallbackUsers.value = []
  }

  return {
    preparing,
    backing,
    prepareError,
    backError,
    preNodes,
    targetNodes,
    nodeParticipants,
    fallbackUsers,
    prepare,
    back,
    reset
  }
}
