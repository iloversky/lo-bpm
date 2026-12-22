<script setup lang="ts">
import { ref, watch } from 'vue'
import { NInput } from 'naive-ui'
import type { ModdleElement } from '@/utils/bpmn/extension'
import { getEngineAttr, setEngineAttr } from '@/utils/bpmn/extension'
import { validateDueDate } from '@/utils/bpmn/validation'

/** 到期日期组（D-17）：flowable:dueDate */
const props = defineProps<{ bo: ModdleElement }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const value = ref(getEngineAttr(props.bo, 'dueDate'))
const error = ref<string | null>(validateDueDate(value.value))

watch(
  () => props.bo,
  () => {
    value.value = getEngineAttr(props.bo, 'dueDate')
    error.value = validateDueDate(value.value)
  }
)

function onInput(next: string): void {
  value.value = next
  const err = validateDueDate(next)
  error.value = err
  if (!err) {
    setEngineAttr(props.bo, 'dueDate', next.trim())
    emit('change')
  }
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">到期日期（dueDate）</span>
    <n-input
      :value="value"
      size="small"
      placeholder="如 P1D / PT2H / ${dueDate} / 2026-12-31"
      @update:value="onInput"
    />
  </div>
  <div v-if="error" class="prop-error">{{ error }}</div>
  <div v-else class="prop-hint">支持 ISO 时长（P1D、PT2H）、表达式（${dueDate}）或日期字面量（yyyy-MM-dd）。</div>
</template>