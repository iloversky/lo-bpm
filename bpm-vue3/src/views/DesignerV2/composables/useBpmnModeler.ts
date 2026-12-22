import { ref, type Ref } from 'vue'
import BpmnModeler from 'bpmn-js/lib/Modeler'
import Viewer from 'bpmn-js/lib/Viewer'
import { moddleExtensions } from '@/utils/bpmn/moddle'
import { bpmnTranslateModule } from '@/utils/bpmn/i18n'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import type { ToolboxItem } from '../bpmn/toolbox'

/** 当前选中节点信息（供属性面板展示） */
export interface BpmnElementInfo {
  id: string
  type: string
  name: string
  businessObject: ModdleElement
  /** diagram-js 画布元素（属性修改后触发重绘用） */
  element?: unknown
}

/** 追踪态评论（气泡展示最小字段） */
export interface TraceComment {
  id?: string
  taskId?: string | null
  nodeId?: string | null
  userId?: string | null
  time?: string | null
  message?: string | null
  fullMessage?: string | null
}

/** useBpmnModeler 运行选项 */
export interface UseBpmnModelerOptions {
  /** 只读态：使用 bpmn-js Viewer（无建模命令），仅支持查看/缩放/选中 */
  readOnly?: boolean
  /** 节点点击回调（追踪态意见气泡用） */
  onElementClick?: (info: BpmnElementInfo) => void
}

/** selection.changed 事件参数（只取本模块用到的字段） */
interface SelectionChangedEvent {
  newSelection?: Array<{ businessObject?: ModdleElement }>
}

interface ElementClickEvent {
  element?: BpmnElementInfo['element'] & { businessObject?: ModdleElement }
}

/** bpmn-js 模块声明（didi 模块对象，字段值形态多样） */
type BpmnAdditionalModule = {
  __init__?: string[]
  [key: string]: unknown
}

type CanvasLike = BpmnModeler | Viewer

/** 逃逸 HTML，供审批意见气泡安全渲染 */
function escapeHtml(value: unknown): string {
  const text = value === null || value === undefined ? '' : String(value)
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

/** 构造审批意见气泡 DOM（overlays 支持 HTMLElement） */
function buildCommentBubble(comments: TraceComment[]): HTMLElement {
  const root = document.createElement('div')
  root.className = 'trace-comment-bubble'
  root.setAttribute('data-trace-bubble', '1')
  if (!comments.length) {
    const empty = document.createElement('div')
    empty.className = 'trace-comment-bubble__empty'
    empty.textContent = '该节点暂无审批意见'
    root.appendChild(empty)
    return root
  }
  const title = document.createElement('div')
  title.className = 'trace-comment-bubble__title'
  title.textContent = `审批意见（${comments.length}）`
  root.appendChild(title)
  const list = document.createElement('div')
  list.className = 'trace-comment-bubble__list'
  for (const comment of comments) {
    const item = document.createElement('div')
    item.className = 'trace-comment-bubble__item'
    const meta = document.createElement('div')
    meta.className = 'trace-comment-bubble__meta'
    const user = comment.userId || '系统'
    const time = comment.time ? ` · ${comment.time}` : ''
    meta.textContent = `${user}${time}`
    const body = document.createElement('div')
    body.className = 'trace-comment-bubble__message'
    body.textContent = comment.message || comment.fullMessage || ''
    item.appendChild(meta)
    item.appendChild(body)
    list.appendChild(item)
  }
  root.appendChild(list)
  return root
}

/** 供外部兼容的 HTML 渲染（保留工具函数，避免直接拼接未转义文本） */
export function renderCommentBubbleHtml(comments: TraceComment[]): string {
  if (!comments.length) return '<div class="trace-comment-bubble__empty">该节点暂无审批意见</div>'
  const rows = comments
    .map((c) => {
      const meta = `${escapeHtml(c.userId || '系统')}${c.time ? ' · ' + escapeHtml(c.time) : ''}`
      return `<div class="trace-comment-bubble__item"><div class="trace-comment-bubble__meta">${meta}</div><div class="trace-comment-bubble__message">${escapeHtml(
        c.message || c.fullMessage || ''
      )}</div></div>`
    })
    .join('')
  return `<div class="trace-comment-bubble__title">审批意见（${comments.length}）</div><div class="trace-comment-bubble__list">${rows}</div>`
}

/**
 * bpmn-js 画布生命周期封装（三期 D-02，P3 增强只读/追踪态）。
 *
 * <p>编辑态使用 Modeler；只读查看/追踪态使用 Viewer，彻底禁用拖拽、连线、删除等建模行为。
 * 只负责创建/销毁实例、导入导出 XML、选中/点击事件转发、追踪高亮与意见气泡 overlay。</p>
 */
export function useBpmnModeler(containerRef: Ref<HTMLElement | null>, options: UseBpmnModelerOptions = {}) {
  let modeler: CanvasLike | null = null
  const readOnly = options.readOnly === true
  const mounted = ref(false)
  const ready = ref(false)
  const errorMessage = ref('')
  const selected = ref<BpmnElementInfo | null>(null)
  const dirty = ref(false)
  /** 当前选中元素数量（工具栏剪切/复制/对齐/删除启用判断） */
  const selectionCount = ref(0)
  /** 当前缩放百分比 */
  const zoomPercent = ref(100)
  const highlightedIds = new Set<string>()
  let commentOverlayId: string | null = null
  let commentOverlayNodeId = ''

  /** 创建 bpmn-js 实例（仅执行一次） */
  function mount(): void {
    if (modeler || !containerRef.value) {
      return
    }
    const Ctor = (readOnly ? Viewer : BpmnModeler) as unknown as typeof BpmnModeler
    modeler = new Ctor({
      container: containerRef.value,
      moddleExtensions,
      additionalModules: [bpmnTranslateModule as unknown as BpmnAdditionalModule]
    })
    modeler.on('selection.changed', (event: unknown) => {
      const changed = event as SelectionChangedEvent
      const selection = changed.newSelection ?? []
      selectionCount.value = selection.length
      if (selection.length === 1 && selection[0] && selection[0].businessObject) {
        selected.value = toElementInfo(selection[0].businessObject, selection[0])
      } else {
        selected.value = null
      }
    })
    modeler.on('element.click', (event: unknown) => {
      const clicked = event as ElementClickEvent
      const element = clicked.element
      if (element && element.businessObject && options.onElementClick) {
        options.onElementClick(toElementInfo(element.businessObject, element))
      }
    })
    modeler.on('commandStack.changed', () => {
      if (!readOnly) {
        dirty.value = true
      }
    })
    modeler.on('canvas.viewbox.changed', (event: unknown) => {
      const viewbox = (event as { viewbox?: { scale?: number } })?.viewbox
      const scale = Number(viewbox?.scale)
      if (Number.isFinite(scale) && scale > 0) {
        zoomPercent.value = Math.round(scale * 100)
      }
    })
    mounted.value = true
  }

  /** 重置脏标记（加载完成/保存成功后调用） */
  function resetDirty(): void {
    dirty.value = false
  }

  /** 从工具箱启动创建图元流程（点击画布落点；只读态直接忽略） */
  function startCreate(item: ToolboxItem, event: Event): void {
    if (!modeler || readOnly) {
      return
    }
    const create = modeler.get('create') as unknown as {
      start(event: Event, shape: unknown | unknown[], context?: { hints?: { autoSelect?: unknown[] } }): void
    }
    const elementFactory = modeler.get('elementFactory') as unknown as {
      createShape(attrs: Record<string, unknown>): unknown
      createParticipantShape(): unknown
    }
    if (item.action === 'subprocess') {
      const subProcess = elementFactory.createShape({
        type: 'bpmn:SubProcess',
        x: 0,
        y: 0,
        isExpanded: true
      })
      const startEvent = elementFactory.createShape({
        type: 'bpmn:StartEvent',
        x: 40,
        y: 82,
        parent: subProcess
      })
      create.start(event, [subProcess, startEvent], { hints: { autoSelect: [subProcess] } })
      return
    }
    if (item.action === 'eventSubprocess') {
      // 事件子流程（D-27）：triggeredByEvent=true，内嵌信号开始事件作为默认触发入口
      const subProcess = elementFactory.createShape({
        type: 'bpmn:SubProcess',
        x: 0,
        y: 0,
        isExpanded: true,
        triggeredByEvent: true
      })
      const startEvent = elementFactory.createShape({
        type: 'bpmn:StartEvent',
        x: 40,
        y: 82,
        parent: subProcess,
        eventDefinitionType: 'bpmn:SignalEventDefinition'
      })
      create.start(event, [subProcess, startEvent], { hints: { autoSelect: [subProcess] } })
      return
    }
    if (item.action === 'participant') {
      create.start(event, elementFactory.createParticipantShape())
      return
    }
    if (!item.bpmnType) {
      return
    }
    const shape = elementFactory.createShape({
      type: item.bpmnType,
      ...(item.eventDefinitionType ? { eventDefinitionType: item.eventDefinitionType } : {})
    })
    create.start(event, shape)
  }

  /** 业务对象转属性面板展示信息 */
  function toElementInfo(bo: ModdleElement, element?: unknown): BpmnElementInfo {
    const id = typeof bo.id === 'string' ? bo.id : ''
    const type = typeof bo.$type === 'string' ? bo.$type : ''
    const name = typeof bo.name === 'string' ? bo.name : ''
    return { id, type, name, businessObject: bo, element }
  }

  /** 通知 bpmn-js 元素属性已变化（刷新标签/样式） */
  function notifyElementChanged(element?: unknown): void {
    if (!modeler || !element || readOnly) return
    try {
      const eventBus = modeler.get('eventBus') as unknown as {
        fire(name: string, payload: unknown): void
      }
      eventBus.fire('element.changed', { element })
    } catch {
      // ignore
    }
  }

  /** 手动标记为有未保存修改（属性面板直接改业务对象时调用） */
  function markDirty(): void {
    if (readOnly) return
    dirty.value = true
  }

  /** 应用追踪态高亮：当前活动节点 active；已流转历史节点 history */
  function applyTraceHighlight(activeIds: string[] = [], historyIds: string[] = []): void {
    clearTraceHighlight()
    if (!modeler) return
    try {
      const canvas = modeler.get('canvas') as unknown as {
        addMarker(element: unknown, marker: string): void
      }
      const registry = modeler.get('elementRegistry') as unknown as {
        get(id: string): unknown
      }
      for (const id of historyIds) {
        const element = registry.get(id)
        if (!element) continue
        try {
          canvas.addMarker(element, 'trace-history')
          highlightedIds.add(id)
        } catch {
          // ignore
        }
      }
      for (const id of activeIds) {
        const element = registry.get(id)
        if (!element) continue
        try {
          canvas.addMarker(element, 'trace-active')
          highlightedIds.add(id)
        } catch {
          // ignore
        }
      }
    } catch {
      // ignore
    }
  }

  /** 清空追踪态高亮 */
  function clearTraceHighlight(): void {
    if (!modeler || highlightedIds.size === 0) {
      highlightedIds.clear()
      return
    }
    try {
      const canvas = modeler.get('canvas') as unknown as {
        removeMarker(element: unknown, marker: string): void
      }
      const registry = modeler.get('elementRegistry') as unknown as {
        get(id: string): unknown
      }
      for (const id of highlightedIds) {
        const element = registry.get(id)
        if (!element) continue
        try {
          canvas.removeMarker(element, 'trace-history')
          canvas.removeMarker(element, 'trace-active')
        } catch {
          // ignore
        }
      }
    } catch {
      // ignore
    }
    highlightedIds.clear()
  }

  /** 移除当前审批意见气泡 */
  function clearCommentBubble(): void {
    if (!modeler) {
      commentOverlayId = null
      commentOverlayNodeId = ''
      return
    }
    try {
      const overlays = modeler.get('overlays') as unknown as {
        remove(filter: { id: string }): void
      }
      if (commentOverlayId) {
        overlays.remove({ id: commentOverlayId })
      }
    } catch {
      // ignore
    }
    commentOverlayId = null
    commentOverlayNodeId = ''
  }

  /**
   * 切换节点审批意见气泡：同一节点再次点击关闭，否则定位到该节点并展示意见。
   *
   * @returns 当前是否处于打开状态
   */
  function toggleCommentBubble(nodeId: string, comments: TraceComment[]): boolean {
    if (!modeler || !nodeId) return false
    const same = commentOverlayNodeId === nodeId && commentOverlayId !== null
    clearCommentBubble()
    if (same) return false
    try {
      const overlays = modeler.get('overlays') as unknown as {
        add(element: unknown, overlay: Record<string, unknown>): string
      }
      const registry = modeler.get('elementRegistry') as unknown as {
        get(id: string): unknown
      }
      const element = registry.get(nodeId)
      if (!element) return false
      // diagram-js overlay 以元素左上角为原点；气泡 CSS 再 translate(-50%,-100%) 居中到节点正上方
      const elementWidth = Number((element as { width?: number }).width || 0)
      commentOverlayId = overlays.add(element, {
        position: { top: -8, left: elementWidth / 2 },
        html: buildCommentBubble(comments)
      })
      commentOverlayNodeId = nodeId
      return true
    } catch {
      return false
    }
  }

  /** 当前是否有打开的意见气泡 */
  function hasCommentBubble(): boolean {
    return commentOverlayId !== null
  }

  /**
   * 清理业务对象 `$attrs` 中的非法内部键（如 `$type`）。
   *
   * <p>属性面板通过 Vue 响应式代理改写扩展元素时，个别扩展元素（如 ServiceProps 的 Field）
   * 的 `$attrs` 可能被写入 `$type`；一旦导出为 `<flowable:field ... $type="flowable:Field"/>`，
   * 该属性名在 XML 中非法，Activiti 解析器会直接拒绝保存/部署。此处导出前统一剔除。</p>
   */
  function sanitizeDefinitionAttrs(root: unknown): void {
    const seen = new Set<unknown>()
    const visit = (node: unknown): void => {
      if (!node || typeof node !== 'object' || seen.has(node)) return
      seen.add(node)
      const record = node as Record<string, unknown>
      const attrs = record.$attrs
      if (attrs && typeof attrs === 'object') {
        for (const key of Object.keys(attrs as Record<string, unknown>)) {
          if (key.startsWith('$')) {
            delete (attrs as Record<string, unknown>)[key]
          }
        }
      }
      for (const key of Object.keys(record)) {
        if (key === '$parent' || key === '$model' || key === '$descriptor' || key === '$attrs') continue
        const value = record[key]
        if (Array.isArray(value)) {
          value.forEach(visit)
        } else if (value && typeof value === 'object') {
          visit(value)
        }
      }
    }
    visit(root)
  }

  /** 导出当前 BPMN XML（格式化输出，导出前清理非法扩展属性） */
  async function saveXml(): Promise<string> {
    if (!modeler) {
      throw new Error('画布尚未初始化')
    }
    try {
      const defsProvider = modeler as unknown as { getDefinitions?: () => unknown }
      if (typeof defsProvider.getDefinitions === 'function') {
        sanitizeDefinitionAttrs(defsProvider.getDefinitions())
      }
    } catch {
      // 忽略清理异常，不阻断导出
    }
    const result = (await modeler.saveXML({ format: true })) as unknown as { xml?: string }
    return result.xml ?? ''
  }

  /** 导出当前 SVG（供后端 Batik 生成缩略图） */
  async function saveSvg(): Promise<string> {
    if (!modeler) {
      throw new Error('画布尚未初始化')
    }
    const result = (await modeler.saveSVG()) as unknown as { svg?: string }
    return result.svg ?? ''
  }

  /** 取 bpmn-js 注入的 moddle（创建扩展元素用） */
  function getModdle(): ModdleLike {
    if (!modeler) {
      throw new Error('画布尚未初始化')
    }
    return modeler.get('moddle') as unknown as ModdleLike
  }

  /** 取流程根元素（画布空白处选中时展示流程属性） */
  function getProcessElement(): unknown {
    if (!modeler) return null
    try {
      const canvas = modeler.get('canvas') as unknown as { getRootElement(): unknown }
      return canvas.getRootElement()
    } catch {
      return null
    }
  }

  /** 取底层 Modeler/Viewer 实例（谨慎使用，供事件绑定/命令栈操作） */
  function getModeler(): CanvasLike | null {
    return modeler
  }


  /** 撤销/重做 */
  function canUndo(): boolean {
    if (!modeler || readOnly) return false
    try {
      const stack = modeler.get('commandStack') as unknown as { canUndo?: () => boolean }
      return typeof stack?.canUndo === 'function' ? stack.canUndo() === true : false
    } catch { return false }
  }
  function canRedo(): boolean {
    if (!modeler || readOnly) return false
    try {
      const stack = modeler.get('commandStack') as unknown as { canRedo?: () => boolean }
      return typeof stack?.canRedo === 'function' ? stack.canRedo() === true : false
    } catch { return false }
  }
  function undo(): void {
    if (!modeler || readOnly) return
    try { (modeler.get('commandStack') as unknown as { undo(): void }).undo() } catch { /* ignore */ }
  }
  function redo(): void {
    if (!modeler || readOnly) return
    try { (modeler.get('commandStack') as unknown as { redo(): void }).redo() } catch { /* ignore */ }
  }

  /** 当前选中元素（diagram-js 元素对象） */
  function getSelectedElements(): unknown[] {
    if (!modeler || readOnly) return []
    try {
      const selection = modeler.get('selection') as unknown as { get(): unknown[] }
      return Array.isArray(selection.get()) ? selection.get() : []
    } catch { return [] }
  }

  /** 复制选中元素 */
  function copySelected(): boolean {
    const elements = getSelectedElements()
    if (!elements.length) return false
    try {
      const copyPaste = modeler!.get('copyPaste') as unknown as { copy(elements: unknown[]): void }
      copyPaste.copy(elements)
      return true
    } catch { return false }
  }

  /** 剪切选中元素（复制后删除） */
  function cutSelected(): boolean {
    const elements = getSelectedElements()
    if (!elements.length || !copySelected()) return false
    try {
      const modeling = modeler!.get('modeling') as unknown as { removeElements(elements: unknown[]): void }
      modeling.removeElements(elements)
      return true
    } catch { return false }
  }

  /** 粘贴剪贴板内容 */
  function pasteClipboard(): boolean {
    if (!modeler || readOnly) return false
    try {
      const copyPaste = modeler.get('copyPaste') as unknown as { paste(): void }
      copyPaste.paste()
      return true
    } catch { return false }
  }

  /** 删除选中元素 */
  function deleteSelected(): boolean {
    const elements = getSelectedElements()
    if (!elements.length || !modeler || readOnly) return false
    try {
      const modeling = modeler.get('modeling') as unknown as { removeElements(elements: unknown[]): void }
      modeling.removeElements(elements)
      return true
    } catch { return false }
  }

  /** 对齐选中元素（left/right/center/top/bottom/middle），至少 2 个 */
  function alignSelected(type: 'left' | 'right' | 'center' | 'top' | 'bottom' | 'middle'): boolean {
    const elements = getSelectedElements()
    if (elements.length < 2 || !modeler || readOnly) return false
    try {
      const alignElements = modeler.get('alignElements') as unknown as {
        trigger(elements: unknown[], type: string): void
      }
      alignElements.trigger(elements, type)
      return true
    } catch { return false }
  }

  /** 设置缩放百分比（25~300） */
  function setZoomPercent(percent: number): number {
    if (!modeler) return zoomPercent.value
    const clamped = Math.max(25, Math.min(300, Math.round(percent)))
    try {
      const canvas = modeler.get('canvas') as unknown as { zoom(value: number): number }
      canvas.zoom(clamped / 100)
      zoomPercent.value = clamped
    } catch { /* ignore */ }
    return zoomPercent.value
  }
  function zoomIn(): number { return setZoomPercent(zoomPercent.value + 10) }
  function zoomOut(): number { return setZoomPercent(zoomPercent.value - 10) }
  function resetZoom(): number { return setZoomPercent(100) }
  /** 自适应视口 */
  function fitViewport(): void {
    if (!modeler) {
      return
    }
    try {
      const canvas = modeler.get('canvas') as unknown as { zoom?: (fit: string, center: string) => void }
      if (canvas && typeof canvas.zoom === 'function') {
        canvas.zoom('fit-viewport', 'auto')
        const zoomed = (modeler.get('canvas') as unknown as { zoomed?: () => number }).zoomed
        if (typeof zoomed === 'function') {
          const z = Number(zoomed.call(modeler.get('canvas')))
          if (Number.isFinite(z) && z > 0) zoomPercent.value = Math.round(z * 100)
        }
      }
    } catch (error) {
      // 视口适配失败不影响画布使用
      console.warn('[DesignerV2] 视口适配失败', error)
    }
  }

  /** 导入 BPMN XML 并适配视口 */
  async function importXml(xml: string): Promise<void> {
    mount()
    if (!modeler) {
      throw new Error('画布尚未初始化')
    }
    errorMessage.value = ''
    try {
      await modeler.importXML(xml)
      clearTraceHighlight()
      clearCommentBubble()
      fitViewport()
      ready.value = true
      dirty.value = false
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : '流程图加载失败'
      throw error
    }
  }

  /** 创建空白图（新建未保存场景）并适配视口（仅编辑态 Modeler） */
  async function createBlankDiagram(): Promise<void> {
    if (readOnly) {
      throw new Error('只读画布不支持创建空白图')
    }
    mount()
    if (!modeler) {
      throw new Error('画布尚未初始化')
    }
    errorMessage.value = ''
    try {
      await (modeler as BpmnModeler).createDiagram()
      fitViewport()
      ready.value = true
      dirty.value = false
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : '空白画布创建失败'
      throw error
    }
  }

  /** 销毁实例并清理状态 */
  function destroy(): void {
    highlightedIds.clear()
    commentOverlayId = null
    commentOverlayNodeId = ''
    if (modeler) {
      modeler.destroy()
      modeler = null
    }
    mounted.value = false
    ready.value = false
    selected.value = null
    dirty.value = false
  }

  return {
    mounted,
    ready,
    dirty,
    selectionCount,
    zoomPercent,
    errorMessage,
    selected,
    mount,
    importXml,
    createBlankDiagram,
    saveXml,
    saveSvg,
    getModdle,
    getProcessElement,
    getModeler,
    fitViewport,
    canUndo,
    canRedo,
    undo,
    redo,
    copySelected,
    cutSelected,
    pasteClipboard,
    deleteSelected,
    alignSelected,
    setZoomPercent,
    zoomIn,
    zoomOut,
    resetZoom,
    getSelectedElements,
    startCreate,
    resetDirty,
    notifyElementChanged,
    markDirty,
    applyTraceHighlight,
    clearTraceHighlight,
    toggleCommentBubble,
    clearCommentBubble,
    hasCommentBubble,
    destroy
  }
}
