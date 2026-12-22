import type { LoginResult } from './types'

/** 后端现有登录/登出端点（零改动复用，禁止新增鉴权接口） */
export const LOGIN_ENDPOINT = '/login'
export const LOGOUT_ENDPOINT = '/logOut'

/** 登录成功后后端重定向的目标路径 */
export const HOME_PATH = '/home'

/** 登录页路径（失败时后端渲染 login 视图，URL 停留在此） */
export const LOGIN_PATH = '/login'

/** 后端登录失败时展示的文案（与 login.html 中 loginError 一致） */
export const LOGIN_FAILURE_MESSAGE = '用户名或密码错误!'

/** 登录接口返回 5xx（后端未启动、网关/代理异常等）时的提示 */
export const LOGIN_SERVICE_ERROR_MESSAGE = '登录服务连接失败，请稍后重试'

/** 浏览器网络不可达时的提示 */
export const LOGIN_NETWORK_ERROR_MESSAGE = '网络异常，请检查网络连接后重试'

/** 会话探测端点：复用 T-06 新增的受保护列表接口，仅取 1 条降低开销 */
export const SESSION_PROBE_ENDPOINT = '/api/models'
export const SESSION_PROBE_QUERY = 'pageNum=1&pageSize=1'

/**
 * 判断 fetch 跟随重定向后的最终 URL 是否表示登录成功。
 * 成功：后端写 session 后 redirect:/home；失败：后端渲染 login 视图，URL 仍为 /login。
 */
export function isLoginSuccessUrl(finalUrl: string): boolean {
  try {
    // Spring 在代理场景可能把 302 写成绝对 URL，并附加 URL 重写参数：
    //   http://127.0.0.1:8889/home;jsessionid=XXXX
    // 需去掉 ;jsessionid=... 后缀后，再按 pathname 判断，否则会误判登录失败。
    const pathname = new URL(finalUrl, window.location.origin).pathname
    return pathname.split(';')[0] === HOME_PATH
  } catch {
    return false
  }
}

/**
 * 复用后端现有 POST /login。
 * 不解析 HTML 响应体，仅依据最终 URL 判定结果；JSESSIONID 由浏览器同域自动携带。
 *
 * @param username 用户名
 * @param password 密码
 * @returns 登录结果（成功/失败 + 可展示提示）
 */
export async function login(username: string, password: string): Promise<LoginResult> {
  try {
    const response = await fetch(LOGIN_ENDPOINT, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
      body: new URLSearchParams({ username, password })
    })
    // 后端未启动/代理 500/网关超时等先按服务异常提示，避免误报账号密码错误
    if (!response.ok) {
      return { success: false, message: LOGIN_SERVICE_ERROR_MESSAGE }
    }
    return isLoginSuccessUrl(response.url)
      ? { success: true, message: '' }
      : { success: false, message: LOGIN_FAILURE_MESSAGE }
  } catch {
    return { success: false, message: LOGIN_NETWORK_ERROR_MESSAGE }
  }
}

/**
 * 复用后端现有 GET /logOut（清除 session.loginUser 并重定向 /login）。
 * 网络异常时抛出异常，由调用方决定提示方式；本地登录态清理在 store 中始终执行。
 */
export async function logout(): Promise<void> {
  await fetch(LOGOUT_ENDPOINT, {
    method: 'GET',
    credentials: 'same-origin'
  })
}

/**
 * 探测后端 Session 是否仍然有效（供 T-08 路由守卫刷新后恢复登录态）。
 *
 * 复用 fetch 而非请求层 axios，原因：会话过期时请求层的全局处理器会清理登录态并跳登录，
 * 而探测应当「只判断、不产生副作用」，跳转决策交给路由守卫统一处理，避免双重跳转。
 * 带 X-Requested-With 头使后端返回 logStat=timeout（而非 302），双路径均作失效判定。
 *
 * @returns Session 有效返回 true，过期/网络异常返回 false
 */
export async function probeSession(): Promise<boolean> {
  try {
    const response = await fetch(`${SESSION_PROBE_ENDPOINT}?${SESSION_PROBE_QUERY}`, {
      method: 'GET',
      credentials: 'same-origin',
      headers: { 'X-Requested-With': 'XMLHttpRequest' }
    })
    if (response.headers?.get?.('logStat') === 'timeout') {
      return false
    }
    // 未带 AJAX 头的后端分支会 302 到 /login，fetch 跟随最终路径落在 /login 即失效
    const pathname = new URL(response.url, window.location.origin).pathname
    if (pathname.split(';')[0] === LOGIN_PATH) {
      return false
    }
    return response.ok
  } catch {
    return false
  }
}
