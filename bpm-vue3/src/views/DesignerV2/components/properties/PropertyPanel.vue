<script setup lang="ts">
import { computed } from 'vue'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import PropertySection from './PropertySection.vue'
import GeneralProps from './GeneralProps.vue'
import AssignmentProps from './AssignmentProps.vue'
import DueDateProps from './DueDateProps.vue'
import FormProps from './FormProps.vue'
import MultiInstanceProps from './MultiInstanceProps.vue'
import ApprovalSemanticsProps from './ApprovalSemanticsProps.vue'
import ListenerProps from './ListenerProps.vue'
import FlowProps from './FlowProps.vue'
import ServiceProps from './ServiceProps.vue'
import CallActivityProps from './CallActivityProps.vue'
import CcNoticeProps from './CcNoticeProps.vue'
import EventProps from './EventProps.vue'
import DataProps from './DataProps.vue'
import ProcessDefinitionsProps from './ProcessDefinitionsProps.vue'

/**
 * 属性面板（D-11 ~ D-17 + D-28）。
 *
 * <p>按选中元素类型渲染对应分组：通用 / 分配 / 到期 / 表单 / 多实例 /
 * 监听器 / 流转 / 服务任务 / 调用活动 / 知会设置；未选中节点时显示流程属性。</p>
 */
const props = defineProps<{
  /** 当前选中 BPMN 业务对象（为空表示未选中，展示流程属性） */
  bo?: ModdleElement | null
  /** 流程根对象（用于未选中时展示流程属性） */
  processBo?: ModdleElement | null
  moddle?: ModdleLike | null
  /** 流程名称（模型元信息，流程属性直接编辑） */
  processName?: string
  /** 流程描述（模型元信息，流程属性直接编辑） */
  processDescription?: string
}>()

const emit = defineEmits<{
  (e: 'change'): void
  (e: 'process-meta-change', payload: { name: string; description: string }): void
}>()

const targetBo = computed<ModdleElement | null>(() => {
  if (props.bo && props.bo.$type !== 'bpmn:Process') return props.bo
  return props.processBo ?? props.bo ?? null
})

const type = computed(() => (targetBo.value && typeof targetBo.value.$type === 'string' ? targetBo.value.$type : ''))
const isProcess = computed(() => !props.bo || type.value === 'bpmn:Process')
const isUserTask = computed(() => type.value === 'bpmn:UserTask')
const isServiceTask = computed(() => type.value === 'bpmn:ServiceTask')
const isCallActivity = computed(() => type.value === 'bpmn:CallActivity')
const isSequenceFlow = computed(() => type.value === 'bpmn:SequenceFlow')
const isEvent = computed(() =>
  [
    'bpmn:StartEvent',
    'bpmn:EndEvent',
    'bpmn:IntermediateCatchEvent',
    'bpmn:IntermediateThrowEvent',
    'bpmn:BoundaryEvent'
  ].includes(type.value)
)
const isSubProcess = computed(() => type.value === 'bpmn:SubProcess')
const isDataRef = computed(
  () => type.value === 'bpmn:DataStoreReference' || type.value === 'bpmn:DataObjectReference'
)
const isActivity = computed(() => {
  const t = type.value
  return t.endsWith('Task') || t === 'bpmn:SubProcess' || t === 'bpmn:Transaction' || t === 'bpmn:CallActivity'
})

const panelTitle = computed(() => {
  if (!targetBo.value) return '属性'
  if (isProcess.value) return '流程属性'
  const local = type.value.replace(/^bpmn:/, '')
  return `属性 · ${local}`
})

function onChange(): void {
  emit('change')
}
</script>

<template>
  <div v-if="!targetBo" class="prop-empty">请在画布中选择一个节点</div>
  <template v-else>
    <div class="prop-group-title">{{ panelTitle }}</div>
    <PropertySection title="通用" :default-open="true">
      <GeneralProps
        :bo="targetBo"
        :moddle="props.moddle"
        :show-activity-flags="isActivity && !isProcess"
        :show-event-subprocess-flag="isSubProcess && !isProcess"
        :is-process="isProcess"
        :process-name="props.processName"
        :process-description="props.processDescription"
        @change="onChange"
        @process-meta-change="(payload) => emit('process-meta-change', payload)"
      />
    </PropertySection>

    <PropertySection v-if="isEvent" title="事件定义" :default-open="true">
      <EventProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isDataRef" title="数据引用" :default-open="true">
      <DataProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isProcess" title="消息 / 信号 / 数据存储定义" :default-open="false">
      <ProcessDefinitionsProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isUserTask" title="分配（办理人 / formKey）" :default-open="false">
      <AssignmentProps :bo="targetBo" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isUserTask" title="到期日期" :default-open="false">
      <DueDateProps :bo="targetBo" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isUserTask" title="表单属性" :default-open="false">
      <FormProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isActivity && !isProcess" title="多实例" :default-open="false">
      <MultiInstanceProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isUserTask" title="签批语义" :default-open="false">
      <ApprovalSemanticsProps :bo="targetBo" @change="onChange" />
    </PropertySection>

    <PropertySection title="监听器" :default-open="false">
      <ListenerProps
        :bo="targetBo"
        :moddle="props.moddle"
        :show-task-listener="isUserTask"
        :show-event-listener="isProcess"
        @change="onChange"
      />
    </PropertySection>

    <PropertySection v-if="isSequenceFlow" title="流转条件" :default-open="true">
      <FlowProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isServiceTask" title="服务任务" :default-open="true">
      <ServiceProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isCallActivity" title="调用活动参数" :default-open="true">
      <CallActivityProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>

    <PropertySection v-if="isUserTask" title="知会设置（待阅）" :default-open="false">
      <CcNoticeProps :bo="targetBo" :moddle="props.moddle" @change="onChange" />
    </PropertySection>
  </template>
</template>

<style scoped>
.prop-empty {
  font-size: 12px;
  color: var(--app-text-secondary, #94a3b8);
  padding: 6px 2px;
}

.prop-group-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--app-text, #e2e8f0);
  padding-bottom: 8px;
  margin-bottom: 8px;
  border-bottom: 1px solid var(--app-border, rgba(148, 163, 184, 0.2));
}

.prop-group-title + :deep(.prop-section) {
  margin-top: 2px;
}
</style>

<style>
/* 属性面板子组件共用样式（全局 prop- 前缀，避免各分组组件重复声明） */
.prop-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.prop-label {
  font-size: 12px;
  color: var(--app-text-secondary, #94a3b8);
}

.prop-hint {
  font-size: 11px;
  line-height: 1.5;
  color: var(--app-text-mute, #64748b);
  word-break: break-all;
}

.prop-error {
  font-size: 11px;
  line-height: 1.5;
  color: #f87171;
}

.prop-flags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding-top: 2px;
}

.prop-subtitle {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-text, #e2e8f0);
  margin-top: 4px;
}

.prop-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 8px;
  border-radius: 8px;
  border: 1px solid var(--app-border, rgba(148, 163, 184, 0.18));
  background: rgba(255, 255, 255, 0.03);
}

.prop-item__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.prop-item__title {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-text, #e2e8f0);
}

.prop-item__ops {
  display: flex;
  align-items: center;
  gap: 4px;
}

.prop-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.prop-list__col {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.prop-list__row {
  display: flex;
  align-items: center;
  gap: 4px;
}

.prop-mini {
  font-size: 11px;
  color: var(--app-text-mute, #64748b);
  white-space: nowrap;
}
</style>