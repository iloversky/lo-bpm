import { ref } from 'vue'
import type { SelectOption } from 'naive-ui'
import {
  getNextNodeInfo,
  getProcInfo,
  submitTask,
  type NextNodeQuery,
  type SubmitTaskParams
} from '@/api/task'
import type {
  ApprovalPayload,
  NextNodeItem,
  ParticipantItem,
  ProcInstDetail,
  TaskResult,
  TaskVariables,
  TodoItem
} from '@/api/types'
import { loadFallbackUsers } from '@/utils/participants'

/** 提交弹窗下一节点展示项（含多实例标记、是否并行分支、默认参与人） */
export interface NextNodePreview {
  nodeId: string
  label: string
  /** 多实例节点：提交弹窗应支持人员多选 */
  multi: boolean
  multiInstanceType?: 'parallel' | 'sequential' | null
  /** 多实例集合变量名（如 users） */
  collectionVariable?: string | null
  /** 多实例元素变量（如 user） */
  elementVariable?: string | null
  /** 多实例基数表达式或固定值 */
  cardinality?: string | null
  /** 位于并行网关分支 */
  parallel?: boolean
  /** 流程结束节点，无需选择处理人 */
  isEnd: boolean
  /** 节点配置解析出的默认参与人 */
  participants: SelectOption[]
}

/** 提交前的准备信息：详情 + 下一节点 / 目标节点参与人 */
export interface SubmitContext {
  /** 提交所需 actDefId：优先详情 curNodeId，回退到列表 nodeId */
  actDefId: string
  procDefId: string
  procInstId: string
  /** 目标节点下拉项（getNextNodeInfo 返回的全部可达节点） */
  nextNodes: SelectOption[]
  /** 下一节点完整展示项：并行节点各节点人员、多实例多选标识 */
  nextNodePreviews: NextNodePreview[]
  /** 目标节点 → 该节点参与人（getNextNodeInfo 的 nextUserInfo；空数组表示未取到） */
  nodeParticipants: Record<string, SelectOption[]>
  /** 目标节点未取到参与人时列出的系统前 10 个用户（兜底） */
  fallbackUsers: SelectOption[]
  /** 结束节点（order<0，流程结束）的 nodeId：选中后无需处理人，也不走兜底用户 */
  endNodeIds: string[]
  /** 详情是否成功加载（失败时仍允许提交，只是缺少候选） */
  detailOk: boolean
}

const DEFAULT_PREPARE_ERROR = '加载提交信息失败'
const DEFAULT_SUBMIT_ERROR = '提交失败'

/** 目标节点是否结束事件（order<0，流程到此结束，无需选择处理人） */
export function isEndNextNode(node: NextNodeItem | null): boolean {
  return typeof node?.order === 'number' && node.order < 0
}

/** 提取结束节点（order<0）的 nodeId 列表，供提交弹窗隐藏处理人下拉 */
export function parseEndNodeIds(nodes: unknown[]): string[] {
  const ids: string[] = []
  const seen = new Set<string>()
  for (const raw of nodes ?? []) {
    const node = raw as NextNodeItem | null
    const value = (node?.nodeId ?? '').trim()
    if (!value || seen.has(value) || !isEndNextNode(node)) continue
    seen.add(value)
    ids.push(value)
  }
  return ids
}

/**
 * 解析 getNextNodeInfo 返回的目标节点候选。
 *
 * <p>每个节点含 `nodeId/nodeName`，value=nodeId、label 优先 nodeName；
 * 同节点去重并按返回顺序保留（后端已按 order 排序）。结束事件（order<0）名称由后端
 * 兜底为“节点未命名(id)”，这里统一显示为“流程结束”。</p>
 */
export function parseNextNodes(nodes: unknown[]): SelectOption[] {
  const options: SelectOption[] = []
  const seen = new Set<string>()
  for (const raw of nodes) {
    const node = raw as NextNodeItem | null
    const value = (node?.nodeId ?? '').trim()
    if (!value || seen.has(value)) continue
    seen.add(value)
    const isEnd = isEndNextNode(node)
    const name = (node?.nodeName ?? '').trim()
    options.push({ label: isEnd ? '流程结束' : name || value, value })
  }
  return options
}

/**
 * 解析 getNextNodeInfo 返回的各目标节点参与人（nextUserInfo）。
 *
 * <p>返回 `节点ID → 参与人下拉项`：value=username（提交时作为 nextUser 回传）、
 * label 优先 realname；节点内去重，未配置参与人的节点映射为空数组（供上层兜底）。</p>
 */
export function parseNodeParticipants(nodes: unknown[]): Record<string, SelectOption[]> {
  const map: Record<string, SelectOption[]> = {}
  for (const raw of nodes ?? []) {
    const node = raw as NextNodeItem | null
    const nodeId = (node?.nodeId ?? '').trim()
    if (!nodeId || map[nodeId]) continue
    const options: SelectOption[] = []
    const seen = new Set<string>()
    const users = Array.isArray(node?.nextUserInfo) ? (node?.nextUserInfo as ParticipantItem[]) : []
    for (const user of users) {
      const value = (user?.username ?? '').trim()
      if (!value || seen.has(value)) continue
      seen.add(value)
      options.push({ label: (user?.realname ?? '').trim() || value, value })
    }
    map[nodeId] = options
  }
  return map
}

/**
 * 解析下一节点完整展示项：保留顺序、多实例标记及默认参与人。
 * multi=true 的节点前端人员选择框为多选，否则单选；结束节点不选处理人。
 */
export function parseNextNodePreviews(nodes: unknown[]): NextNodePreview[] {
  const participantsMap = parseNodeParticipants(nodes)
  const result: NextNodePreview[] = []
  const seen = new Set<string>()
  for (const raw of nodes ?? []) {
    const node = raw as NextNodeItem | null
    const nodeId = (node?.nodeId ?? '').trim()
    if (!nodeId || seen.has(nodeId)) continue
    seen.add(nodeId)
    const isEnd = isEndNextNode(node)
    const name = (node?.nodeName ?? '').trim()
    const type = node?.multiInstanceType
    const cardinality =
      node?.cardinality === null || node?.cardinality === undefined
        ? null
        : String(node.cardinality)
    result.push({
      nodeId,
      label: isEnd ? '流程结束' : name || nodeId,
      multi: node?.multi === true,
      multiInstanceType: type === 'parallel' || type === 'sequential' ? type : null,
      collectionVariable: node?.collectionVariable ?? null,
      elementVariable: node?.elementVariable ?? null,
      cardinality,
      parallel: node?.parallel === true,
      isEnd,
      participants: participantsMap[nodeId] ?? []
    })
  }
  return result
}

/**
 * 候选节点自身未取到参与人（或没有候选节点）时需要加载系统前 10 个用户兜底。
 * 结束节点（流程结束）不需要处理人，不触发兜底。
 */
function needsFallbackUsers(ctx: SubmitContext): boolean {
  if (ctx.nextNodes.length === 0) return true
  const endIds = new Set(ctx.endNodeIds)
  return ctx.nextNodes.some(
    (node) =>
      !endIds.has(String(node.value)) &&
      (ctx.nodeParticipants[String(node.value)] ?? []).length === 0
  )
}

/**
 * 待办「提交」逻辑（U-05）。
 *
 * <p>提交前先取详情（GET /api/v1/flow/process-instances/{procInstId}）补齐 procDefId/actDefId/procInstId，
 * 再取下一节点候选（GET /api/v1/flow/process-instances/next-node-candidates）；确认后 POST /api/v1/flow/tasks/{taskId}/submit，
 * variables 携带 comment / nextUser / action / skip（skip 留空走常规 submit 分支）。
 * userName 由适配层自动注入登录名（C-04）。</p>
 */
export function useTaskSubmit() {
  const submitting = ref(false)
  const preparing = ref(false)
  const prepareError = ref<string | null>(null)
  const submitError = ref<string | null>(null)
  const context = ref<SubmitContext | null>(null)

  /** 请求序号：prepare 与 submit 各用独立序号，丢弃过期响应 */
  let prepareSeq = 0

  /**
   * 准备提交上下文。详情/候选接口失败时记录错误但不抛，返回 context 供页面决定是否继续。
   */
  async function prepare(row: TodoItem): Promise<SubmitContext> {
    const seq = ++prepareSeq
    preparing.value = true
    prepareError.value = null
    submitError.value = null

    // 兜底：以列表行里的字段作为最小上下文，详情成功后再覆盖
    const base: SubmitContext = {
      actDefId: (row.nodeId || '').trim(),
      procDefId: (row.procDefId || '').trim(),
      procInstId: (row.procInstId || '').trim(),
      nextNodes: [],
      nextNodePreviews: [],
      nodeParticipants: {},
      fallbackUsers: [],
      endNodeIds: [],
      detailOk: false
    }

    try {
      const detailResult: TaskResult<unknown> = await getProcInfo({ taskId: row.taskId })
      if (seq !== prepareSeq) return base
      if (!detailResult.ok) {
        prepareError.value = detailResult.message || DEFAULT_PREPARE_ERROR
      } else {
        const detail = (detailResult.data ?? {}) as ProcInstDetail
        base.detailOk = true
        base.actDefId = (detail.curNodeId || base.actDefId || '').split(',')[0].trim()
        base.procDefId = detail.procDefId || base.procDefId
        base.procInstId = detail.procInstId || base.procInstId
      }

      if (base.procDefId && base.actDefId) {
        const query: NextNodeQuery = {
          procDefId: base.procDefId,
          actDefId: base.actDefId,
          procInstId: base.procInstId
        }
        const nodeResult: TaskResult<unknown[]> = await getNextNodeInfo(query)
        if (seq !== prepareSeq) return base
        if (!nodeResult.ok) {
          prepareError.value = prepareError.value || nodeResult.message || DEFAULT_PREPARE_ERROR
        } else {
          const nodes = Array.isArray(nodeResult.data) ? nodeResult.data : []
          base.nextNodes = parseNextNodes(nodes)
          base.nextNodePreviews = parseNextNodePreviews(nodes)
          base.nodeParticipants = parseNodeParticipants(nodes)
          base.endNodeIds = parseEndNodeIds(nodes)
        }
      }
    } catch (err) {
      if (seq !== prepareSeq) return base
      prepareError.value = err instanceof Error ? err.message : DEFAULT_PREPARE_ERROR
    }
    if (seq !== prepareSeq) return base
    if (needsFallbackUsers(base)) {
      base.fallbackUsers = await loadFallbackUsers()
      if (seq !== prepareSeq) return base
    }
    context.value = base
    preparing.value = false
    return base
  }

  /**
   * 提交任务。成功返回 true（页面负责关闭弹窗、刷新列表、提示成功）；
   * 失败返回 false 并把中文错误写入 submitError，由页面透传展示。
   *
   * <p>D-01 修复：普通审批提交始终由流程引擎按 BPMN 定义原生 complete 流转，
   * 不再带 skip/destActDefId 绕过网关（条件分支/并行分支由引擎自行判断）；
   * 提交弹窗只展示下一节点预览，不要求用户指定目标节点。</p>
   */
  async function submit(row: TodoItem, payload: ApprovalPayload, ctx: SubmitContext): Promise<boolean> {
    if (submitting.value) return false
    submitError.value = null
    submitting.value = true
    try {
      const variables: TaskVariables = {
        comment: payload.opinion,
        // action 取 Constant.BPM_TYPE 中的 "Submit"（首字母大写）：存量 findHistory 按该类型取审批记录
        action: 'Submit'
      }
      // 下一节点按节点分别指定处理人；多实例节点 users 可为多人
      if (payload.nextAssignments && payload.nextAssignments.length > 0) {
        variables.nextAssignments = payload.nextAssignments.map((item) => ({
          nodeId: item.nodeId,
          users: [...item.users]
        }))
        // 单节点单人时兼容旧 nextUser 语义，后端优先按 nextAssignments 处理
        if (
          payload.nextAssignments.length === 1 &&
          payload.nextAssignments[0].users.length === 1
        ) {
          variables.nextUser = payload.nextAssignments[0].users[0]
        }
      } else if (payload.nextUser) {
        variables.nextUser = payload.nextUser
      }
      const params: SubmitTaskParams = {
        taskId: row.taskId,
        actDefId: ctx.actDefId || undefined,
        variables
      }
      const result: TaskResult<unknown> = await submitTask(params)
      if (!result.ok) {
        submitError.value = result.message || DEFAULT_SUBMIT_ERROR
        return false
      }
      return true
    } catch (err) {
      submitError.value = err instanceof Error ? err.message : DEFAULT_SUBMIT_ERROR
      return false
    } finally {
      submitting.value = false
    }
  }

  /** 关闭/重置：使进行中的 prepare 响应失效 */
  function reset(): void {
    prepareSeq++
    context.value = null
    prepareError.value = null
    submitError.value = null
    preparing.value = false
    submitting.value = false
  }

  return {
    submitting,
    preparing,
    prepareError,
    submitError,
    context,
    prepare,
    submit,
    reset
  }
}
