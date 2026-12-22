<script setup lang="ts">
import { ref, watch } from 'vue'
import { NInput } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { createElement, str } from './propertyUtils'

/** 流转组（D-14）：顺序流条件表达式 conditionExpression */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const condition = ref('')

function loadFromBo(): void {
  const expr = props.bo.conditionExpression as ModdleElement | undefined
  condition.value = expr ? str(expr.body) : ''
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commit(): void {
  if (!props.moddle) return
  const text = condition.value.trim()
  if (!text) {
    delete props.bo.conditionExpression
  } else {
    props.bo.conditionExpression = createElement(props.moddle, 'bpmn:FormalExpression', {
      body: text
    })
  }
  emit('change')
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">条件表达式</span>
    <n-input
      v-model:value="condition"
      size="small"
      type="textarea"
      :autosize="{ minRows: 2, maxRows: 4 }"
      placeholder="如 ${amount > 1000}"
      @update:value="commit"
    />
  </div>
  <div class="prop-hint">留空表示默认流转；条件表达式将写入 bpmn:conditionExpression。</div>
</template>