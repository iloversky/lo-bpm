<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NButton, NSpace, useMessage } from 'naive-ui'
import ModelerIframe from '@/components/ModelerIframe.vue'
import type { EditorErrorPayload, ModelSavedPayload } from '@/utils/compat'
import { NAV_PATH } from '@/router/navigation'
import {
  DESIGNER_MODE,
  DESIGNER_MODE_LABEL,
  resolveDesignerMode,
  type DesignerMode
} from '@/utils/designerUrl'
import { isLegacyRollout } from '@/utils/designerRollout'
import { SESSION_TIMEOUT_MESSAGE, triggerSessionTimeout } from '@/utils/request'
import { showError } from '@/utils/feedback'

/**
 * 设计器宿主页（T-21~T-23）。
 *
 * <p>路由：`/designer?mode=edit|view|trace&modelId=xxx[&procInstId=yyy]`。
 * 具体 iframe 地址、postMessage 校验、会话过期落点检测都在 ModelerIframe 组件内，
 * 本页只负责读取路由参数、展示三态标识并把设计器事件转成提示/导航。</p>
 */
const route = useRoute()
const router = useRouter()
const message = useMessage()

const mode = computed<DesignerMode>(() => resolveDesignerMode(route.query.mode))

const modelId = computed(() => {
  const value = route.query.modelId
  return typeof value === 'string' ? value : ''
})

const procInstId = computed(() => {
  const value = route.query.procInstId
  return typeof value === 'string' ? value : ''
})

const modeLabel = computed(() => DESIGNER_MODE_LABEL[mode.value])
/** P4 D-26：默认退场开关为 v2 → 经典版只读；回滚 legacy → 经典版恢复可编辑 */
const classicEditable = computed(() => isLegacyRollout())
const legacyBlocked = computed(() => mode.value === DESIGNER_MODE.EDIT && !classicEditable.value)

/** 经典版只读拦截时，可从列表或新版提示切回只读查看 */
function switchToViewOnly(): void {
  void router.replace({
    name: 'designer',
    query: { mode: DESIGNER_MODE.VIEW, modelId: modelId.value }
  })
}

/** 保存成功（AC-03.5）：提示保存成功；返回列表时会重新加载最新数据 */
function onSaved(payload: ModelSavedPayload): void {
  message.success(payload.name ? `保存成功：${payload.name}` : '保存成功')
}

/** 返回入口：实例追踪态回流程实例列表（T-25），编辑/查看态回流程定义列表 */
function listPath(): string {
  return mode.value === DESIGNER_MODE.TRACE ? NAV_PATH.PROC_INST_MANAGE : NAV_PATH.MODEL_MANAGE
}

/** 关闭（AC-03.2）：按当前设计器态返回对应列表 */
function onClose(): void {
  void router.push({ path: listPath() })
}

/** 设计器内错误（如 XSD 校验失败）：设计器内已原样 alert，这里同步给宿主提示 */
function onError(payload: EditorErrorPayload): void {
  showError(message, payload.message || '设计器发生错误')
}

/** 会话过期（AC-03.3）：与请求层共用同一处理器，清登录态并跳登录页 */
function onSessionExpired(): void {
  message.warning(SESSION_TIMEOUT_MESSAGE)
  triggerSessionTimeout()
}

function backToList(): void {
  void router.push({ path: listPath() })
}
</script>

<template>
  <n-space vertical :size="12">
    <n-space align="center">
      <n-button @click="backToList">返回列表</n-button>
      <span class="designer-mode">{{ modeLabel }}</span>
      <span class="designer-classic-tag">经典版设计器（仅维护）</span>
    </n-space>
    <div class="designer-classic-banner">
      {{
        classicEditable
          ? '当前处于退场开关回滚模式（legacy）：经典版设计器可临时编辑，建议尽快切回新版设计器。'
          : '经典版设计器已置为只读（仅维护），新增与编辑请使用新版设计器；如确需回退，可将退场开关切换为 legacy。'
      }}
    </div>
    <div v-if="legacyBlocked" class="designer-classic-blocked">
      <div class="designer-classic-blocked__title">经典版设计器已置为只读</div>
      <div class="designer-classic-blocked__desc">
        经典版设计器不再提供编辑能力，请返回「流程定义管理」使用新版设计器；如仅需查看流程图，可切换为只读查看态。
      </div>
      <n-space :size="12">
        <n-button type="primary" @click="switchToViewOnly">只读查看流程图</n-button>
        <n-button @click="backToList">返回列表</n-button>
      </n-space>
    </div>
    <ModelerIframe
      v-else
      :mode="mode"
      :model-id="modelId"
      :proc-inst-id="procInstId"
      @saved="onSaved"
      @close="onClose"
      @error="onError"
      @session-expired="onSessionExpired"
    />
  </n-space>
</template>

<style scoped>
.designer-mode {
  color: var(--app-text-sub);
  font-size: 14px;
}

.designer-classic-tag {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 12px;
  color: #fbbf24;
  border: 1px solid rgba(251, 191, 36, 0.45);
  background: rgba(251, 191, 36, 0.12);
}

.designer-classic-banner {
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: #fde68a;
  border: 1px solid rgba(251, 191, 36, 0.35);
  background: rgba(120, 53, 15, 0.25);
}

.designer-classic-blocked {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
  padding: 28px;
  border-radius: 12px;
  border: 1px solid var(--app-border, rgba(148, 163, 184, 0.25));
  background: rgba(15, 23, 42, 0.55);
}

.designer-classic-blocked__title {
  font-size: 16px;
  font-weight: 600;
  color: var(--app-text, #e2e8f0);
}

.designer-classic-blocked__desc {
  font-size: 13px;
  line-height: 1.7;
  color: var(--app-text-secondary, #94a3b8);
}

/* 亮色主题（主题 2）适配 */
html[data-theme="light"] .designer-classic-tag {
  color: #b45309;
  border-color: rgba(180, 83, 9, 0.3);
  background: rgba(245, 158, 11, 0.12);
}

html[data-theme="light"] .designer-classic-banner {
  color: #92400e;
  border-color: rgba(180, 83, 9, 0.28);
  background: #fffbeb;
}

html[data-theme="light"] .designer-classic-blocked {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .designer-classic-blocked__title {
  color: #0f172a;
}

html[data-theme="light"] .designer-classic-blocked__desc {
  color: #475569;
}
</style>
