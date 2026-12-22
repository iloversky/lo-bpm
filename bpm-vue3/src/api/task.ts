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
 * 二期「任务管理」接口适配层（U-02）。
 *
 * <p>把存量 `/restOperate/**` 与新增 `/api/my/**` 的响应统一归一化为
 * `TaskResult{ok,data,count,message}`，并把 `variables` 序列化、`userName` 注入、
 * 参数编码全部收敛在此，页面/composable 不直接解析 `state`、不写接口路径。</p>
 *
 * <p>统一走 {@link requestRaw}（原始响应通道）：一是存量分页接口把 `count` 放在响应顶层，
 * 普通 `get()` 解包后只剩 `data` 会丢失总数；二是业务失败（`state:'F'` / `code!==0`）
 * 在此归一化成 `{ok:false,message}`，由页面原样展示中文错误；会话过期与网络异常仍由
 * 请求层错误拦截器统一处理（清登录态 + 统一提示）。</p>
 */

/** 任务接口路径常量（避免页面散落魔法字符串） */
export const TASK_ENDPOINTS = {
  TODO: '/restOperate/todo',
  QUERY_TODO: '/restOperate/queryToDoTasks',
  PROC_INST_INFO: '/restOperate/procInstInfo',
  START_PROC: '/restOperate/startProc',
  SUBMIT: '/restOperate/submit',
  BACK: '/restOperate/back',
  PRE_NODE_INFO: '/restOperate/getPreNodeInfo',
  NEXT_NODE_INFO: '/restOperate/getNextNodeInfo',
  ASSIGN: '/restOperate/assign',
  CONSULT: '/restOperate/consult',
  CONSULT_RESOLVE: '/restOperate/consultResolve',
  TASK_ASSIGN: '/restOperate/taskAssign',
  DELETE: '/restOperate/delete',
  APPROVED: '/restOperate/approved',
  FIND_HISTORY: '/restOperate/findHistory',
  OA_AGENT: '/restOperate/oa/agent',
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

/** 存量接口统一表单编码（Spring 方法参数绑定从 request.getParameter 取值） */
const TASK_FORM_HEADERS = {
  'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8'
} as const

/** 请求参数值类型：序列化为字符串后交给后端解析 */
type ParamValue = string | number | boolean | undefined | null
type TaskParams = Record<string, ParamValue>

type UserNameProvider = () => string

/**
 * userName 取值来源（C-04：使用登录名 authStore.username）。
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

/** 取当前登录名：显式参数优先（兼容代理等历史场景），否则读注入的 provider */
function currentUserName(explicit?: string): string {
  return explicit ?? userNameProvider()
}

/** state 成功取值（大小写不敏感，兼容 S/F、success/error、中文） */
const STATE_SUCCESS_VALUES = new Set(['s', 'success', 'ok', 'true', '1', 'y', 'yes'])
/** state 失败取值，含通知服务使用的 'E' */
const STATE_FAILURE_VALUES = new Set(['f', 'e', 'error', 'fail', 'false', '0', 'n', 'no'])

function isSuccessState(value: unknown): boolean {
  if (typeof value === 'boolean') return value
  if (typeof value !== 'string') return false
  const normalized = value.trim().toLowerCase()
  if (STATE_SUCCESS_VALUES.has(normalized) || normalized.includes('成功')) return true
  if (STATE_FAILURE_VALUES.has(normalized) || normalized.includes('失败') || normalized.includes('错误')) {
    return false
  }
  // 未知取值保守判定为失败，避免业务失败被静默当作成功
  return false
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

/** 提取中文提示，兼容 message / msg / resMsg 三种历史字段 */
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
 * <p>支持四类历史格式：
 * 1. 新 Result `{code:0,data,message}`；
 * 2. 存量 REST `{state:'S'|'F',count,data,message}`；
 * 3. 布尔成功标记 `{success:true,data}`；
 * 4. 裸数据（数组/字符串/对象，视为成功）。
 * 失败但无文案时回填 {@link TASK_DEFAULT_ERROR}，保证页面始终有可展示提示。</p>
 */
export function normalizeTaskResponse<T>(payload: unknown): TaskResult<T> {
  if (payload === null || payload === undefined) {
    return { ok: true, data: null, count: 0, message: '' }
  }
  if (!isPlainObject(payload)) {
    // 裸数据（如纯文本 'success' 或数组）透传为成功
    return { ok: true, data: payload as T, count: Array.isArray(payload) ? payload.length : 0, message: '' }
  }

  const record = payload as Record<string, unknown>
  let ok = true
  let message = readMessage(record)

  // 识别是否为「信封」响应（含 state/success/data/code 之一）。
  // 信封对象缺 data 时归一为 null，不能把整个响应体误当业务数据返回。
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
  // 总数优先级：顶层 count（存量分页）→ data.total（新增 PageResult）→ 数组长度
  const dataTotal = isPlainObject(record.data) ? toCount((record.data as Record<string, unknown>).total) : 0
  const count = toCount(record.count) || dataTotal || (Array.isArray(data) ? data.length : 0)

  return { ok, data, count, message }
}

/**
 * variables 序列化：对象 → JSON 字符串；已是字符串则原样透传；
 * 未传/空值 → '{}'（后端 submit/back/assign/delete 等直接 parseObject，传空会 NPE）。
 */
export function stringifyVariables(variables?: TaskVariables | string): string {
  if (variables === undefined || variables === null) return '{}'
  if (typeof variables === 'string') return variables || '{}'
  const text = JSON.stringify(variables)
  return text || '{}'
}

/** 把参数对象转成 form-urlencoded 请求体（自动跳过 undefined/null） */
function toFormParams(params: TaskParams): URLSearchParams {
  const form = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null) form.append(key, String(value))
  })
  return form
}

/** 构造存量接口请求配置：GET 走 query，POST 走 form-urlencoded */
function legacyConfig(method: 'GET' | 'POST', url: string, params: TaskParams): RawRequestConfig {
  const defined = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null)
  )
  if (method === 'GET') return { method: 'GET', url, params: defined }
  return { method: 'POST', url, data: toFormParams(params), headers: TASK_FORM_HEADERS }
}

/** 调用接口并归一化响应；网络/会话异常由请求层抛出，业务失败以 ok:false 返回 */
async function callTask<T>(config: RawRequestConfig): Promise<TaskResult<T>> {
  const response = await requestRaw(config)
  return normalizeTaskResponse<T>(response.data as unknown)
}

/* ==================== 存量 /restOperate/** 接口 ==================== */

/** 待办分页查询参数 */
export interface TodoQuery {
  procDefId?: string
  busKey?: string
  pageNo?: number
  pageSize?: number
  userName?: string
}

/** 查询我的待办（GET /restOperate/todo，分页在 variables 内，count 在响应顶层） */
export function listTodo(query: TodoQuery = {}): Promise<TaskResult<unknown[]>> {
  const { procDefId, busKey, pageNo = 1, pageSize = 10, userName } = query
  const variables = stringifyVariables({ pageNo, pageSize, ...(busKey ? { busKey } : {}) })
  return callTask<unknown[]>(
    legacyConfig('GET', TASK_ENDPOINTS.TODO, {
      userName: currentUserName(userName),
      procDefId,
      variables
    })
  )
}

/** 查询待办（GET /restOperate/queryToDoTasks，无分页无代理，作为备选） */
export function queryTodo(userName?: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>(
    legacyConfig('GET', TASK_ENDPOINTS.QUERY_TODO, { userName: currentUserName(userName) })
  )
}

/** 查询实例/任务详情参数 */
export interface ProcInfoQuery {
  procInstId?: string
  taskId?: string
  userName?: string
}

/** 查询流程实例或任务详情（GET /restOperate/procInstInfo） */
export function getProcInfo(query: ProcInfoQuery): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('GET', TASK_ENDPOINTS.PROC_INST_INFO, {
      userName: currentUserName(query.userName),
      procInstId: query.procInstId,
      taskId: query.taskId
    })
  )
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

/** 启动或再次提交流程（GET /restOperate/startProc） */
export function startProc(params: StartProcParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('GET', TASK_ENDPOINTS.START_PROC, {
      procDefId: params.procDefId,
      busKey: params.busKey,
      userName: currentUserName(params.userName),
      destActDefId: params.destActDefId,
      instId: params.instId,
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 提交任务参数 */
export interface SubmitTaskParams {
  taskId: string
  actDefId?: string
  destActDefId?: string
  variables?: TaskVariables | string
  userName?: string
}

/** 提交审批（POST /restOperate/submit） */
export function submitTask(params: SubmitTaskParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.SUBMIT, {
      taskId: params.taskId,
      actDefId: params.actDefId,
      destActDefId: params.destActDefId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 回退任务参数 */
export interface BackTaskParams {
  taskId: string
  nextNodeId: string
  variables?: TaskVariables | string
  userName?: string
}

/** 回退到指定节点（POST /restOperate/back） */
export function backTask(params: BackTaskParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.BACK, {
      taskId: params.taskId,
      nextNodeId: params.nextNodeId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 查询可退回节点（GET /restOperate/getPreNodeInfo） */
export function getPreNodeInfo(taskId: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>(legacyConfig('GET', TASK_ENDPOINTS.PRE_NODE_INFO, { taskId }))
}

/** 查询下一节点与候选人参数 */
export interface NextNodeQuery {
  procDefId: string
  actDefId?: string
  procInstId?: string
  variables?: TaskVariables | string
  userName?: string
}

/** 查询下一节点/候选人（GET /restOperate/getNextNodeInfo） */
export function getNextNodeInfo(query: NextNodeQuery): Promise<TaskResult<unknown[]>> {
  const variables = stringifyVariables({
    userName: currentUserName(query.userName),
    ...(typeof query.variables === 'string' ? safeParseVariables(query.variables) : (query.variables ?? {}))
  })
  return callTask<unknown[]>(
    legacyConfig('GET', TASK_ENDPOINTS.NEXT_NODE_INFO, {
      procDefId: query.procDefId,
      actDefId: query.actDefId,
      procInstId: query.procInstId,
      variables
    })
  )
}

/** 解析字符串 variables；非法 JSON 时忽略，避免抛错中断查询 */
function safeParseVariables(text: string): TaskVariables {
  try {
    const parsed: unknown = JSON.parse(text)
    return isPlainObject(parsed) ? (parsed as TaskVariables) : {}
  } catch {
    return {}
  }
}

/** 分办参数（variables.nextUser = 目标处理人） */
export interface AssignParams {
  procInstId: string
  taskId: string
  variables?: TaskVariables | string
  userName?: string
}

/** 分办（POST /restOperate/assign） */
export function assignTask(params: AssignParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.ASSIGN, {
      procInstId: params.procInstId,
      taskId: params.taskId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 委派（POST /restOperate/consult） */
export function consultTask(params: AssignParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.CONSULT, {
      procInstId: params.procInstId,
      taskId: params.taskId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 被委派人处理完成（POST /restOperate/consultResolve） */
export function consultResolve(params: {
  taskId: string
  variables?: TaskVariables | string
  userName?: string
}): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.CONSULT_RESOLVE, {
      taskId: params.taskId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(params.variables)
    })
  )
}

/** 转办参数（后端直接换处理人） */
export interface TaskAssignParams {
  procInstId: string
  /** 任务 ID（并行多待办时必须传，精确定位要转办的任务） */
  taskId?: string
  userToId: string
}

/** 转办（POST /restOperate/taskAssign） */
export function taskAssign(params: TaskAssignParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.TASK_ASSIGN, {
      procInstId: params.procInstId,
      taskId: params.taskId,
      userToId: params.userToId
    })
  )
}

/** 终止流程参数 */
export interface TerminateParams {
  procInstId: string
  taskId: string
  reason?: string
  userName?: string
}

/** 终止流程（POST /restOperate/delete，variables 带 action=Delete 与 comment） */
export function terminateProc(params: TerminateParams): Promise<TaskResult<unknown>> {
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.DELETE, {
      userName: currentUserName(params.userName),
      taskId: params.taskId,
      procInstId: params.procInstId,
      variables: stringifyVariables({ action: 'Delete', comment: params.reason ?? '' })
    })
  )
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

/** 查询我的已办（GET /restOperate/approved，count 在响应顶层） */
export function listApproved(query: ApprovedQuery = {}): Promise<TaskResult<unknown[]>> {
  const { procDefId, busKey, flowStatus, pageNo = 1, pageSize = 10, userName } = query
  const variables = stringifyVariables({
    pageNo,
    pageSize,
    flowStatus: flowStatus ?? '',
    ...(busKey ? { busKey } : {})
  })
  return callTask<unknown[]>(
    legacyConfig('GET', TASK_ENDPOINTS.APPROVED, {
      userName: currentUserName(userName),
      procDefId,
      variables
    })
  )
}

/** 查询审批历史时间线（GET /restOperate/findHistory） */
export function findHistory(procInstId: string): Promise<TaskResult<unknown[]>> {
  return callTask<unknown[]>(legacyConfig('GET', TASK_ENDPOINTS.FIND_HISTORY, { procInstId }))
}

/** 查询代理人列表（GET /restOperate/oa/agent），用于待办代理标识 */
export function listAgents(userName?: string): Promise<TaskResult<string[]>> {
  return callTask<string[]>(legacyConfig('GET', TASK_ENDPOINTS.OA_AGENT, { userName: currentUserName(userName) }))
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

/** 撤回任务参数（U-14 / U-10 共用）：当前全部待办 taskId、目标节点、说明、归还处理人 */
export interface RecallTaskParams {
  taskIds: string[]
  targetNodeId: string
  comment?: string
  /** 任务无固定办理人时指定处理人（发起人撤回传发起人登录名） */
  nextUser?: string
  userName?: string
}

/**
 * 撤回任务（POST /restOperate/back + variables.action=Recall）。
 * <p>taskId 传当前全部待办 ID 的逗号拼接，后端校验所有待办都在列表内（即下一环节未处理）
 * 才允许撤回；失败返回 Recall Failed 等原始消息，由上层映射中文提示。</p>
 */
export function recallTask(params: RecallTaskParams): Promise<TaskResult<unknown>> {
  const variables: TaskVariables = {
    action: 'Recall',
    comment: params.comment ?? ''
  }
  if (params.nextUser) variables.nextUser = params.nextUser
  return callTask<unknown>(
    legacyConfig('POST', TASK_ENDPOINTS.BACK, {
      taskId: params.taskIds.join(','),
      nextNodeId: params.targetNodeId,
      userName: currentUserName(params.userName),
      variables: stringifyVariables(variables)
    })
  )
}
