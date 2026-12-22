<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { NButton, NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getEngineAttr, getExtensionElements, replaceExtensionElements, setEngineAttr } from '@/utils/bpmn/extension'
import { engineTypeName } from '@/utils/bpmn/engine'
import { createElement, str } from './propertyUtils'

/** 服务任务组（D-16）：实现方式 + resultVariable + fields */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

interface FieldDraft {
  name: string
  kind: 'stringValue' | 'expression'
  value: string
}

const implOptions = [
  { label: 'Java 类（class）', value: 'class' },
  { label: '表达式（expression）', value: 'expression' },
  { label: '委托表达式（delegateExpression）', value: 'delegateExpression' }
]

const impl = ref<'class' | 'expression' | 'delegateExpression'>('class')
const implValue = ref('')
const resultVariable = ref('')
const fields = reactive<FieldDraft[]>([])

function readFields(): FieldDraft[] {
  return getExtensionElements(props.bo, 'Field').map((f) => {
    if (f.stringValue !== undefined && str(f.stringValue) !== '') {
      return { name: str(f.name), kind: 'stringValue', value: str(f.stringValue) }
    }
    if (f.expression !== undefined && str(f.expression) !== '') {
      return { name: str(f.name), kind: 'expression', value: str(f.expression) }
    }
    if (str(f.string) !== '') return { name: str(f.name), kind: 'stringValue', value: str(f.string) }
    if (str(f.expr) !== '') return { name: str(f.name), kind: 'expression', value: str(f.expr) }
    return { name: str(f.name), kind: 'stringValue', value: '' }
  })
}

function loadFromBo(): void {
  const cls = getEngineAttr(props.bo, 'class')
  const expr = getEngineAttr(props.bo, 'expression')
  const del = getEngineAttr(props.bo, 'delegateExpression')
  if (!cls && expr) {
    impl.value = 'expression'
    implValue.value = expr
  } else if (!cls && del) {
    impl.value = 'delegateExpression'
    implValue.value = del
  } else {
    impl.value = 'class'
    implValue.value = cls
  }
  resultVariable.value = getEngineAttr(props.bo, 'resultVariableName')
  fields.splice(0, fields.length, ...readFields())
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commitImpl(): void {
  setEngineAttr(props.bo, 'class', '')
  setEngineAttr(props.bo, 'expression', '')
  setEngineAttr(props.bo, 'delegateExpression', '')
  const value = implValue.value.trim()
  if (value) {
    setEngineAttr(props.bo, impl.value, value)
  }
  emit('change')
}

function onImplChange(value: string): void {
  impl.value = value as 'class' | 'expression' | 'delegateExpression'
  commitImpl()
}

function commitResultVariable(): void {
  setEngineAttr(props.bo, 'resultVariableName', resultVariable.value.trim())
  emit('change')
}

function commitFields(): void {
  if (!props.moddle) return
  const propsList = fields
    .filter((f) => f.name.trim() || f.value.trim())
    .map((f) =>
      createElement(
        props.moddle,
        engineTypeName('Field'),
        f.kind === 'expression'
          ? { name: f.name.trim(), expression: f.value }
          : { name: f.name.trim(), stringValue: f.value }
      )
    )
  replaceExtensionElements(props.bo, 'Field', propsList, props.moddle)
  emit('change')
}

function addField(): void {
  fields.push({ name: '', kind: 'stringValue', value: '' })
  commitFields()
}

function removeField(index: number): void {
  fields.splice(index, 1)
  commitFields()
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">实现方式</span>
    <n-select :value="impl" size="small" :options="implOptions" @update:value="onImplChange" />
  </div>
  <div class="prop-row">
    <span class="prop-label">实现内容</span>
    <n-input
      v-model:value="implValue"
      size="small"
      :placeholder="impl === 'class' ? 'com.example.MyDelegate' : '${myDelegateBean}'"
      @update:value="commitImpl"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">结果变量（resultVariableName）</span>
    <n-input v-model:value="resultVariable" size="small" placeholder="选填" @update:value="commitResultVariable" />
  </div>
  <div class="prop-row">
    <span class="prop-label">字段（fields）</span>
    <div v-if="!props.moddle" class="prop-hint">画布尚未就绪</div>
    <div v-else class="prop-list">
      <div v-for="(f, index) in fields" :key="index" class="prop-list__col">
        <div class="prop-list__row">
          <n-input v-model:value="f.name" size="small" placeholder="字段名" @update:value="commitFields" />
          <n-select
            v-model:value="f.kind"
            size="small"
            style="width: 110px"
            :options="[
              { label: '字符串', value: 'stringValue' },
              { label: '表达式', value: 'expression' }
            ]"
            @update:value="commitFields"
          />
          <n-button text size="tiny" type="error" @click="removeField(index)">删</n-button>
        </div>
        <n-input v-model:value="f.value" size="small" placeholder="字段值" @update:value="commitFields" />
      </div>
      <n-button text size="tiny" type="primary" @click="addField">+ 添加字段</n-button>
    </div>
  </div>
</template>