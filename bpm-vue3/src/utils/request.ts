import axios, {
  type AxiosError,
  type AxiosRequestConfig,
  type AxiosResponse,
  type InternalAxiosRequestConfig
} from 'axios'
import { RESULT_SUCCESS_CODE } from '@/api/types'
import { notifyError, SESSION_TIMEOUT_ERROR_CODE as SESSION_TIMEOUT_CODE } from './errorNotifier'

// 会话过期码由 errorNotifier 定义（提示层据此跳过提示），在此 re-export 保持既有导入兼容
export { SESSION_TIMEOUT_ERROR_CODE as SESSION_TIMEOUT_CODE } from './errorNotifier'

/** 会话过期时后端 SessionInterceptor 写入的响应头及其值（见 SessionInterceptor.preHandle） */
export const SESSION_TIMEOUT_HEADER = 'logStat'
export const SESSION_TIMEOUT_VALUE = 'timeout'

/** 会话过期时后端重定向的目标（非 AJAX 请求场景） */
export const LOGIN_PATH = '/login'

/** 标识 AJAX 的请求头：后端只有识别到该头才写 logStat 响应头，否则返回 302 */
export const AJAX_HEADER = 'X-Requested-With'
export const AJAX_HEADER_VALUE = 'XMLHttpRequest'

/** 默认网络超时（毫秒），可由单次请求的 config.timeout 覆盖 */
export const DEFAULT_REQUEST_TIMEOUT_MS = 15000

/** 业务失败码（后端统一响应 Result.code 非 0 为失败，此处取通用值） */
export const BIZ_ERROR_CODE = 1
/** 未登录（后端 Session 校验失败时 Result.code=1002 / HTTP 401） */
export const NOT_LOGIN_RESULT_CODE = 1002
/** 网络异常错误码 */
export const NETWORK_ERROR_CODE = -1

/** 面向用户展示的兜底文案 */
export const DEFAULT_ERROR_MESSAGE = '操作失败，请稍后重试'
export const NETWORK_ERROR_MESSAGE = '网络异常，请稍后重试'
export const REQUEST_TIMEOUT_MESSAGE = '请求超时，请稍后重试'
export const SESSION_TIMEOUT_MESSAGE = '登录已过期，请重新登录'

/** 归一化后的响应：把后端多种历史格式统一为 Result 语义 */
export interface NormalizedResult<T> {
  code: number
  data: T | null
  message: string
}

/**
 * 原始响应通道配置：设置 rawResponse=true 时，响应拦截器跳过 data 解包，
 * 直接返回 AxiosResponse（用于需要拿原始响应头的接口，如流程导出读取 Content-Disposition 文件名）。
 * 会话过期判断与统一提示仍然生效。
 */
export interface RawRequestConfig extends AxiosRequestConfig {
  rawResponse?: boolean
}

type UnknownRecord = Record<string, unknown>
type SessionTimeoutHandler = () => void

/** 请求层识别会话过期后执行的回调（清登录态 + 跳登录），由 main.ts 注入以避免循环依赖 */
let sessionTimeoutHandler: SessionTimeoutHandler | null = null

/** 注入会话过期处理器 */
export function setSessionTimeoutHandler(handler: SessionTimeoutHandler): void {
  sessionTimeoutHandler = handler
}

/** 清除会话过期处理器（供测试隔离） */
export function clearSessionTimeoutHandler(): void {
  sessionTimeoutHandler = null
}

function handleSessionTimeout(): void {
  sessionTimeoutHandler?.()
}

/**
 * 触发统一的会话过期处理器（清登录态 + 跳登录）。
 * 除请求层拦截外，设计器 iframe 检测到 302→/login 或 logStat=timeout 时也调用此函数（T-23）。
 */
export function triggerSessionTimeout(): void {
  handleSessionTimeout()
}

/** 请求层统一错误对象：携带 code 与可直接展示的 message，供 T-10 统一提示 */
export class ApiError extends Error {
  readonly code: number

  constructor(message: string, code: number = BIZ_ERROR_CODE) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

/** 后端 state 的成功取值（小写匹配） */
const STATE_SUCCESS_VALUES = new Set(['s', 'success', 'ok', 'true', '1', 'y', 'yes'])
/** 后端 state 的失败取值（小写匹配），包含 NotifyServiceImpl 使用的 'E' */
const STATE_FAILURE_VALUES = new Set(['f', 'e', 'error', 'fail', 'false', '0', 'n', 'no'])

/**
 * 把旧接口的 state 值转换为 Result.code。
 * 兼容三种历史风格：S/F、success/error、纯中文（含"成功"/"失败"/"错误"）。
 * 未知取值保守判定为失败，避免业务失败被静默当作成功。
 */
function stateToCode(state: unknown): number {
  if (typeof state === 'boolean') {
    return state ? RESULT_SUCCESS_CODE : BIZ_ERROR_CODE
  }
  if (typeof state !== 'string') {
    return BIZ_ERROR_CODE
  }
  const normalized = state.trim().toLowerCase()
  if (STATE_SUCCESS_VALUES.has(normalized) || normalized.includes('成功')) {
    return RESULT_SUCCESS_CODE
  }
  if (
    STATE_FAILURE_VALUES.has(normalized) ||
    normalized.includes('失败') ||
    normalized.includes('错误')
  ) {
    return BIZ_ERROR_CODE
  }
  return BIZ_ERROR_CODE
}

/** 从旧接口响应体中提取提示文案，兼容 message / msg / resMsg 三种字段 */
function extractMessage(record: UnknownRecord): string {
  const message = record.message ?? record.msg ?? record.resMsg
  return typeof message === 'string' ? message : ''
}

/**
 * 统一响应归一化（纯函数，便于单测）。
 * 支持：新 Result {code,data,message} / 旧 REST {state,data,message} / 裸数据。
 */
export function normalizeResponse<T>(payload: unknown): NormalizedResult<T> {
  if (payload === null || payload === undefined) {
    return { code: RESULT_SUCCESS_CODE, data: null, message: '' }
  }
  if (typeof payload !== 'object') {
    // 纯字符串（多为旧接口的提示串）：作为裸数据透传
    return { code: RESULT_SUCCESS_CODE, data: payload as T, message: '' }
  }

  const record = payload as UnknownRecord

  if ('code' in record && typeof record.code === 'number') {
    return {
      code: record.code,
      data: (record.data ?? null) as T,
      message: typeof record.message === 'string' ? record.message : ''
    }
  }

  if ('state' in record) {
    const code = stateToCode(record.state)
    return {
      code,
      data: (record.data ?? null) as T,
      message: extractMessage(record) || (code === RESULT_SUCCESS_CODE ? '' : DEFAULT_ERROR_MESSAGE)
    }
  }

  // 无 code/state：视为裸数据对象
  return { code: RESULT_SUCCESS_CODE, data: payload as T, message: '' }
}

/**
 * 大小写不敏感地读取响应头（axios 1.x 的 headers 为 AxiosHeaders，保留 get 方法）。
 */
function getHeader(response: AxiosResponse, name: string): string | null {
  const headers = response.headers as unknown as {
    get?: (key: string) => unknown
    [key: string]: unknown
  }
  if (typeof headers.get === 'function') {
    const value = headers.get(name)
    return typeof value === 'string' ? value : null
  }
  const value = headers[name.toLowerCase()] ?? headers[name]
  return typeof value === 'string' ? value : null
}

/**
 * 判断响应是否表示会话过期：
 * 1. AJAX 请求带 X-Requested-With 时，后端写 logStat=timeout 响应头；
 * 2. 请求被 302 跟随重定向到登录页（XHR 最终 responseURL 为 /login）。
 */
export function isSessionTimeoutResponse(response: AxiosResponse): boolean {
  if (getHeader(response, SESSION_TIMEOUT_HEADER) === SESSION_TIMEOUT_VALUE) {
    return true
  }
  const request = response.request as { responseURL?: unknown } | undefined
  const responseUrl = request?.responseURL
  if (typeof responseUrl !== 'string') {
    return false
  }
  try {
    const origin = typeof window !== 'undefined' ? window.location.origin : 'http://localhost'
    const pathname = new URL(responseUrl, origin).pathname
    return pathname.split(';')[0] === LOGIN_PATH
  } catch {
    return false
  }
}

/** 把 axios 网络/HTTP 错误转换为统一的 ApiError */
function toApiError(error: AxiosError): ApiError {
  if (error.response) {
    // HTTP 401 统一视为未登录 / 会话过期（含 /api/admin/** 的 1002、/api/v1/** 的 1003）
    if (isSessionTimeoutResponse(error.response) || error.response.status === 401) {
      handleSessionTimeout()
      return new ApiError(SESSION_TIMEOUT_MESSAGE, SESSION_TIMEOUT_CODE)
    }
    const normalized = normalizeResponse<unknown>(error.response.data)
    return new ApiError(normalized.message || DEFAULT_ERROR_MESSAGE, normalized.code || BIZ_ERROR_CODE)
  }
  if (error.code === 'ECONNABORTED' || /timeout/i.test(error.message ?? '')) {
    return new ApiError(REQUEST_TIMEOUT_MESSAGE, NETWORK_ERROR_CODE)
  }
  return new ApiError(NETWORK_ERROR_MESSAGE, NETWORK_ERROR_CODE)
}

/** axios 实例：同域、携带 Session Cookie、无 token 逻辑 */
export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '',
  timeout: DEFAULT_REQUEST_TIMEOUT_MS,
  withCredentials: true
})

/** 读取浏览器 Cookie 值（供 CSRF 双提交请求头使用） */
export function readCookie(name: string): string {
  if (typeof document === 'undefined' || !document.cookie) {
    return ''
  }
  const prefix = name + '='
  for (const part of document.cookie.split(';')) {
    const item = part.trim()
    if (item.startsWith(prefix)) {
      return decodeURIComponent(item.slice(prefix.length))
    }
  }
  return ''
}

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  // 注入 AJAX 标识，确保会话过期时后端返回 logStat 头而非 302
  const headers = config.headers as unknown as {
    set?: (key: string, value: string) => void
    [key: string]: unknown
  }
  if (typeof headers.set === 'function') {
    headers.set(AJAX_HEADER, AJAX_HEADER_VALUE)
  } else {
    headers[AJAX_HEADER] = AJAX_HEADER_VALUE
  }
  // Q-12：状态变更请求附带 CSRF 双提交头（读取后端下发的 XSRF-TOKEN Cookie）
  const method = (config.method ?? 'get').toUpperCase()
  if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
    const csrfToken = readCookie('XSRF-TOKEN')
    if (csrfToken) {
      if (typeof headers.set === 'function') {
        headers.set('X-XSRF-TOKEN', csrfToken)
      } else {
        headers['X-XSRF-TOKEN'] = csrfToken
      }
    }
  }
  return config
})

http.interceptors.response.use(
  (response: AxiosResponse) => {
    if (isSessionTimeoutResponse(response)) {
      handleSessionTimeout()
      throw new ApiError(SESSION_TIMEOUT_MESSAGE, SESSION_TIMEOUT_CODE)
    }
    // 原始响应通道：跳过解包，供需要读取响应头/二进制体的接口使用
    if ((response.config as RawRequestConfig).rawResponse === true) {
      return response
    }
    const result = normalizeResponse<unknown>(response.data)
    // 部分接口以 HTTP 200 + code=1002 返回未登录，同样清理登录态并跳转登录页
    if (result.code === NOT_LOGIN_RESULT_CODE) {
      handleSessionTimeout()
      throw new ApiError(SESSION_TIMEOUT_MESSAGE, SESSION_TIMEOUT_CODE)
    }
    if (result.code !== RESULT_SUCCESS_CODE) {
      throw new ApiError(result.message || DEFAULT_ERROR_MESSAGE, result.code)
    }
    // 拦截器统一解包 data：运行时返回归一化后的 data，外层 request<T> 再断言为 T
    return result.data as AxiosResponse
  },
  (error: AxiosError) => {
    throw toApiError(error)
  }
)

/**
 * 通用请求方法：成功返回归一化后的 data，失败抛出 ApiError。
 * 会话过期时先执行注入的处理器（清登录态 + 跳登录）再抛出。
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    return (await http.request(config)) as T
  } catch (error) {
    // T-10：统一错误提示。所有 ApiError（业务失败/网络异常/超时/会话过期）在此集中分发，
    // notifyError 内部按 code 过滤（会话过期跳过，已由 handler 跳登录），组件层无需 try-catch。
    if (error instanceof ApiError) {
      notifyError(error)
    }
    throw error
  }
}

/**
 * 原始响应请求：返回完整 AxiosResponse（含 headers、request.responseURL），不做 data 解包。
 * 用于需要读取响应头/二进制体的接口（如流程导出 .bpmn20.xml、缩略图 PNG）
 * 或响应头信息的场景。错误提示与会话过期处理与普通请求一致。
 */
export async function requestRaw(config: RawRequestConfig): Promise<AxiosResponse> {
  try {
    // config 已是 RawRequestConfig（含 rawResponse 字段），强制置 true 保证拦截器走原始通道
    return await http.request({ ...config, rawResponse: true } as AxiosRequestConfig)
  } catch (error) {
    if (error instanceof ApiError) {
      notifyError(error)
    }
    throw error
  }
}

/** GET 请求，params 会被 axios 序列化为查询串 */
export function get<T>(url: string, params?: object, config?: AxiosRequestConfig): Promise<T> {
  return request<T>({ ...config, method: 'GET', url, params })
}

/** POST 请求 */
export function post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return request<T>({ ...config, method: 'POST', url, data })
}

/** PUT 请求 */
export function put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return request<T>({ ...config, method: 'PUT', url, data })
}

/** DELETE 请求（delete 为保留字，导出名用 del） */
export function del<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  return request<T>({ ...config, method: 'DELETE', url })
}
