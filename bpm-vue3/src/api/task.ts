import { useAuthStore } from '@/stores/auth'
import {
  RESULT_SUCCESS_CODE,
  type PageResult,
  type ProcessDefItem,
  type TaskResult,
  type TaskVariables
} from './types'
import { requestRaw, type RawRequestConfig } from '@/utils/request'

/**
 * 任务中心接口适配层。
 *
 * <p>存量流程操作全部迁移至统一 REST 接口 `/api/v1/flow/**`：
 * 请求使用 JSON Body / Query，响应统一 `Result<T>`，列表统一 `PageResult<T>`。
 * `variables` 直接作为 JSON 对象提交，不再序列化嵌套字符串；`username` 表示当前处理人，
 * 由适配层自动注入当前登录人（单测可注入 provider 覆盖）。</p>
 */

/** 统一流程接口路径常量（避免页面散落魔法字符串） */
export const TASK_ENDPOINTS = {
  TODO: '/api/v1/flow/tasks',
  QUERY_TODO: '/api/v1/flow/tasks/pending',
  TASKS: '/api/v1/flow/tasks',
  APPROVED: '/api/v1/flow/tasks/approved',
  RECALL: '/api/v1/flow/tasks/recall',
  PROCESS_INSTANCES: '/api/v1/flow/process-instances',
  START_PROC: '/api/v1/flow/process-instances',
  NEXT_NODE_INFO: '/api/v1/flow/process-instances/next-node-candidates',
  AGENTS: '/api/v1/flow/agents',
  // 以下为动作型接口的基础路径（实际请求拼接 taskId / procInstId）
  SUBMIT: '/api/v1/flow/tasks',
  BACK: '/api/v1/flow/tasks',
  PRE_NODE_INFO: '/api/v1/flow/tasks',
  ASSIGN: '/api/v1/flow/tasks',
  CONSULT: '/api/v1/flow/tasks',
  CONSULT_RESOLVE: '/api/v1/flow/tasks',
  TASK_ASSIGN: '/api/v1/flow/tasks',
  DELETE: '/api/v1/flow/process-instances',
  FIND_HISTORY: '/api/v1/flow/process-instances',
  MY_STARTED: '/api/my/started',
  MY_APPROVED: '/api/my/approved',
  MY_READ_TODO: '/api/my/read-todo',
  MY_READ_DONE: '/api/my/read-done',
  MY_READ: '/api/my/read',
  MY_TERMINATE: '/api/my/terminate',
  MY_USERS: '/api/my/users',
  PROCESS_DEFS: '/api/process-defs'
} as const

/** 业务失败且后端未给出文案时的兜底提示 */
export const TASK_DEFAULT_ERROR = '操作失败，请稍后重试'

type UserNameProvider = () => string

/**
 * userName 取值来源（当前处理人，默认使用登录名 authStore.username）。
 * 默认实现延迟读取 store，保证调用发生在 Pinia 激活之后；单测可注入固定 provider 解耦。
 */
let userNameProvider: UserNameProvider = () => useAuthStore().username

/** 注入 userName 取值来源（供联调/单测覆盖，业务代码无需调用） */
export function setTaskUserNameProvider(provider: UserNameProvider): void {
  userNameProvider = provider
}

/** 恢复默认 userName 取值来源 */
export function resetTaskUserNameProvider(): void {
  userNameProvider = () => useAuthStore().username
}

/** 取当前处理人登录名：显式参数优先，否则读注入的 provider */
function currentUserName(explicit?: string): string {
  return explicit ?? userNameProvider()
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isSuccessState(value: unknown): boolean {
  if (typeof value === 'boolean') return value
  if (typeof value !== 'string') return false
  const normalized = value.trim().toLowerCase()
  return normalized === 's' || normalized === 'success' || normalized === 'ok' || normalized === 'true'
}

/** 提取中文提示，兼容 message / msg / resMsg 三种字段 */
function readMessage(record: Record<string, unknown>): string {
  const message = record.message ?? record.msg ?? record.resMsg
  return typeof message === 'string' ? message : ''
}

/** count 归一化：number 原样、数字字符串转换、其余为 0 */
function toCount(value: unknown): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value)
    return Number.isFinite(parsed) ? parsed : 0
  }
  return 0
}

/**
 * 统一响应归一化（纯函数，便于单测）。
 *
 * <p>支持四类格式：
 * 1. 标准 Result `{code:0,data,message}`；
 * 2. 旧 REST `{state:'S'|'F',count,data,message}`（兼容保留）；
 * 3. 布尔成功标记 `{success:true,data}`；
 * 4. 裸数据（数组/字符串/对象，视为成功）。</p>
 */
export function normalizeTaskResponse<T>(payload: unknown): TaskResult<T> {
  if (payload === null || payload === undefined) {
    return { ok: true, data: null, count: 0, message: '' }
  }
  if (!isPlainObject(payload)) {
    return { ok: true, data: payload as T, count: Array.isArray(payload) ? payload.length : 0, message: '' }
  }

  const record = payload
  let ok = true
  let message = readMessage(record)

  const isEnvelope = 'state' in record || 'success' in record || 'code' in record || 'data' in record
  if ('state' in record) {
    ok = isSuccessState(record.state)
  } else if ('success' in record) {
    const flag = record.success
    ok = flag === true || flag === 'true'
  } else if ('code' in record && typeof record.code === 'number') {
    ok = record.code === RESULT_SUCCESS_CODE
  }
  if (!ok && !message) message = TASK_DEFAULT_ERROR

  const data = (isEnvelope ? (record.data ?? null) : payload) as T | null
  // 总数优先级：顶层 count（旧分页）→ data.total（PageResult）→ 数组长度
  const dataTotal = isPlainObject(record.data) ? toCount((record.data as Record<string, unknown>).total) : 0
  const count = toCount(record.count) || dataTotal || (Array.isArray(data) ? data.length : 0)

  return { ok, data, count, message }
}

/** 解析字符串 variables；非法 JSON 时忽略，避免抛错中断请求 */
function safeParseVariables(text: string): TaskVariables {
  try {
    const parsed: unknown = JSON.parse(text)
    return isPlainObject(parsed) ? (parsed as TaskVariables) : {}
  } catch {
    return {}
  }
}

/** 统一把 variables 转为 JSON 对象（兼容历史调用传入字符串） */
export function toVariablesObject(variables?: TaskVariables | string): TaskVariables {
  if (variables === undefined || variables === null) return {}
  if (typeof variables === 'string') return safeParseVariables(variables)
  return { ...variables }
}

/** 兼容历史工具导出：对象序列化为 JSON 字符串，空值归一为 '{}' */
export function stringifyVariables(variables?: TaskVariables | string): string {
  if (variables === undefined || variables === null) return '{}'
  if (typeof variables === 'string') return variables || '{}'
  return JSON.stringify(variables) || '{}'
}

/** 调用接口并归一化响应；网络/会话异常由请求层抛出，业务失败以 ok:false 返回 */
async function callTask<T>(config: RawRequestConfig): Promise<TaskResult<T>> {
  const response = await requestRaw(config)
  return normalizeTaskResponse<T>(response.data as unknown)
}

function taskPath(taskId: string, action?: string): string {
  const base = `${TASK_ENDPOINTS.TASKS}/${encodeURIComponent(taskId)}`
  return action ? `${base}/${action}` : base
}

/* ==================== 统一 /api/v1/flow/** 接口 ==================== */

/** 待办分页查询参数 */
export interface TodoQuery {
  procDefId?: string
  busKey?: string
  /** 沿用页面分页字段名 pageNo，请求层映射为 pageNum */
  pageNo?: number
  pageSize?: number
  userName?: string
}

/** 查询我的待办（GET /api/v1/flow/tasks） */
export function listTodo(query: TodoQuery = {}): Promise<TaskResult<PageResult<unknown>>> {
  const { procDefId, busKey, pageNo = 1, pageSize = 10, userName } = query
  return callTask<PageResult<unknown>>({
    method: 'GET',
    url: TASK_ENDPOINTS.TODO,
    params: {
      username: currentUserName(userName),
      procDefId,
      busKey,
      pageNum: pageNo,
      pageSize
    }
  })
}

/** 查询待办（GET /api/v1/flow/tasks/pending，无分页无代理，作为备选） */
export function queryTodo(userName?: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({
    method: 'GET',
    url: TASK_ENDPOINTS.QUERY_TODO,
    params: { username: currentUserName(userName) }
  })
}

/** 查询实例/任务详情参数 */
export interface ProcInfoQuery {
  procInstId?: string
  taskId?: string
  userName?: string
}

/** 查询流程实例或任务详情（GET /api/v1/flow/tasks/{taskId} 或 /process-instances/{procInstId}） */
export function getProcInfo(query: ProcInfoQuery): Promise<TaskResult<unknown>> {
  if (query.taskId) {
    return callTask<unknown>({
      method: 'GET',
      url: taskPath(query.taskId),
      params: { username: currentUserName(query.userName) }
    })
  }
  const procInstId = (query.procInstId ?? '').trim()
  return callTask<unknown>({
    method: 'GET',
    url: `${TASK_ENDPOINTS.PROCESS_INSTANCES}/${encodeURIComponent(procInstId)}`,
    params: { username: currentUserName(query.userName) }
  })
}

/** 启动流程参数 */
export interface StartProcParams {
  procDefId: string
  busKey?: string
  instId?: string
  destActDefId?: string
  variables?: TaskVariables | string
  userName?: string
}

/** 启动或再次提交流程（POST /api/v1/flow/process-instances） */
export function startProc(params: StartProcParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: TASK_ENDPOINTS.START_PROC,
    data: {
      procDefId: params.procDefId,
      instId: params.instId,
      busKey: params.busKey,
      startNodeId: params.destActDefId,
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 提交任务参数 */
export interface SubmitTaskParams {
  taskId: string
  actDefId?: string
  destActDefId?: string
  variables?: TaskVariables | string
  userName?: string
}

/** 提交审批（POST /api/v1/flow/tasks/{taskId}/submit） */
export function submitTask(params: SubmitTaskParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: taskPath(params.taskId, 'submit'),
    data: {
      actDefId: params.actDefId,
      destinationNodeId: params.destActDefId,
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 回退任务参数 */
export interface BackTaskParams {
  taskId: string
  nextNodeId: string
  variables?: TaskVariables | string
  userName?: string
}

/** 回退到指定节点（POST /api/v1/flow/tasks/{taskId}/back） */
export function backTask(params: BackTaskParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: taskPath(params.taskId, 'back'),
    data: {
      targetNodeId: params.nextNodeId,
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 查询可退回节点（GET /api/v1/flow/tasks/{taskId}/previous-nodes） */
export function getPreNodeInfo(taskId: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({
    method: 'GET',
    url: taskPath(taskId, 'previous-nodes')
  })
}

/** 查询下一节点与候选人参数 */
export interface NextNodeQuery {
  procDefId: string
  actDefId?: string
  procInstId?: string
  variables?: TaskVariables | string
  userName?: string
}

/** 查询下一节点/候选人（POST /api/v1/flow/process-instances/next-node-candidates） */
export function getNextNodeInfo(query: NextNodeQuery): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({
    method: 'POST',
    url: TASK_ENDPOINTS.NEXT_NODE_INFO,
    data: {
      procDefId: query.procDefId,
      actDefId: query.actDefId,
      procInstId: query.procInstId,
      username: currentUserName(query.userName),
      variables: toVariablesObject(query.variables)
    }
  })
}

/** 分办参数（variables.nextUser = 目标处理人） */
export interface AssignParams {
  procInstId: string
  taskId: string
  variables?: TaskVariables | string
  userName?: string
}

/** 分办（POST /api/v1/flow/tasks/{taskId}/assign） */
export function assignTask(params: AssignParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: taskPath(params.taskId, 'assign'),
    data: {
      procInstId: params.procInstId,
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 委派（POST /api/v1/flow/tasks/{taskId}/delegate） */
export function consultTask(params: AssignParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: taskPath(params.taskId, 'delegate'),
    data: {
      procInstId: params.procInstId,
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 被委派人处理完成（POST /api/v1/flow/tasks/{taskId}/delegate-complete） */
export function consultResolve(params: {
  taskId: string
  variables?: TaskVariables | string
  userName?: string
}): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: taskPath(params.taskId, 'delegate-complete'),
    data: {
      username: currentUserName(params.userName),
      variables: toVariablesObject(params.variables)
    }
  })
}

/** 转办参数（后端直接换处理人） */
export interface TaskAssignParams {
  procInstId: string
  /** 任务 ID（并行多待办时必须传，精确定位要转办的任务） */
  taskId?: string
  userToId: string
}

/** 转办（POST /api/v1/flow/tasks/{taskId}/transfer 或 /process-instances/{procInstId}/transfer） */
export function taskAssign(params: TaskAssignParams): Promise<TaskResult<unknown>> {
  const taskId = (params.taskId ?? '').trim()
  const url = taskId
    ? taskPath(taskId, 'transfer')
    : `${TASK_ENDPOINTS.PROCESS_INSTANCES}/${encodeURIComponent(params.procInstId)}/transfer`
  return callTask<unknown>({
    method: 'POST',
    url,
    data: {
      procInstId: params.procInstId,
      targetUserId: params.userToId
    }
  })
}

/** 终止流程参数 */
export interface TerminateParams {
  procInstId: string
  taskId: string
  reason?: string
  userName?: string
}

/** 终止流程（POST /api/v1/flow/process-instances/{procInstId}/terminate） */
export function terminateProc(params: TerminateParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: `${TASK_ENDPOINTS.PROCESS_INSTANCES}/${encodeURIComponent(params.procInstId)}/terminate`,
    data: {
      taskId: params.taskId,
      reason: params.reason ?? '',
      username: currentUserName(params.userName)
    }
  })
}

/** 已办分页查询参数 */
export interface ApprovedQuery {
  procDefId?: string
  busKey?: string
  flowStatus?: string
  pageNo?: number
  pageSize?: number
  userName?: string
}

/** 查询我的已办（GET /api/v1/flow/tasks/approved） */
export function listApproved(query: ApprovedQuery = {}): Promise<TaskResult<PageResult<unknown>>> {
  const { procDefId, busKey, flowStatus, pageNo = 1, pageSize = 10, userName } = query
  return callTask<PageResult<unknown>>({
    method: 'GET',
    url: TASK_ENDPOINTS.APPROVED,
    params: {
      username: currentUserName(userName),
      procDefId,
      busKey,
      flowStatus,
      pageNum: pageNo,
      pageSize
    }
  })
}

/** 查询审批历史时间线（GET /api/v1/flow/process-instances/{procInstId}/history） */
export function findHistory(procInstId: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({
    method: 'GET',
    url: `${TASK_ENDPOINTS.PROCESS_INSTANCES}/${encodeURIComponent(procInstId)}/history`
  })
}

/** 查询代理人列表（GET /api/v1/flow/agents），用于待办代理标识 */
export function listAgents(userName?: string): Promise<TaskResult<string[]>> {
  return callTask<string[]>({
    method: 'GET',
    url: TASK_ENDPOINTS.AGENTS,
    params: { username: currentUserName(userName) }
  })
}

/* ==================== 新增 /api/my/** 接口 ==================== */

/** 通用分页查询参数（新增接口走 Result 契约，字段名对齐后端 PageParam） */
export interface MyListQuery {
  pageNum?: number
  pageSize?: number
  /** 我的发起：运行状态 '1'=运行中 / '0'=已结束 / 空=全部 */
  status?: string
  /** 我的发起：业务单号模糊查询 */
  busKey?: string
  [key: string]: string | number | undefined
}

/** 我的发起列表（GET /api/my/started） */
export function listMyStarted(query: MyListQuery = {}): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({ method: 'GET', url: TASK_ENDPOINTS.MY_STARTED, params: query })
}

/** 我的已办列表（GET /api/my/approved，服务端按会话登录人过滤） */
export function listMyApproved(query: MyListQuery = {}): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({ method: 'GET', url: TASK_ENDPOINTS.MY_APPROVED, params: query })
}

/** 我的待阅列表（GET /api/my/read-todo） */
export function listMyReadTodo(query: MyListQuery = {}): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({ method: 'GET', url: TASK_ENDPOINTS.MY_READ_TODO, params: query })
}

/** 我的已阅列表（GET /api/my/read-done） */
export function listMyReadDone(query: MyListQuery = {}): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>({ method: 'GET', url: TASK_ENDPOINTS.MY_READ_DONE, params: query })
}

/** 标记已阅（POST /api/my/read，body {ids:[]}，单条/批量共用） */
export function markRead(ids: Array<string | number>): Promise<TaskResult<unknown>> {
  return callTask<unknown>({ method: 'POST', url: TASK_ENDPOINTS.MY_READ, data: { ids } })
}

/** 读取 PageResult 列表的便捷断言（供 composable 使用，空值兜底为 []） */
export function pageListOf(result: TaskResult<unknown>): unknown[] {
  const data = result.data as PageResult<unknown> | null
  return Array.isArray(data?.list) ? data.list : []
}

/** 加签选人：查询可选用户（GET /api/my/users?keyword=，空关键字返回前 100 条） */
export function listUsers(keyword?: string): Promise<TaskResult<unknown[]>> {
  const kw = (keyword ?? '').trim()
  return callTask<unknown[]>({
    method: 'GET',
    url: TASK_ENDPOINTS.MY_USERS,
    params: kw ? { keyword: kw } : {}
  })
}

/** 可发起流程定义选项（GET /api/process-defs，返回已部署流程 key/名称/版本） */
export function listProcessDefs(): Promise<TaskResult<ProcessDefItem[]>> {
  return callTask<ProcessDefItem[]>({ method: 'GET', url: TASK_ENDPOINTS.PROCESS_DEFS })
}

/** 发起人终止本人实例（POST /api/my/terminate，body {procInstId, comment}） */
export function terminateStarted(procInstId: string, reason: string): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: TASK_ENDPOINTS.MY_TERMINATE,
    data: { procInstId, comment: reason }
  })
}

/** 撤回任务参数（当前全部待办 taskId、目标节点、说明、归还处理人） */
export interface RecallTaskParams {
  taskIds: string[]
  targetNodeId: string
  comment?: string
  /** 任务无固定办理人时指定处理人（发起人撤回传发起人登录名） */
  nextUser?: string
  userName?: string
}

/**
 * 撤回任务（POST /api/v1/flow/tasks/recall）。
 * <p>taskIds 传当前全部待办 ID，后端校验所有待办都在列表内（即下一环节未处理）才允许撤回。</p>
 */
export function recallTask(params: RecallTaskParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>({
    method: 'POST',
    url: TASK_ENDPOINTS.RECALL,
    data: {
      taskIds: params.taskIds,
      targetNodeId: params.targetNodeId,
      comment: params.comment ?? '',
      nextUser: params.nextUser,
      username: currentUserName(params.userName)
    }
  })
}