<script setup lang="ts">
import { computed } from 'vue'
import { NCheckbox, NInput } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getEngineAttr, setEngineAttr } from '@/utils/bpmn/extension'
import { readDocumentation, writeDocumentation, str } from './propertyUtils'

/** 通用组：id（只读）/ name / documentation / 异步 / 独占（D-11）；流程根元素显示流程名称/描述 */
const props = defineProps<{
  bo: ModdleElement
  moddle?: ModdleLike | null
  showActivityFlags?: boolean
  /** 子流程时展示「事件子流程（triggeredByEvent）」开关（D-27） */
  showEventSubprocessFlag?: boolean
  /** 选中 bpmn:Process 流程根元素：名称/描述绑定模型元信息（流程信息） */
  isProcess?: boolean
  /** 流程名称（模型元信息，非节点 name） */
  processName?: string
  /** 流程描述（模型元信息） */
  processDescription?: string
}>()
const emit = defineEmits<{
  (e: 'change'): void
  (e: 'process-meta-change', payload: { name: string; description: string }): void
}>()

const idText = computed(() => str(props.bo.id))

const name = computed({
  get: () => (props.isProcess ? (props.processName ?? '') : str(props.bo.name)),
  set: (value: string) => {
    if (props.isProcess) {
      emit('process-meta-change', { name: value, description: props.processDescription ?? '' })
      return
    }
    props.bo.name = value
    emit('change')
  }
})

const documentation = computed({
  get: () => (props.isProcess ? (props.processDescription ?? '') : readDocumentation(props.bo)),
  set: (value: string) => {
    if (props.isProcess) {
      emit('process-meta-change', { name: props.processName ?? '', description: value })
      return
    }
    writeDocumentation(props.bo, props.moddle, value)
    emit('change')
  }
})

const isAsync = computed(() => getEngineAttr(props.bo, 'async') === 'true')
function toggleAsync(value: boolean): void {
  setEngineAttr(props.bo, 'async', value ? 'true' : '')
  emit('change')
}

const isExclusive = computed(() => {
  const raw = getEngineAttr(props.bo, 'exclusive')
  return raw === '' ? true : raw !== 'false'
})
function toggleExclusive(value: boolean): void {
  setEngineAttr(props.bo, 'exclusive', value ? '' : 'false')
  emit('change')
}

const isEventSubprocess = computed(() => props.bo.triggeredByEvent === true || props.bo.triggeredByEvent === 'true')
function toggleEventSubprocess(value: boolean): void {
  props.bo.triggeredByEvent = value
  emit('change')
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">{{ props.isProcess ? '流程标识（ID）' : 'ID' }}</span>
    <n-input :value="idText" size="small" disabled />
  </div>
  <div class="prop-row">
    <span class="prop-label">{{ props.isProcess ? '流程名称' : '名称' }}</span>
    <n-input
      v-model:value="name"
      size="small"
      :placeholder="props.isProcess ? '请输入流程名称' : '节点名称'"
      :maxlength="props.isProcess ? 200 : undefined"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">{{ props.isProcess ? '流程描述' : '描述（documentation）' }}</span>
    <n-input
      v-model:value="documentation"
      size="small"
      type="textarea"
      :autosize="{ minRows: 2, maxRows: 6 }"
      :placeholder="props.isProcess ? '选填，请输入流程描述' : '选填'"
      :maxlength="props.isProcess ? 1000 : undefined"
    />
  </div>
  <div v-if="props.showActivityFlags || props.showEventSubprocessFlag" class="prop-flags">
    <template v-if="props.showActivityFlags">
      <n-checkbox :checked="isAsync" size="small" @update:checked="toggleAsync">异步执行（async）</n-checkbox>
      <n-checkbox :checked="isExclusive" size="small" @update:checked="toggleExclusive">独占（exclusive）</n-checkbox>
    </template>
    <n-checkbox
      v-if="props.showEventSubprocessFlag"
      :checked="isEventSubprocess"
      size="small"
      @update:checked="toggleEventSubprocess"
    >
      事件子流程（triggeredByEvent）
    </n-checkbox>
  </div>
</template>