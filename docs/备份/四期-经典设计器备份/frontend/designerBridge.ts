import {
  DESIGNER_MESSAGE_SOURCE,
  IFRAME_EVENT,
  isIframeEventName,
  type DesignerMessage
} from './compat'

/** 注入到 iframe 中的桥配置（随脚本一起序列化，函数体内不引用模块作用域变量） */
export interface DesignerBridgeConfig {
  source: string
  events: {
    MODEL_SAVED: string
    EDITOR_CLOSE: string
    EDITOR_ERROR: string
    SESSION_EXPIRED: string
  }
}

/** 供 installDesignerBridge 使用的最小窗口契约（测试可传普通对象） */
export interface DesignerBridgeWindow {
  parent?: unknown
  location?: { origin?: string; href?: string; pathname?: string }
  KISBPM?: unknown
  alert?: unknown
  XMLHttpRequest?: unknown
  [key: string]: unknown
}

/**
 * 在 iframe 窗口内安装桥接逻辑（T-22 / T-23）。
 *
 * 注意：该函数会被 `Function.prototype.toString()` 序列化后注入 iframe，
 * 函数体内只能使用参数与局部变量，不能引用模块作用域的任何标识符。
 */
export function installDesignerBridge(
  win: DesignerBridgeWindow,
  config: DesignerBridgeConfig
): void {
  if (!win || (win as Record<string, unknown>).__activitiDesignerBridgeInstalled) {
    return
  }
  const bridgeWin = win as Record<string, unknown>
  bridgeWin.__activitiDesignerBridgeInstalled = true

  const parentWin = win.parent
  const events = config.events
  const source = config.source
  let sessionExpired = false

  function post(event: string, payload: Record<string, unknown>): void {
    try {
      const target = parentWin as {
        postMessage?: (message: unknown, targetOrigin: string) => void
      }
      if (target && target !== win && typeof target.postMessage === 'function') {
        const origin =
          win.location && typeof win.location.origin === 'string' ? win.location.origin : '*'
        target.postMessage({ source: source, event: event, payload: payload || {} }, origin)
      }
    } catch {
      // 父窗口不可用/跨域等情况忽略，不影响设计器自身功能
    }
  }

  // 1) 监听 iframe 内 XHR 的 logStat=timeout（Angular $http 走 XHR）
  const XhrCtor = win.XMLHttpRequest as
    | {
        prototype?: Record<string, unknown> & {
          send?: (...args: unknown[]) => unknown
        }
      }
    | undefined
  if (
    XhrCtor &&
    XhrCtor.prototype &&
    typeof XhrCtor.prototype.send === 'function' &&
    !XhrCtor.prototype.__designerBridgeHooked
  ) {
    const xhrProto = XhrCtor.prototype
    const originalSend = xhrProto.send as (...args: unknown[]) => unknown
    xhrProto.__designerBridgeHooked = true
    xhrProto.send = function (this: unknown, ...args: unknown[]): unknown {
      const xhr = this as {
        addEventListener?: (type: string, listener: () => void) => void
        getResponseHeader?: (name: string) => string | null
      }
      try {
        if (typeof xhr.addEventListener === 'function') {
          xhr.addEventListener('loadend', function (): void {
            try {
              if (
                typeof xhr.getResponseHeader === 'function' &&
                xhr.getResponseHeader('logStat') === 'timeout'
              ) {
                sessionExpired = true
                post(events.SESSION_EXPIRED, {})
              }
            } catch {
              // 读取响应头失败忽略
            }
          })
        }
      } catch {
        // 忽略
      }
      return originalSend.apply(this, args)
    }
  }

  const K = win.KISBPM as
    | {
        eventBus?: Record<string, unknown> & {
          dispatch?: (...args: unknown[]) => unknown
          EVENT_TYPE_MODEL_SAVED?: string
        }
        TOOLBAR?: {
          ACTIONS?: Record<string, unknown> & {
            closeEditor?: (this: unknown, ...args: unknown[]) => unknown
          }
        }
      }
    | undefined

  // 2) 保存成功：拦截 eventBus.dispatch(EVENT_TYPE_MODEL_SAVED)，通知宿主后继续原分发
  if (
    K &&
    K.eventBus &&
    typeof K.eventBus.dispatch === 'function' &&
    !K.eventBus.__designerBridgeHooked
  ) {
    const eventBus = K.eventBus
    const originalDispatch = eventBus.dispatch as (...args: unknown[]) => unknown
    const savedEventName = eventBus.EVENT_TYPE_MODEL_SAVED
    eventBus.__designerBridgeHooked = true
    eventBus.dispatch = function (this: unknown, ...args: unknown[]): unknown {
      const type = args[0]
      const event = args[1]
      if (savedEventName && type === savedEventName) {
        if (sessionExpired) {
          post(events.SESSION_EXPIRED, {})
        } else {
          const evt = (event || {}) as { modelId?: unknown; model?: { name?: unknown } }
          const name = evt.model && evt.model.name != null ? String(evt.model.name) : ''
          const modelId = evt.modelId != null ? String(evt.modelId) : ''
          post(events.MODEL_SAVED, { modelId: modelId, name: name })
        }
      }
      return originalDispatch.apply(this, args)
    }
  }

  // 3) 关闭按钮：被宿主嵌入时交给宿主处理（返回列表），不再跳 ./toHome
  if (K && K.TOOLBAR && K.TOOLBAR.ACTIONS && !K.TOOLBAR.ACTIONS.__designerBridgeHooked) {
    const actions = K.TOOLBAR.ACTIONS
    const originalClose = actions.closeEditor
    actions.__designerBridgeHooked = true
    actions.closeEditor = function (this: unknown, ...args: unknown[]): unknown {
      if (parentWin && parentWin !== win) {
        post(events.EDITOR_CLOSE, {})
        return undefined
      }
      if (typeof originalClose === 'function') {
        return originalClose.apply(this, args)
      }
      return undefined
    }
  }

  // 4) 错误提示：保存/XSD 校验失败由旧页 alert(errMsg) 原样回显，同时通知宿主
  if (typeof win.alert === 'function' && !bridgeWin.__designerAlertHooked) {
    const originalAlert = win.alert as (...args: unknown[]) => unknown
    bridgeWin.__designerAlertHooked = true
    bridgeWin.alert = function (this: unknown, ...args: unknown[]): unknown {
      const message = args.length > 0 ? args[0] : ''
      const text = message === null || message === undefined ? '' : String(message)
      if (text) {
        post(events.EDITOR_ERROR, { message: text })
      }
      return originalAlert.apply(this, args)
    }
  }
}

/**
 * 生成注入 iframe 的桥接脚本。
 * 直接序列化 installDesignerBridge，确保 TypeScript 源与注入脚本永不漂移。
 */
export function buildDesignerBridgeScript(): string {
  const config: DesignerBridgeConfig = {
    source: DESIGNER_MESSAGE_SOURCE,
    events: {
      MODEL_SAVED: IFRAME_EVENT.MODEL_SAVED,
      EDITOR_CLOSE: IFRAME_EVENT.EDITOR_CLOSE,
      EDITOR_ERROR: IFRAME_EVENT.EDITOR_ERROR,
      SESSION_EXPIRED: IFRAME_EVENT.SESSION_EXPIRED
    }
  }
  return `(function(){try{(${installDesignerBridge.toString()})(window, ${JSON.stringify(config)});}catch(e){}})();`
}

/** 宿主侧消息校验上下文 */
export interface DesignerMessageContext {
  /** 浏览器给出的消息来源 origin */
  origin: string
  /** 当前宿主 origin（同域部署时等于 iframe origin） */
  expectedOrigin: string
  /** event.source 是否等于目标 iframe.contentWindow */
  isFromIframe: boolean
}

function toText(value: unknown): string {
  if (typeof value === 'string') return value
  if (value === null || value === undefined) return ''
  return String(value)
}

/**
 * 校验并归一化 postMessage 数据（T-22 协议解析）。
 * 必须同时满足：来自目标 iframe、同域 origin、source 标识正确、事件名在协议内。
 */
export function parseDesignerMessage(
  data: unknown,
  ctx: DesignerMessageContext
): DesignerMessage | null {
  if (!ctx.isFromIframe || ctx.origin !== ctx.expectedOrigin) return null
  if (typeof data !== 'object' || data === null) return null

  const record = data as Record<string, unknown>
  if (record.source !== DESIGNER_MESSAGE_SOURCE) return null

  const event = record.event
  if (!isIframeEventName(event)) return null

  const rawPayload =
    typeof record.payload === 'object' && record.payload !== null
      ? (record.payload as Record<string, unknown>)
      : {}

  if (event === IFRAME_EVENT.MODEL_SAVED) {
    return {
      source: DESIGNER_MESSAGE_SOURCE,
      event,
      payload: { modelId: toText(rawPayload.modelId), name: toText(rawPayload.name) }
    }
  }
  if (event === IFRAME_EVENT.EDITOR_ERROR) {
    return {
      source: DESIGNER_MESSAGE_SOURCE,
      event,
      payload: { message: toText(rawPayload.message) }
    }
  }
  return { source: DESIGNER_MESSAGE_SOURCE, event, payload: {} }
}

/** iframe 落点分类：用于 T-23 检测 302→/login 与旧关闭跳转兜底 */
export type DesignerLanding = 'ready' | 'session-expired' | 'close'

export function classifyDesignerLanding(pathname: string): DesignerLanding {
  const normalized = (pathname || '').split(';')[0]
  if (normalized === '/login') return 'session-expired'
  if (normalized === '/toHome') return 'close'
  return 'ready'
}

/**
 * 安全读取 iframe 当前路径（同域可读；跨域/未加载时返回空串）。
 * 去掉 `;jsessionid=...` 后再交给 classifyDesignerLanding。
 */
export function readIframePathname(
  frame: { contentWindow?: Window | null } | null | undefined
): string {
  try {
    const pathname = frame?.contentWindow?.location?.pathname
    return typeof pathname === 'string' ? pathname : ''
  } catch {
    return ''
  }
}
