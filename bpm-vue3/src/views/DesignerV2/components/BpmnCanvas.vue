<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import 'bpmn-js/dist/assets/diagram-js.css'
import 'bpmn-js/dist/assets/bpmn-js.css'
import 'bpmn-js/dist/assets/bpmn-font/css/bpmn.css'
import '../styles/bpmn-dark-theme.css'
import '../styles/bpmn-light-theme.css'
import { useBpmnModeler, type BpmnElementInfo } from '../composables/useBpmnModeler'

/**
 * bpmn-js 画布组件（三期 D-02）。
 *
 * <p>只承载画布实例与 XML 导入导出；宿主通过 ref 调用 importXml/createBlankDiagram/saveXml。
 * 只读态在 P3 D-18 做完整交互禁用，这里先隐藏工具箱与上下文菜单。</p>
 */
const props = defineProps<{
  readOnly?: boolean
  /** 设计器主题：dark = 主题 1（深色玻璃，默认），light = 主题 2（亮色工作区） */
  theme?: 'dark' | 'light'
}>()

const emit = defineEmits<{
  (e: 'ready'): void
  (e: 'element-selected', payload: BpmnElementInfo | null): void
  (e: 'element-click', payload: BpmnElementInfo | null): void
  (e: 'dirty-change', dirty: boolean): void
  (e: 'selection-change', count: number): void
  (e: 'zoom-change', percent: number): void
}>()

const containerRef = ref<HTMLDivElement | null>(null)
const {
  ready,
  dirty,
  errorMessage,
  selected,
  selectionCount,
  zoomPercent,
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
  startCreate,
  resetDirty,
  notifyElementChanged,
  markDirty,
  applyTraceHighlight,
  clearTraceHighlight,
  toggleCommentBubble,
  clearCommentBubble,
  destroy
} = useBpmnModeler(containerRef, {
  readOnly: props.readOnly === true,
  onElementClick: (info) => emit('element-click', info)
})

watch(selected, (value) => {
  emit('element-selected', value)
})

watch(dirty, (value) => {
  emit('dirty-change', value)
})

watch(selectionCount, (value) => {
  emit('selection-change', value)
})

watch(zoomPercent, (value) => {
  emit('zoom-change', value)
})

onMounted(() => {
  mount()
  emit('ready')
})

onBeforeUnmount(() => {
  destroy()
})

defineExpose({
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
  startCreate,
  resetDirty,
  notifyElementChanged,
  markDirty,
  applyTraceHighlight,
  clearTraceHighlight,
  toggleCommentBubble,
  clearCommentBubble,
  isDirty: dirty,
  isReady: ready
})
</script>

<template>
  <div class="bpmn-canvas-wrap">
    <div
      ref="containerRef"
      class="bpmn-canvas"
      :class="{
        'bpmn-canvas--readonly': props.readOnly,
        'bpmn-canvas--light': props.theme === 'light'
      }"
    />
    <div v-if="errorMessage" class="bpmn-canvas__error">{{ errorMessage }}</div>
  </div>
</template>

<style scoped>
.bpmn-canvas-wrap {
  position: relative;
  width: 100%;
  height: 100%;
}

.bpmn-canvas {
  width: 100%;
  height: 100%;
  background-color: #080d1b;
  border-radius: 14px;
  overflow: hidden;
}

/* 使用 Vue 侧分组工具箱（DesignerToolbox）替代 bpmn-js 默认竖排调色板 */
.bpmn-canvas :deep(.djs-palette) {
  display: none !important;
}

.bpmn-canvas--readonly :deep(.djs-palette),
.bpmn-canvas--readonly :deep(.djs-context-pad),
.bpmn-canvas--readonly :deep(.djs-popup) {
  display: none;
}

.bpmn-canvas__error {
  position: absolute;
  left: 16px;
  bottom: 16px;
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(220, 38, 38, 0.92);
  color: #fff;
  font-size: 13px;
}
</style>

<style>
/* 追踪态节点高亮（D-19）：深色主题下的历史节点翡翠绿、当前节点琥珀橙 */
.bpmn-canvas .djs-element.trace-history.trace-history .djs-visual > :first-child {
  stroke: #34d399 !important;
  stroke-width: 3px !important;
  fill: rgba(16, 185, 129, 0.18) !important;
}
.bpmn-canvas .djs-element.trace-active.trace-active .djs-visual > :first-child {
  stroke: #fb923c !important;
  stroke-width: 4px !important;
  fill: rgba(251, 146, 60, 0.2) !important;
}
.bpmn-canvas .djs-element.trace-active.trace-active .djs-visual {
  filter: drop-shadow(0 0 10px rgba(251, 146, 60, 0.5));
}
.bpmn-canvas .djs-element.trace-history.trace-history.djs-connection .djs-visual > path:not(.djs-label) {
  stroke: #34d399 !important;
  stroke-width: 3px !important;
}
.bpmn-canvas .djs-element.trace-history.trace-history.djs-connection .djs-visual marker path {
  fill: #34d399 !important;
  stroke: #34d399 !important;
}
.bpmn-canvas .djs-element.trace-active.trace-active.djs-connection .djs-visual > path:not(.djs-label) {
  stroke: #fb923c !important;
  stroke-width: 4px !important;
}
.bpmn-canvas .djs-element.trace-active.trace-active.djs-connection .djs-visual marker path {
  fill: #fb923c !important;
  stroke: #fb923c !important;
}

/* 审批意见气泡 overlay（D-20）：深黑玻璃 + 靛蓝描边 */
.trace-comment-bubble {
  min-width: 180px;
  max-width: 300px;
  max-height: 260px;
  overflow-y: auto;
  padding: 10px 12px;
  border-radius: 12px;
  border: 1px solid rgba(99, 102, 241, 0.42);
  background: rgba(13, 19, 38, 0.97);
  color: #e8ecf7;
  box-shadow: 0 16px 40px rgba(2, 6, 23, 0.6);
  font-size: 12px;
  line-height: 1.5;
  transform: translate(-50%, -100%);
  pointer-events: auto;
  backdrop-filter: blur(12px);
}
.trace-comment-bubble::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: -6px;
  margin-left: -6px;
  border-left: 6px solid transparent;
  border-right: 6px solid transparent;
  border-top: 6px solid rgba(13, 19, 38, 0.97);
}
.trace-comment-bubble__title {
  font-weight: 600;
  color: #f8fafc;
  margin-bottom: 6px;
}
.trace-comment-bubble__item + .trace-comment-bubble__item {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed rgba(148, 163, 184, 0.22);
}
.trace-comment-bubble__meta {
  font-size: 11px;
  color: #93a0bd;
}
.trace-comment-bubble__message {
  color: #e8ecf7;
  word-break: break-word;
}
.trace-comment-bubble__empty {
  color: #93a0bd;
}
</style>
