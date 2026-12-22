<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import {
  NButton,
  NDropdown,
  NInput,
  NModal,
  NSelect,
  NSpace,
  NTag,
  useMessage
} from 'naive-ui'
import { useTheme } from '@/theme/useTheme'
import { useElementFullscreen } from '@/composables/useElementFullscreen'
import BpmnCanvas from './components/BpmnCanvas.vue'
import DesignerToolbox from './components/DesignerToolbox.vue'
import PropertyPanel from './components/properties/PropertyPanel.vue'
import type { BpmnElementInfo, TraceComment } from './composables/useBpmnModeler'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { writeDocumentation } from './components/properties/propertyUtils'
import type { ToolboxItem } from './bpmn/toolbox'
import { DESIGNER_MODE, DESIGNER_MODE_LABEL, type DesignerMode } from '@/utils/designerUrl'
import { parseDesignerQuery } from '@/utils/designerRoute'
import { NAV_PATH } from '@/router/navigation'
import { listSystems } from '@/api/system'
import { triggerBlobDownload } from '@/utils/download'
import {
  createDesignerModel,
  deployDesignerModel,
  getDesignerModelXml,
  getDesignerTrace,
  saveDesignerModelXml,
  type DesignerModelDetail,
  type DesignerTraceResult
} from '@/api/designer'

/**
 * 流程设计器宿主页（新建/打开/保存、未保存离开拦截、查看/追踪态）。
 *
 * <p>路由：`/designer?mode=edit|view|trace&modelId=&procInstId=`。
 * 布局：工具栏 + 分组工具箱（W50）+ 画布 + 属性面板（P2 接入具体分组）。</p>
 */

interface CanvasExpose {
  importXml?: (xml: string) => Promise<void>
  createBlankDiagram?: () => Promise<void>
  saveXml?: () => Promise<string>
  saveSvg?: () => Promise<string>
  fitViewport?: () => void
  canUndo?: () => boolean
  canRedo?: () => boolean
  undo?: () => void
  redo?: () => void
  copySelected?: () => boolean
  cutSelected?: () => boolean
  pasteClipboard?: () => boolean
  deleteSelected?: () => boolean
  alignSelected?: (type: 'left' | 'right' | 'center' | 'top' | 'bottom' | 'middle') => boolean
  zoomIn?: () => number
  zoomOut?: () => number
  resetZoom?: () => number
  startCreate?: (item: ToolboxItem, event: Event) => void
  resetDirty?: () => void
  getModdle?: () => ModdleLike
  getProcessElement?: () => unknown
  notifyElementChanged?: (element?: unknown) => void
  markDirty?: () => void
  applyTraceHighlight?: (activeIds: string[], historyIds: string[]) => void
  clearTraceHighlight?: () => void
  toggleCommentBubble?: (nodeId: string, comments: TraceComment[]) => boolean
  clearCommentBubble?: () => void
}

const route = useRoute()
const router = useRouter()
const message = useMessage()

type DesignerTheme = 'dark' | 'light'

/** 设计器跟随全站主题（顶栏统一切换，不再维护独立主题状态） */
const theme = useTheme()
const designerTheme = computed<DesignerTheme>(() => (theme.isLight.value ? 'light' : 'dark'))
const isLightTheme = computed(() => theme.isLight.value)

const canvasRef = ref<CanvasExpose | null>(null)
const designerRoot = ref<HTMLElement | null>(null)
const {
  isFullscreen,
  fallbackFullscreen: isPseudoFullscreen,
  toggleFullscreen
} = useElementFullscreen(designerRoot)
const canvasReady = ref(false)
const loading = ref(false)
const saving = ref(false)
const deploying = ref(false)
const loadError = ref('')
const modelDetail = ref<DesignerModelDetail | null>(null)
const traceResult = ref<DesignerTraceResult | null>(null)
const selectedNode = ref<BpmnElementInfo | null>(null)
/** bpmn-js moddle 实例与流程根元素（属性面板使用） */
const moddle = ref<ModdleLike | null>(null)
const processElement = ref<unknown>(null)
const processBo = computed<ModdleElement | null>(() => {
  const el = processElement.value as { businessObject?: ModdleElement } | null
  return el && el.businessObject ? el.businessObject : null
})
/** 画布内容是否被修改 */
const dirty = ref(false)
/** 流程名称/描述是否被修改 */
const metaDirty = ref(false)
/** 当前流程名称/描述（保存时随 XML 一起提交） */
const currentName = ref('')
const currentDescription = ref('')

const createVisible = ref(false)
const createSubmitting = ref(false)
const createForm = reactive<{ name: string; description: string; systemId: number | null }>({
  name: '',
  description: '',
  systemId: null
})
const systemOptions = ref<Array<{ label: string; value: number }>>([])
/** 保存时若尚无 modelId：先新建再保存 */
const pendingSaveAfterCreate = ref(false)
/** 另存为模式：新建后保存当前画布与元数据 */
const saveAsMode = ref(false)
/** 当前选择数量与缩放（由画布事件同步） */
const selectionCount = ref(0)
const zoomPercent = ref(100)

const params = computed(() => parseDesignerQuery(route.query))
const mode = computed<DesignerMode>(() => params.value.mode)
const modeLabel = computed(() => DESIGNER_MODE_LABEL[mode.value])
const isEdit = computed(() => mode.value === DESIGNER_MODE.EDIT)
const isReadOnly = computed(() => !isEdit.value)
const isTrace = computed(() => mode.value === DESIGNER_MODE.TRACE)
const modelId = computed(() => params.value.modelId)
const isDeployed = computed(() => modelDetail.value?.deployed === true)
const hasUnsaved = computed(() => dirty.value || metaDirty.value)
/** 是否为旧设计器模型打开到新设计器（D-22 显式提示，不静默失败） */
const isLegacyModelError = computed(() => loadError.value.includes('不是新版设计器格式'))
/** 追踪态审批意见按节点分组（nodeId 缺失的评论归入流程级） */
const commentsByNode = computed<Record<string, TraceComment[]>>(() => {
  const map: Record<string, TraceComment[]> = {}
  for (const item of traceResult.value?.comments ?? []) {
    const nodeId = item.nodeId || ''
    if (!map[nodeId]) map[nodeId] = []
    map[nodeId].push(item)
  }
  return map
})
/** 追踪态扁平意见列表（右侧面板展示） */
const traceCommentList = computed(() => traceResult.value?.comments ?? [])

const canSave = computed(() => isEdit.value && !isDeployed.value && !saving.value && !loading.value)
const canMutate = computed(() => isEdit.value && !isDeployed.value && !loading.value && !saving.value && !deploying.value)
const canUndoNow = computed(() => {
  void dirty.value
  return canMutate.value && canvasRef.value?.canUndo?.() === true
})
const canRedoNow = computed(() => {
  void dirty.value
  return canMutate.value && canvasRef.value?.canRedo?.() === true
})
const canDeploy = computed(
  () => isEdit.value && !!modelId.value && !isDeployed.value && !deploying.value && !loading.value
)

const pageTitle = computed(() => {
  if (currentName.value) return currentName.value
  if (traceResult.value && traceResult.value.procDefName) return traceResult.value.procDefName
  return mode.value === DESIGNER_MODE.EDIT ? '新建流程（未保存）' : '流程设计器'
})

/** 同步画布上下文（moddle 与流程根元素） */
function syncCanvasContext(): void {
  const canvas = canvasRef.value
  if (!canvas) return
  moddle.value = canvas.getModdle ? canvas.getModdle() : null
  processElement.value = canvas.getProcessElement ? canvas.getProcessElement() : null
}

/** 属性面板修改后的联动：通知画布刷新元素并标记未保存 */
function onPropertyChange(): void {
  const bo = selectedNode.value?.businessObject
  if (bo && selectedNode.value) {
    selectedNode.value = {
      ...selectedNode.value,
      name: typeof bo.name === 'string' ? bo.name : selectedNode.value.name
    }
  }
  const target = selectedNode.value?.element ?? processElement.value
  canvasRef.value?.notifyElementChanged?.(target)
  canvasRef.value?.markDirty?.()
  dirty.value = true
}

let loadSeq = 0

/** 按路由参数加载画布内容 */
async function load(): Promise<void> {
  const seq = ++loadSeq
  const current = params.value
  loadError.value = ''
  selectedNode.value = null
  modelDetail.value = null
  traceResult.value = null
  currentName.value = ''
  currentDescription.value = ''
  dirty.value = false
  metaDirty.value = false
  loading.value = true
  canvasRef.value?.clearTraceHighlight?.()
  canvasRef.value?.clearCommentBubble?.()
  await nextTick()
  const canvas = canvasRef.value
  if (!canvas) {
    loading.value = false
    return
  }
  try {
    if (current.mode === DESIGNER_MODE.TRACE) {
      if (!current.procInstId) {
        throw new Error('缺少 procInstId，无法打开追踪视图')
      }
      const trace = await getDesignerTrace(current.procInstId)
      if (seq !== loadSeq) return
      traceResult.value = trace
      if (!trace.xml) {
        throw new Error('未获取到流程定义 XML')
      }
      if (canvas.importXml) await canvas.importXml(trace.xml)
      if (seq === loadSeq) {
        syncCanvasContext()
        canvas.applyTraceHighlight?.(trace.activeNodeIds ?? [], trace.historyNodeIds ?? [])
      }
    } else if (current.modelId) {
      const detail = await getDesignerModelXml(current.modelId)
      if (seq !== loadSeq) return
      modelDetail.value = detail
      currentName.value = detail.name || ''
      currentDescription.value = detail.description ?? ''
      if (canvas.importXml) await canvas.importXml(detail.xml || '')
      if (seq === loadSeq) syncCanvasContext()
    } else if (current.mode === DESIGNER_MODE.EDIT) {
      if (canvas.createBlankDiagram) await canvas.createBlankDiagram()
      if (seq === loadSeq) syncCanvasContext()
    } else {
      throw new Error('缺少 modelId，无法打开查看视图')
    }
  } catch (error) {
    if (seq !== loadSeq) return
    loadError.value = error instanceof Error ? error.message : '加载流程图失败'
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function onCanvasReady(): void {
  canvasReady.value = true
  void load()
}

function onElementSelected(payload: BpmnElementInfo | null): void {
  selectedNode.value = payload
}

/** 追踪态点击节点：弹出该节点审批意见气泡（D-20） */
function onElementClick(payload: BpmnElementInfo | null): void {
  if (mode.value !== DESIGNER_MODE.TRACE || !payload) return
  const nodeId = payload.id
  const comments = commentsByNode.value[nodeId] ?? []
  canvasRef.value?.toggleCommentBubble?.(nodeId, comments)
}

function onDirtyChange(value: boolean): void {
  dirty.value = value
}

function onToolboxSelect(payload: { item: ToolboxItem; event: MouseEvent }): void {
  canvasRef.value?.startCreate?.(payload.item, payload.event)
}

/* ==================== D-05 新建 / 保存 / 部署 ==================== */

/** 加载系统别下拉选项 */
async function ensureSystemsLoaded(): Promise<void> {
  if (systemOptions.value.length > 0) return
  try {
    const list = await listSystems()
    systemOptions.value = (list || []).map((item) => ({
      label: item.sysName,
      value: Number(item.id)
    }))
  } catch {
    systemOptions.value = []
  }
}

function openCreateModal(pendingSave: boolean, saveAs = false): void {
  pendingSaveAfterCreate.value = pendingSave
  saveAsMode.value = saveAs
  createForm.name = saveAs ? `${currentName.value || '未命名流程'} 副本` : (currentName.value || '')
  createForm.description = currentDescription.value || ''
  createForm.systemId = modelDetail.value?.systemId ?? (systemOptions.value.length ? systemOptions.value[0].value : null)
  createVisible.value = true
  void ensureSystemsLoaded().then(() => {
    if (createForm.systemId === null && systemOptions.value.length) {
      createForm.systemId = systemOptions.value[0].value
    }
  })
}

async function submitCreate(): Promise<void> {
  const name = createForm.name.trim()
  if (!name) {
    message.warning('请输入流程名称')
    return
  }
  if (createForm.systemId === null) {
    message.warning('请选择所属系统')
    return
  }
  createSubmitting.value = true
  const shouldSaveAfter = pendingSaveAfterCreate.value
  // 新建前若画布有内容且要接着保存，先抓取当前 XML / SVG
  let pendingXml = ''
  let pendingSvg = ''
  if (shouldSaveAfter && canvasRef.value?.saveXml) {
    try {
      pendingXml = await canvasRef.value.saveXml()
      if (canvasRef.value.saveSvg) {
        pendingSvg = await canvasRef.value.saveSvg()
      }
    } catch {
      pendingXml = ''
    }
  }
  try {
    const newId = await createDesignerModel({
      name,
      description: createForm.description.trim(),
      systemId: createForm.systemId
    })
    createVisible.value = false
    pendingSaveAfterCreate.value = false
    if (shouldSaveAfter && pendingXml && canvasRef.value?.resetDirty) {
      await saveDesignerModelXml(newId, {
        name,
        description: createForm.description.trim(),
        xml: pendingXml,
        svg: pendingSvg || undefined
      })
      dirty.value = false
      metaDirty.value = false
      canvasRef.value.resetDirty()
      message.success(saveAsMode.value ? '另存为成功' : '流程已创建并保存')
      saveAsMode.value = false
    } else {
      message.success('新建流程成功')
    }
    await router.replace({ path: '/designer', query: { mode: 'edit', modelId: String(newId) } })
  } catch {
    // 请求层已提示错误；保留弹窗便于修改重试
  } finally {
    createSubmitting.value = false
  }
}

/** 流程属性面板直接编辑流程名称/描述：同步模型元信息与 BPMN process 元素 */
function onProcessMetaChange(payload: { name: string; description: string }): void {
  const prevName = currentName.value
  const prevDesc = currentDescription.value
  currentName.value = payload.name
  currentDescription.value = payload.description
  const bo = processBo.value
  if (bo) {
    bo.name = payload.name
    writeDocumentation(bo, moddle.value, payload.description)
  }
  if (payload.name !== prevName || payload.description !== prevDesc) {
    metaDirty.value = true
    canvasRef.value?.notifyElementChanged?.(processElement.value)
    canvasRef.value?.markDirty?.()
  }
}

/** 保存前把流程名称/描述同步到 BPMN process 元素，确保部署后的流程定义名称一致 */
function syncProcessMetaToModel(): void {
  const bo = processBo.value
  if (!bo) return
  const name = currentName.value.trim()
  if (name) bo.name = name
  writeDocumentation(bo, moddle.value, currentDescription.value || '')
}

/** 保存 XML 与名称/描述；返回是否成功 */
async function doSave(): Promise<boolean> {
  if (!modelId.value || !canvasRef.value) {
    return false
  }
  if (isDeployed.value) {
    message.warning('流程已部署，不能保存修改')
    return false
  }
  const name = currentName.value.trim()
  if (!name) {
    message.warning('请输入流程名称')
    return false
  }
  saving.value = true
  try {
    syncProcessMetaToModel()
    const xml = canvasRef.value.saveXml ? await canvasRef.value.saveXml() : ''
    if (!xml) {
      throw new Error('未能导出流程图 XML')
    }
    let svg = ''
    try {
      svg = canvasRef.value.saveSvg ? await canvasRef.value.saveSvg() : ''
    } catch {
      svg = ''
    }
    const saved = await saveDesignerModelXml(modelId.value, {
      name,
      description: currentDescription.value || '',
      xml,
      svg: svg || undefined
    })
    modelDetail.value = saved
    currentName.value = saved.name || name
    currentDescription.value = saved.description ?? ''
    dirty.value = false
    metaDirty.value = false
    canvasRef.value.resetDirty?.()
    message.success('保存成功')
    return true
  } catch (error) {
    if (error instanceof Error && error.message === '未能导出流程图 XML') {
      message.error(error.message)
    }
    return false
  } finally {
    saving.value = false
  }
}

async function handleSave(): Promise<void> {
  if (!isEdit.value) return
  if (!modelId.value) {
    // 空白画布：先新建（弹窗）再保存当前 XML
    openCreateModal(true)
    return
  }
  if (isDeployed.value) {
    message.warning('流程已部署，不能保存修改')
    return
  }
  await doSave()
}

async function handleDeploy(): Promise<void> {
  if (!modelId.value || isDeployed.value || deploying.value) return
  // 部署前先保存最新内容，保证部署与画布一致
  if (hasUnsaved.value || !modelDetail.value) {
    const ok = await doSave()
    if (!ok) return
  }
  deploying.value = true
  try {
    const result = await deployDesignerModel(modelId.value)
    if (modelDetail.value) {
      modelDetail.value = { ...modelDetail.value, deployed: true }
    }
    dirty.value = false
    metaDirty.value = false
    message.success(`部署成功${result.version ? `（版本 v${result.version}）` : ''}`)
  } catch {
    // 请求层已统一提示失败原因
  } finally {
    deploying.value = false
  }
}

/* ==================== Q-06 工具栏命令 / 快捷键 ==================== */

function openSaveAsModal(): void {
  if (!canMutate.value) return
  openCreateModal(true, true)
}

async function handleExportXml(): Promise<void> {
  if (!canvasRef.value?.saveXml) return
  try {
    const xml = await canvasRef.value.saveXml()
    if (!xml) {
      message.error('未能导出流程图 XML')
      return
    }
    const name = (currentName.value || 'process').trim() || 'process'
    triggerBlobDownload(new Blob([xml], { type: 'application/xml;charset=utf-8' }), `${name}.bpmn20.xml`)
    message.success('已导出 BPMN XML')
  } catch (error) {
    message.error(error instanceof Error ? error.message : '导出 BPMN XML 失败')
  }
}

function handleUndo(): void {
  canvasRef.value?.undo?.()
}
function handleRedo(): void {
  canvasRef.value?.redo?.()
}
function handleEditCommand(key: string): void {
  if (!canMutate.value) return
  if (key === 'cut') {
    if (!canvasRef.value?.cutSelected?.()) message.warning('请先选中要剪切的元素')
  } else if (key === 'copy') {
    if (!canvasRef.value?.copySelected?.()) message.warning('请先选中要复制的元素')
  } else if (key === 'paste') {
    if (!canvasRef.value?.pasteClipboard?.()) message.warning('剪贴板为空，无法粘贴')
  } else if (key === 'delete') {
    if (!canvasRef.value?.deleteSelected?.()) message.warning('请先选中要删除的元素')
  }
}

const editMenuOptions = computed(() => [
  { label: '剪切 (Ctrl+X)', key: 'cut', disabled: !canMutate.value || selectionCount.value === 0 },
  { label: '复制 (Ctrl+C)', key: 'copy', disabled: !canMutate.value || selectionCount.value === 0 },
  { label: '粘贴 (Ctrl+V)', key: 'paste', disabled: !canMutate.value },
  { label: '删除 (Delete)', key: 'delete', disabled: !canMutate.value || selectionCount.value === 0 }
])

const alignMenuOptions = computed(() => [
  { label: '左对齐', key: 'left', disabled: !canMutate.value || selectionCount.value < 2 },
  { label: '水平居中', key: 'center', disabled: !canMutate.value || selectionCount.value < 2 },
  { label: '右对齐', key: 'right', disabled: !canMutate.value || selectionCount.value < 2 },
  { label: '顶对齐', key: 'top', disabled: !canMutate.value || selectionCount.value < 2 },
  { label: '垂直居中', key: 'middle', disabled: !canMutate.value || selectionCount.value < 2 },
  { label: '底对齐', key: 'bottom', disabled: !canMutate.value || selectionCount.value < 2 }
])

function handleAlignCommand(key: string): void {
  if (!canMutate.value) return
  if (selectionCount.value < 2) {
    message.warning('请至少选择两个元素再对齐')
    return
  }
  const ok = canvasRef.value?.alignSelected?.(key as 'left' | 'right' | 'center' | 'top' | 'bottom' | 'middle')
  if (!ok) message.warning('当前画布不支持该对齐操作')
}

function handleZoomIn(): void {
  canvasRef.value?.zoomIn?.()
}
function handleZoomOut(): void {
  canvasRef.value?.zoomOut?.()
}
function handleZoomReset(): void {
  canvasRef.value?.resetZoom?.()
}
function handleFit(): void {
  canvasRef.value?.fitViewport?.()
}

function onSelectionChange(count: number): void {
  selectionCount.value = count
}
function onZoomChange(percent: number): void {
  zoomPercent.value = percent
}

function isTypingTarget(target: EventTarget | null): boolean {
  const el = target as HTMLElement | null
  if (!el) return false
  const tag = (el.tagName || '').toLowerCase()
  return tag === 'input' || tag === 'textarea' || tag === 'select' || el.isContentEditable === true
}

function onKeydown(event: KeyboardEvent): void {
  if (isTypingTarget(event.target)) return
  const mod = event.ctrlKey || event.metaKey
  const key = event.key.toLowerCase()
  if (mod && key === 's') {
    event.preventDefault()
    if (event.shiftKey) openSaveAsModal()
    else void handleSave()
    return
  }
  if (!canMutate.value) return
  if (mod && key === 'z') {
    event.preventDefault()
    if (event.shiftKey) handleRedo()
    else handleUndo()
    return
  }
  if (mod && key === 'y') {
    event.preventDefault()
    handleRedo()
    return
  }
  if (mod && (key === 'c' || key === 'x' || key === 'v')) {
    event.preventDefault()
    handleEditCommand(key === 'c' ? 'copy' : key === 'x' ? 'cut' : 'paste')
    return
  }
  if (key === 'delete' || key === 'backspace') {
    if (selectionCount.value > 0) {
      event.preventDefault()
      handleEditCommand('delete')
    }
    return
  }
  if (mod && (key === '=' || key === '+')) {
    event.preventDefault()
    handleZoomIn()
    return
  }
  if (mod && key === '-') {
    event.preventDefault()
    handleZoomOut()
    return
  }
  if (mod && key === '0') {
    event.preventDefault()
    handleZoomReset()
  }
}
/* ==================== 离开拦截（D-09） ==================== */

function beforeUnloadHandler(event: BeforeUnloadEvent): void {
  if (!hasUnsaved.value) return
  event.preventDefault()
  event.returnValue = ''
}

onBeforeRouteLeave(() => {
  if (!hasUnsaved.value) return true
  return window.confirm('当前流程有未保存修改，确定离开吗？')
})

onMounted(() => {
  window.addEventListener('beforeunload', beforeUnloadHandler)
  window.addEventListener('keydown', onKeydown)
  if (canvasReady.value) {
    void load()
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', beforeUnloadHandler)
  window.removeEventListener('keydown', onKeydown)
})

function goBack(): void {
  const target = mode.value === DESIGNER_MODE.TRACE ? NAV_PATH.PROC_INST_MANAGE : NAV_PATH.MODEL_MANAGE
  void router.push({ path: target })
}

watch(
  () => `${params.value.mode}|${params.value.modelId}|${params.value.procInstId}`,
  () => {
    if (canvasReady.value) {
      void load()
    }
  }
)

// 进入/退出全屏后布局尺寸变化，通知 bpmn-js 重新计算画布（不重置当前缩放与视图位置）
watch(isFullscreen, async () => {
  await nextTick()
  window.dispatchEvent(new Event('resize'))
})
</script>

<template>
  <div
    ref="designerRoot"
    class="designer-v2"
    :class="{
      'designer-v2--light': isLightTheme,
      'designer-v2--fullscreen': isFullscreen,
      'designer-v2--pseudo-fullscreen': isPseudoFullscreen
    }"
  >
    <div class="designer-v2__toolbar">
      <n-space align="center" :size="12">
        <n-button size="small" @click="goBack">返回列表</n-button>
        <span class="designer-v2__title">{{ pageTitle }}</span>
        <n-tag size="small" type="info">{{ modeLabel }}</n-tag>
        <n-tag v-if="isDeployed" size="small" type="success">已部署</n-tag>
        <n-tag v-if="isEdit && hasUnsaved" size="small" type="warning">未保存</n-tag>
      </n-space>
      <div class="designer-v2__actions">
        <n-space v-if="isEdit" align="center" :size="8" class="designer-v2__actions-group">
          <n-button size="small" :disabled="loading || saving || deploying" @click="openCreateModal(false)">
            新建
          </n-button>
          <n-button size="small" :disabled="!canMutate" @click="openSaveAsModal">另存为</n-button>
          <n-button size="small" type="primary" :loading="saving" :disabled="!canSave" @click="handleSave">
            保存
          </n-button>
          <n-button size="small" type="success" :loading="deploying" :disabled="!canDeploy" @click="handleDeploy">
            部署
          </n-button>
          <n-button size="small" :disabled="!canUndoNow" title="撤销 (Ctrl+Z)" @click="handleUndo">撤销</n-button>
          <n-button size="small" :disabled="!canRedoNow" title="重做 (Ctrl+Y)" @click="handleRedo">重做</n-button>
          <n-dropdown trigger="click" :options="editMenuOptions" @select="handleEditCommand">
            <n-button size="small" :disabled="!canMutate">编辑</n-button>
          </n-dropdown>
          <n-dropdown trigger="click" :options="alignMenuOptions" @select="handleAlignCommand">
            <n-button size="small" :disabled="!canMutate">对齐</n-button>
          </n-dropdown>
          <n-button size="small" :disabled="!canMutate" @click="handleExportXml">导出 XML</n-button>
        </n-space>
        <n-space align="center" :size="4" class="designer-v2__zoom-group">
          <n-button size="small" quaternary :disabled="loading" title="缩小 (Ctrl+-)" @click="handleZoomOut">－</n-button>
          <span class="designer-v2__zoom-text" title="当前缩放比例">{{ zoomPercent }}%</span>
          <n-button size="small" quaternary :disabled="loading" title="放大 (Ctrl+=)" @click="handleZoomIn">＋</n-button>
          <n-button size="small" quaternary :disabled="loading" title="重置为 100% (Ctrl+0)" @click="handleZoomReset">100%</n-button>
          <n-button size="small" quaternary :disabled="loading" title="适应画布" @click="handleFit">适应画布</n-button>
        </n-space>
        <n-button
          size="small"
          data-fullscreen-toggle
          :title="isFullscreen ? '退出全屏（Esc）' : '全屏'"
          @click="toggleFullscreen"
        >
          {{ isFullscreen ? '退出全屏' : '全屏' }}
        </n-button>
      </div>
    </div>

    <div class="designer-v2__body">
      <DesignerToolbox v-if="isEdit" :disabled="loading || saving || deploying" @select="onToolboxSelect" />

      <div class="designer-v2__canvas">
        <BpmnCanvas
          ref="canvasRef"
          :read-only="isReadOnly"
          :theme="designerTheme"
          @ready="onCanvasReady"
          @element-selected="onElementSelected"
          @element-click="onElementClick"
          @dirty-change="onDirtyChange"
          @selection-change="onSelectionChange"
          @zoom-change="onZoomChange"
        />
        <div v-if="loading" class="designer-v2__overlay">加载中…</div>
        <div v-else-if="loadError" class="designer-v2__overlay designer-v2__overlay--error">
          <div>{{ loadError }}</div>
          <n-space v-if="isLegacyModelError" justify="center" :size="12" style="margin-top: 12px">
            <span>经典版设计器已下线，请使用新版设计器重新创建或导入该流程</span>
            <n-button size="small" @click="goBack">返回列表</n-button>
          </n-space>
        </div>
      </div>

      <aside v-if="isEdit" class="designer-v2__panel">
        <PropertyPanel
          :bo="selectedNode?.businessObject ?? null"
          :process-bo="processBo"
          :moddle="moddle"
          :process-name="currentName"
          :process-description="currentDescription"
          @change="onPropertyChange"
          @process-meta-change="onProcessMetaChange"
        />
      </aside>
      <aside v-else class="designer-v2__panel designer-v2__panel--info">
        <div class="prop-group-title">{{ isTrace ? '流程追踪' : '流程信息' }}</div>
        <template v-if="isTrace">
          <div class="trace-legend">
            <span class="trace-legend__item trace-legend__item--active">当前节点</span>
            <span class="trace-legend__item trace-legend__item--history">已流转节点</span>
          </div>
          <div class="designer-v2__panel-title" style="margin-top: 12px; font-size: 13px">
            审批意见（{{ traceCommentList.length }}）
          </div>
          <div v-if="traceCommentList.length === 0" class="designer-v2__panel-empty">
            暂无审批意见，点击画布节点可查看该节点意见气泡。
          </div>
          <div v-else class="trace-comment-list">
            <div v-for="item in traceCommentList" :key="item.id" class="trace-comment-list__item">
              <div class="trace-comment-list__meta">
                <span>{{ item.userId || '系统' }}</span>
                <span>{{ item.time || '' }}</span>
              </div>
              <div class="trace-comment-list__node">节点：{{ item.nodeId || '流程级' }}</div>
              <div class="trace-comment-list__message">{{ item.message || item.fullMessage || '' }}</div>
            </div>
          </div>
          <div class="designer-v2__panel-hint">提示：点击画布中的节点可查看该节点审批意见气泡。</div>
        </template>
        <template v-else>
          <div class="designer-v2__info-row"><span class="prop-label">流程名称</span>{{ currentName || '-' }}</div>
          <div class="designer-v2__info-row">
            <span class="prop-label">流程描述</span>{{ currentDescription || '-' }}
          </div>
          <div class="designer-v2__info-row">
            <span class="prop-label">流程状态</span>{{ isDeployed ? '已部署' : '未部署' }}
          </div>
          <div class="designer-v2__panel-hint">只读查看态（新版设计器，不使用 iframe）。</div>
        </template>
      </aside>
    </div>

    <!-- 新建流程 -->
    <n-modal
      v-model:show="createVisible"
      preset="card"
      title="新建流程"
      style="width: 480px"
      :mask-closable="!createSubmitting"
      :closable="!createSubmitting"
    >
      <div class="designer-v2__form">
        <div class="designer-v2__form-item">
          <span class="designer-v2__form-label">流程名称</span>
          <n-input v-model:value="createForm.name" placeholder="请输入流程名称" maxlength="200" />
        </div>
        <div class="designer-v2__form-item">
          <span class="designer-v2__form-label">所属系统</span>
          <n-select
            v-model:value="createForm.systemId"
            :options="systemOptions"
            placeholder="请选择所属系统"
          />
        </div>
        <div class="designer-v2__form-item">
          <span class="designer-v2__form-label">流程描述</span>
          <n-input
            v-model:value="createForm.description"
            type="textarea"
            placeholder="选填，请输入流程描述"
            :autosize="{ minRows: 2, maxRows: 4 }"
            maxlength="1000"
          />
        </div>
      </div>
      <template #footer>
        <n-space justify="end">
          <n-button :disabled="createSubmitting" @click="createVisible = false; saveAsMode = false; pendingSaveAfterCreate = false">取消</n-button>
          <n-button type="primary" :loading="createSubmitting" @click="submitCreate">确定</n-button>
        </n-space>
      </template>
    </n-modal>

    </div>
</template>

<style scoped>
/* 隐藏 bpmn-js 默认右下角 bpmn.io 归属标识（MIT 协议，不强制界面展示） */
.designer-v2 :deep(.bjs-powered-by) {
  display: none !important;
}
.designer-v2__actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}
.designer-v2__zoom-text {
  min-width: 42px;
  text-align: center;
  font-size: 12px;
}
.designer-v2 {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: calc(100vh - 190px);
  min-height: 520px;
  box-sizing: border-box;
}

.designer-v2--fullscreen {
  width: 100vw;
  height: 100vh;
  min-height: 0;
  padding: 14px;
  background: var(--app-bg, #070b18);
  overflow: hidden;
}

.designer-v2--pseudo-fullscreen {
  position: fixed;
  inset: 0;
  z-index: 1000;
  width: auto;
  height: auto;
}

.designer-v2__actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
}

.designer-v2__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 16px;
  border: 1px solid var(--app-border, rgba(255, 255, 255, 0.09));
  background: rgba(13, 19, 38, 0.72);
  backdrop-filter: blur(16px);
  box-shadow: 0 8px 28px rgba(2, 6, 23, 0.24);
}

.designer-v2__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--app-text, #e8ecf7);
}

.designer-v2__body {
  display: flex;
  gap: 12px;
  flex: 1;
  min-height: 0;
}

.designer-v2__canvas {
  position: relative;
  flex: 1;
  min-width: 0;
  border-radius: 16px;
  border: 1px solid var(--app-border, rgba(255, 255, 255, 0.09));
  background: #080d1b;
  box-shadow: 0 12px 36px rgba(2, 6, 23, 0.28);
  overflow: hidden;
}

.designer-v2__overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(7, 11, 24, 0.74);
  backdrop-filter: blur(4px);
  color: var(--app-text, #e8ecf7);
  font-size: 14px;
  z-index: 5;
}

.designer-v2__overlay--error {
  color: #fca5a5;
  background: rgba(7, 11, 24, 0.86);
  padding: 24px;
  text-align: center;
}

.designer-v2__panel {
  width: 340px;
  flex-shrink: 0;
  border-radius: 16px;
  border: 1px solid var(--app-border, rgba(255, 255, 255, 0.09));
  background: rgba(13, 19, 38, 0.72);
  backdrop-filter: blur(16px);
  box-shadow: 0 8px 28px rgba(2, 6, 23, 0.24);
  padding: 14px;
  overflow-y: auto;
}

.designer-v2__panel-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--app-text, #e8ecf7);
  padding-bottom: 10px;
  border-bottom: 1px solid var(--app-border, rgba(255, 255, 255, 0.09));
  margin-bottom: 12px;
}

.designer-v2__panel-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.designer-v2__field {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.designer-v2__label {
  font-size: 12px;
  color: var(--app-text-sub, #93a0bd);
}

.designer-v2__value {
  font-size: 13px;
  color: var(--app-text, #e8ecf7);
  word-break: break-all;
}

.designer-v2__placeholder,
.designer-v2__panel-empty {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--app-text-sub, #93a0bd);
}

.designer-v2__form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.designer-v2__form-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.designer-v2__form-label {
  font-size: 12px;
  color: var(--app-text-sub, #93a0bd);
}

.designer-v2__panel--info {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.designer-v2__info-row {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
  color: var(--app-text, #e8ecf7);
  word-break: break-all;
}

.designer-v2__panel-hint {
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--app-text-mute, #64728f);
}

.trace-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.trace-legend__item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--app-text-sub, #93a0bd);
}

.trace-legend__item::before {
  content: '';
  width: 12px;
  height: 12px;
  border-radius: 3px;
  border: 2px solid transparent;
}

.trace-legend__item--active::before {
  border-color: #fb923c;
  background: rgba(251, 146, 60, 0.22);
  box-shadow: 0 0 8px rgba(251, 146, 60, 0.35);
}

.trace-legend__item--history::before {
  border-color: #34d399;
  background: rgba(16, 185, 129, 0.2);
  box-shadow: 0 0 8px rgba(52, 211, 153, 0.28);
}

.trace-comment-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 8px;
}

.trace-comment-list__item {
  padding: 8px 10px;
  border-radius: 10px;
  border: 1px solid var(--app-border, rgba(255, 255, 255, 0.09));
  background: rgba(255, 255, 255, 0.03);
}

.trace-comment-list__meta {
  display: flex;
  justify-content: space-between;
  gap: 6px;
  font-size: 11px;
  color: var(--app-text-sub, #93a0bd);
}

.trace-comment-list__node {
  font-size: 11px;
  color: var(--app-text-mute, #64728f);
  margin-top: 2px;
}

.trace-comment-list__message {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--app-text, #e8ecf7);
  word-break: break-word;
}

/* ------------------------------------------------------------------ */
/* 主题 2：亮色工作区（.designer-v2--light）                             */
/* 参考 Camunda Web Modeler / bpmn.io：浅灰白底、白面板、蓝色强调色       */
/* ------------------------------------------------------------------ */

.designer-v2--light {
  color-scheme: light;
  --app-bg: #f8fafc;
  --app-bg-2: #ffffff;
  --app-card: #ffffff;
  --app-card-hover: #f1f5f9;
  --app-item: #f8fafc;
  --app-border: #e2e8f0;
  --app-border-hover: #bfdbfe;
  --app-text: #0f172a;
  --app-text-sub: #475569;
  --app-text-secondary: #475569;
  --app-text-mute: #64748b;
  --app-indigo: #2563eb;
  --app-violet: #7c3aed;
  --app-cyan: #0284c7;
  --app-green: #059669;
  --app-amber: #d97706;
  --app-red: #dc2626;
  --app-blue: #2563eb;
}

.designer-v2--light .designer-v2__toolbar {
  border-color: #e2e8f0;
  background: #ffffff;
  backdrop-filter: blur(16px);
  box-shadow: 0 8px 28px rgba(15, 23, 42, 0.06);
}

.designer-v2--light .designer-v2__title {
  color: #0f172a;
}

.designer-v2--light .designer-v2__canvas {
  border-color: #e2e8f0;
  background: #f8fafc;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.07);
}

.designer-v2--light .designer-v2__overlay {
  background: rgba(248, 250, 252, 0.82);
  color: #334155;
}

.designer-v2--light .designer-v2__overlay--error {
  color: #b91c1c;
  background: rgba(254, 242, 242, 0.94);
}

.designer-v2--light .designer-v2__panel {
  border-color: #e2e8f0;
  background: #ffffff;
  backdrop-filter: blur(16px);
  box-shadow: 0 8px 28px rgba(15, 23, 42, 0.06);
}

.designer-v2--light .designer-v2__panel-title {
  color: #0f172a;
  border-bottom-color: #e2e8f0;
}

.designer-v2--light .designer-v2__label,
.designer-v2--light .designer-v2__placeholder,
.designer-v2--light .designer-v2__panel-empty,
.designer-v2--light .designer-v2__form-label,
.designer-v2--light .designer-v2__panel-hint {
  color: #64748b;
}

.designer-v2--light .designer-v2__value,
.designer-v2--light .designer-v2__info-row {
  color: #1e293b;
}

.designer-v2--light .trace-legend__item {
  color: #475569;
}

.designer-v2--light .trace-legend__item--active::before {
  border-color: #ea580c;
  background: rgba(234, 88, 12, 0.16);
  box-shadow: none;
}

.designer-v2--light .trace-legend__item--history::before {
  border-color: #059669;
  background: rgba(5, 150, 105, 0.16);
  box-shadow: none;
}

.designer-v2--light .trace-comment-list__item {
  border-color: #e2e8f0;
  background: #f8fafc;
}

.designer-v2--light .trace-comment-list__meta {
  color: #64748b;
}

.designer-v2--light .trace-comment-list__node {
  color: #94a3b8;
}

.designer-v2--light .trace-comment-list__message {
  color: #334155;
}

/* 工具箱（子组件）亮色覆盖 */
.designer-v2--light :deep(.designer-toolbox) {
  border-color: #e2e8f0;
  background: #ffffff;
  backdrop-filter: blur(16px);
  box-shadow: 0 8px 28px rgba(15, 23, 42, 0.06);
}

.designer-v2--light :deep(.designer-toolbox__header) {
  color: #0f172a;
}

.designer-v2--light :deep(.designer-toolbox__hint) {
  color: #64748b;
  border-bottom-color: #e2e8f0;
}

.designer-v2--light :deep(.designer-toolbox__group-header) {
  background: #f1f5f9;
  color: #334155;
}

.designer-v2--light :deep(.designer-toolbox__group-header:hover) {
  background: #e0e7ff;
  color: #1d4ed8;
}

.designer-v2--light :deep(.designer-toolbox__chevron) {
  color: #64748b;
}

.designer-v2--light :deep(.designer-toolbox__count) {
  color: #94a3b8;
}

.designer-v2--light :deep(.designer-toolbox__item) {
  background: transparent;
  color: #334155;
}

.designer-v2--light :deep(.designer-toolbox__item:hover:not(:disabled)) {
  background: #eff6ff;
  border-color: #bfdbfe;
  color: #1d4ed8;
}

/* 属性面板（子组件）亮色覆盖 */
.designer-v2--light :deep(.prop-group-title) {
  color: #0f172a;
  border-bottom-color: #e2e8f0;
}

.designer-v2--light :deep(.prop-empty),
.designer-v2--light :deep(.prop-label),
.designer-v2--light :deep(.prop-hint),
.designer-v2--light :deep(.prop-mini) {
  color: #64748b;
}

.designer-v2--light :deep(.prop-subtitle),
.designer-v2--light :deep(.prop-item__title) {
  color: #1e293b;
}

.designer-v2--light :deep(.prop-item) {
  border-color: #e2e8f0;
  background: #f8fafc;
}

.designer-v2--light :deep(.prop-error) {
  color: #dc2626;
}
</style>


