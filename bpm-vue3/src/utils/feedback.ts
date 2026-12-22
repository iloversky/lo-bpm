/**
 * 统一错误提示：延长展示时长，并在鼠标悬停到提示上时暂停计时（不消失）。
 *
 * <p>naive-ui 默认 3s 自动关闭且不响应悬停，长错误信息（如后端异常）用户来不及看清。
 * 这里统一加长到 8s，并开启悬停保持与手动关闭按钮。</p>
 */

/** 错误提示展示时长（毫秒） */
export const ERROR_MESSAGE_DURATION = 8000

/** 错误提示选项：8s 展示、悬停不消失、可手动关闭 */
export const ERROR_MESSAGE_OPTIONS = {
  duration: ERROR_MESSAGE_DURATION,
  keepAliveOnHover: true,
  closable: true
}

/** 与 naive-ui useMessage().error 兼容的最小接口（便于单测使用轻量 mock） */
export interface ErrorMessageApi {
  error: (content: string, options?: typeof ERROR_MESSAGE_OPTIONS) => unknown
}

/** 弹出错误提示（统一走长时长 + 悬停保持） */
export function showError(message: ErrorMessageApi, content: string): void {
  message.error(content, ERROR_MESSAGE_OPTIONS)
}
