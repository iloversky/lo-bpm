<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  IFRAME_EVENT,
  type EditorErrorPayload,
  type ModelSavedPayload
} from '@/utils/compat'
import {
  buildDesignerIframeSrc,
  type DesignerMode
} from '@/utils/designerUrl'
import {
  buildDesignerBridgeScript,
  classifyDesignerLanding,
  parseDesignerMessage,
  readIframePathname
} from '@/utils/designerBridge'

/**
 * 设计器 iframe 容器（T-21 / T-22 / T-23）。
 *
 * <p>职责：按三态生成同域后端原路径、iframe 加载后注入桥接脚本把旧设计器的
 * 保存/关闭/错误转成 postMessage、校验消息来源并转发事件给宿主、检测 iframe
 * 落点是否为登录页（Session 过期）或旧关闭跳转（兜底）。</p>
 *
 * <p>不复制 editor-app 静态资源（AC-03.1）；样式通过 scoped 限制，iframe 独立文档，
 * Naive UI 样式不会污染设计器（AC-03.4）。</p>
 */
const props = defineProps<{
  mode: DesignerMode
  modelId: string
  /** 实例追踪态（trace）需要，与 modelId 拼成 procInstId:modelId */
  procInstId?: string
}>()

const emit = defineEmits<{
  (event: 'saved', payload: ModelSavedPayload): void
  (event: 'close'): void
  (event: 'error', payload: EditorErrorPayload): void
  (event: 'session-expired'): void
}>()

const iframeRef = ref<HTMLIFrameElement | null>(null)

const iframeSrc = computed(() =>
  buildDesignerIframeSrc({
    mode: props.mode,
    modelId: props.modelId,
    procInstId: props.procInstId
  })
)

/**
 * 在 iframe 文档内注入桥接脚本（同域部署下可访问 contentDocument）。
 * 必须在 iframe load 之后执行：旧页面的 KISBPM/XMLHttpRequest 等全局对象此时已就绪。
 */
function injectBridge(frame: HTMLIFrameElement): void {
  try {
    const doc = frame.contentDocument
    const win = frame.contentWindow as
      | (Window & { __activitiDesignerBridgeInstalled?: boolean })
      | null
    if (!doc || !win) return
    if (win.__activitiDesignerBridgeInstalled) return
    const script = doc.createElement('script')
    script.textContent = buildDesignerBridgeScript()
    doc.documentElement.appendChild(script)
  } catch {
    // 跨域或文档不可访问时跳过注入；会话过期仍可通过落点 URL 检测
  }
}

function onIframeLoad(): void {
  const frame = iframeRef.value
  if (!frame) return

  const landing = classifyDesignerLanding(readIframePathname(frame))
  if (landing === 'session-expired') {
    emit('session-expired')
    return
  }
  if (landing === 'close') {
    // 旧关闭按钮跳 ./toHome 的兜底：桥接未生效时也按关闭处理
    emit('close')
    return
  }
  injectBridge(frame)
}

function onWindowMessage(event: MessageEvent): void {
  const frame = iframeRef.value
  const message = parseDesignerMessage(event.data, {
    origin: event.origin,
    expectedOrigin: window.location.origin,
    isFromIframe:
      event.source !== null && frame !== null && event.source === frame.contentWindow
  })
  if (!message) return

  if (message.event === IFRAME_EVENT.MODEL_SAVED) {
    emit('saved', message.payload)
  } else if (message.event === IFRAME_EVENT.EDITOR_ERROR) {
    emit('error', message.payload)
  } else if (message.event === IFRAME_EVENT.SESSION_EXPIRED) {
    emit('session-expired')
  } else {
    emit('close')
  }
}

onMounted(() => {
  window.addEventListener('message', onWindowMessage)
})

onBeforeUnmount(() => {
  window.removeEventListener('message', onWindowMessage)
})

defineExpose({
  /** 当前 iframe 地址（供宿主/测试断言三态） */
  iframeSrc
})
</script>

<template>
  <iframe
    v-if="iframeSrc"
    ref="iframeRef"
    class="designer-frame"
    :src="iframeSrc"
    title="流程设计器"
    sandbox="allow-scripts allow-same-origin allow-forms allow-popups"
    @load="onIframeLoad"
  />
  <div v-else class="designer-empty">缺少流程参数，无法打开设计器</div>
</template>

<style scoped>
.designer-frame {
  display: block;
  width: 100%;
  height: calc(100vh - 140px);
  border: 1px solid var(--border);
  border-radius: var(--border-radius-md);
  background: var(--background);
}

.designer-empty {
  padding: 48px 0;
  text-align: center;
  color: var(--app-text-sub);
}
</style>
