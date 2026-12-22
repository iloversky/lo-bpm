/**
 * iframe ↔ Vue 通信协议常量（契约要求集中定义，禁止散落魔法字符串）。
 * 设计器仍由后端提供，本工程仅通过 iframe 嵌入，并在 iframe 加载后注入桥接脚本
 * （见 `utils/designerBridge.ts`）把旧设计器的保存/关闭/错误/会话过期转成 postMessage。
 */
export const IFRAME_EVENT = {
  MODEL_SAVED: 'model-saved',
  EDITOR_CLOSE: 'editor-close',
  EDITOR_ERROR: 'editor-error',
  SESSION_EXPIRED: 'session-expired'
} as const

export type IframeEventName = (typeof IFRAME_EVENT)[keyof typeof IFRAME_EVENT]

/** 消息来源标识：宿主据此忽略页面内其它脚本发出的同形消息 */
export const DESIGNER_MESSAGE_SOURCE = 'activiti-designer'

/** iframe → Vue 的事件载荷类型 */
export interface ModelSavedPayload {
  modelId: string
  name: string
}

export interface EditorErrorPayload {
  message: string
}

/** 统一消息信封：{ source, event, payload } */
export type DesignerMessage =
  | {
      source: typeof DESIGNER_MESSAGE_SOURCE
      event: typeof IFRAME_EVENT.MODEL_SAVED
      payload: ModelSavedPayload
    }
  | {
      source: typeof DESIGNER_MESSAGE_SOURCE
      event: typeof IFRAME_EVENT.EDITOR_CLOSE
      payload: Record<string, never>
    }
  | {
      source: typeof DESIGNER_MESSAGE_SOURCE
      event: typeof IFRAME_EVENT.EDITOR_ERROR
      payload: EditorErrorPayload
    }
  | {
      source: typeof DESIGNER_MESSAGE_SOURCE
      event: typeof IFRAME_EVENT.SESSION_EXPIRED
      payload: Record<string, never>
    }

/** 判断任意值是否为协议内的事件名 */
export function isIframeEventName(value: unknown): value is IframeEventName {
  return (
    typeof value === 'string' &&
    (Object.values(IFRAME_EVENT) as string[]).includes(value)
  )
}
