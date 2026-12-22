import type { ApiError } from './request'

/** 可展示错误的形状（结构化类型，避免与 request 形成运行时循环依赖） */
export interface DisplayableError {
  code: number
  message: string
}

/** 错误提示函数类型：由 NMessage 桥接组件注入 */
type ErrorNotifier = (error: DisplayableError) => void

/** 会话过期错误码：请求层与提示层共用，会话过期由请求层跳登录、不再弹提示 */
export const SESSION_TIMEOUT_ERROR_CODE = 401

/** 当前注入的提示函数，null 表示尚未注入（如单测环境） */
let notifier: ErrorNotifier | null = null

/**
 * 注入错误提示函数（由 NMessageProvider 内的桥接组件调用）。
 *
 * @param fn 提示函数
 */
export function setErrorNotifier(fn: ErrorNotifier): void {
  notifier = fn
}

/** 清除提示函数（供测试隔离） */
export function clearErrorNotifier(): void {
  notifier = null
}

/**
 * 统一分发错误提示。
 *
 * <p>会话过期（401）不弹提示——请求层已触发跳登录，避免"登录已过期"与跳转重复打扰用户；
 * 其余业务错误、网络错误、超时均通过注入的 NMessage 展示。未注入时静默（如纯逻辑单测）。</p>
 *
 * @param error 归一化后的 ApiError（或其结构化形状）
 */
export function notifyError(error: DisplayableError | ApiError): void {
  if (error.code === SESSION_TIMEOUT_ERROR_CODE) {
    return
  }
  notifier?.({ code: error.code, message: error.message })
}
