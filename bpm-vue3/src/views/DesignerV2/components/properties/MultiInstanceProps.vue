<script setup lang="ts">
import { ref, watch } from 'vue'
import { NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getEngineAttr, setEngineAttr } from '@/utils/bpmn/extension'
import { bool, createElement, str } from './propertyUtils'

/** 多实例组（D-14）：loopCharacteristics 类型/集合/元素变量/基数/完成条件 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const modeOptions = [
  { label: '无多实例', value: 'none' },
  { label: '并行多实例', value: 'parallel' },
  { label: '顺序多实例', value: 'sequential' }
]

const mode = ref<'none' | 'parallel' | 'sequential'>('none')
const collection = ref('')
const elementVariable = ref('')
const cardinality = ref('')
const completionCondition = ref('')

function bodyOf(expr: unknown): string {
  if (!expr || typeof expr !== 'object') return ''
  const body = (expr as ModdleElement).body
  return str(body)
}

function loadFromBo(): void {
  const mi = props.bo.loopCharacteristics as ModdleElement | undefined
  if (!mi) {
    mode.value = 'none'
    collection.value = ''
    elementVariable.value = ''
    cardinality.value = ''
    completionCondition.value = ''
    return
  }
  mode.value = bool(mi.isSequential) ? 'sequential' : 'parallel'
  collection.value = getEngineAttr(mi, 'collection')
  elementVariable.value = getEngineAttr(mi, 'elementVariable')
  cardinality.value = bodyOf(mi.loopCardinality)
  completionCondition.value = bodyOf(mi.completionCondition)
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commit(): void {
  if (!props.moddle) return
  if (mode.value === 'none') {
    delete props.bo.loopCharacteristics
    emit('change')
    return
  }
  let mi = props.bo.loopCharacteristics as ModdleElement | undefined
  if (!mi) {
    mi = createElement(props.moddle, 'bpmn:MultiInstanceLoopCharacteristics', {
      isSequential: mode.value === 'sequential'
    })
    props.bo.loopCharacteristics = mi
  } else {
    mi.isSequential = mode.value === 'sequential'
  }
  setEngineAttr(mi, 'collection', collection.value.trim())
  setEngineAttr(mi, 'elementVariable', elementVariable.value.trim())
  if (cardinality.value.trim()) {
    mi.loopCardinality = createElement(props.moddle, 'bpmn:FormalExpression', {
      body: cardinality.value.trim()
    })
  } else {
    delete mi.loopCardinality
  }
  if (completionCondition.value.trim()) {
    mi.completionCondition = createElement(props.moddle, 'bpmn:FormalExpression', {
      body: completionCondition.value.trim()
    })
  } else {
    delete mi.completionCondition
  }
  emit('change')
}

function onModeChange(value: string): void {
  mode.value = value as 'none' | 'parallel' | 'sequential'
  commit()
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">多实例类型</span>
    <n-select :value="mode" size="small" :options="modeOptions" @update:value="onModeChange" />
  </div>
  <template v-if="mode !== 'none'">
    <div class="prop-row">
      <span class="prop-label">集合变量（collection）</span>
      <n-input v-model:value="collection" size="small" placeholder="如 ${users}" @update:value="commit" />
    </div>
    <div class="prop-row">
      <span class="prop-label">元素变量（elementVariable）</span>
      <n-input v-model:value="elementVariable" size="small" placeholder="如 user" @update:value="commit" />
    </div>
    <div class="prop-row">
      <span class="prop-label">基数（loopCardinality）</span>
      <n-input v-model:value="cardinality" size="small" placeholder="如 3 或 ${count}（与集合二选一）" @update:value="commit" />
    </div>
    <div class="prop-row">
      <span class="prop-label">完成条件（completionCondition）</span>
      <n-input
        v-model:value="completionCondition"
        size="small"
        type="textarea"
        :autosize="{ minRows: 1, maxRows: 3 }"
        placeholder="如 ${nrOfCompletedInstances >= nrOfInstances}"
        @update:value="commit"
      />
    </div>
  </template>
</template>