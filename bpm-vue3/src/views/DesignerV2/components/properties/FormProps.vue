<script setup lang="ts">
import { reactive, watch } from 'vue'
import { NButton, NCheckbox, NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getExtensionElements, replaceExtensionElements } from '@/utils/bpmn/extension'
import { engineTypeName } from '@/utils/bpmn/engine'
import { createElement, str } from './propertyUtils'

/** 表单属性组（D-13）：flowable:formProperty 列表编辑 + enum 枚举值 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

interface FormValueDraft {
  id: string
  name: string
}

interface FormPropertyDraft {
  id: string
  name: string
  type: string
  required: boolean
  readable: boolean
  writable: boolean
  variable: string
  expression: string
  defaultValue: string
  datePattern: string
  values: FormValueDraft[]
}

const propertyTypes = [
  { label: '文本 string', value: 'string' },
  { label: '数字 long', value: 'long' },
  { label: '日期 date', value: 'date' },
  { label: '布尔 boolean', value: 'boolean' },
  { label: '枚举 enum', value: 'enum' }
]

const list = reactive<FormPropertyDraft[]>([])

function toDraft(el: ModdleElement): FormPropertyDraft {
  const rawValues = Array.isArray(el.values) ? (el.values as ModdleElement[]) : []
  return {
    id: str(el.id),
    name: str(el.name),
    type: str(el.type) || 'string',
    required: str(el.required) === 'true',
    readable: el.readable === undefined || str(el.readable) !== 'false',
    writable: el.writable === undefined || str(el.writable) !== 'false',
    variable: str(el.variable),
    expression: str(el.expression),
    defaultValue: str(el.default),
    datePattern: str(el.datePattern),
    values: rawValues.map((v) => ({ id: str(v.id), name: str(v.name) }))
  }
}

function loadFromBo(): void {
  list.splice(0, list.length)
  for (const el of getExtensionElements(props.bo, 'FormProperty')) {
    list.push(toDraft(el))
  }
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commit(): void {
  if (!props.moddle) return
  const propsList = list.map((item) => {
    const entry: Record<string, unknown> = {
      id: item.id,
      name: item.name,
      type: item.type
    }
    if (item.required) entry.required = 'true'
    if (!item.readable) entry.readable = 'false'
    if (!item.writable) entry.writable = 'false'
    if (item.variable.trim()) entry.variable = item.variable.trim()
    if (item.expression.trim()) entry.expression = item.expression.trim()
    if (item.defaultValue.trim()) entry.default = item.defaultValue.trim()
    if (item.type === 'date' && item.datePattern.trim()) entry.datePattern = item.datePattern.trim()
    if (item.type === 'enum') {
      entry.values = item.values
        .filter((v) => v.id.trim() || v.name.trim())
        .map((v) => createElement(props.moddle, engineTypeName('Value'), { id: v.id.trim(), name: v.name.trim() }))
    }
    return entry
  })
  replaceExtensionElements(props.bo, 'FormProperty', propsList, props.moddle)
  emit('change')
}

function addProperty(): void {
  const index = list.length + 1
  list.push({
    id: `fp_${index}`,
    name: '',
    type: 'string',
    required: false,
    readable: true,
    writable: true,
    variable: '',
    expression: '',
    defaultValue: '',
    datePattern: '',
    values: []
  })
  commit()
}

function removeProperty(index: number): void {
  list.splice(index, 1)
  commit()
}

function move(index: number, delta: number): void {
  const target = index + delta
  if (target < 0 || target >= list.length) return
  const [item] = list.splice(index, 1)
  list.splice(target, 0, item)
  commit()
}

function addValue(item: FormPropertyDraft): void {
  item.values.push({ id: `v${item.values.length + 1}`, name: '' })
  commit()
}

function removeValue(item: FormPropertyDraft, index: number): void {
  item.values.splice(index, 1)
  commit()
}
</script>

<template>
  <div v-if="!props.moddle" class="prop-hint">画布尚未就绪</div>
  <template v-else>
    <div v-if="list.length === 0" class="prop-hint">暂无表单属性</div>
    <div v-for="(item, index) in list" :key="index" class="prop-item">
      <div class="prop-item__head">
        <span class="prop-item__title">表单属性 {{ index + 1 }}</span>
        <span class="prop-item__ops">
          <n-button text size="tiny" :disabled="index === 0" @click="move(index, -1)">↑</n-button>
          <n-button text size="tiny" :disabled="index === list.length - 1" @click="move(index, 1)">↓</n-button>
          <n-button text size="tiny" type="error" @click="removeProperty(index)">删除</n-button>
        </span>
      </div>
      <div class="prop-row">
        <span class="prop-label">属性 ID</span>
        <n-input v-model:value="item.id" size="small" placeholder="如 amount" @update:value="commit" />
      </div>
      <div class="prop-row">
        <span class="prop-label">显示名称</span>
        <n-input v-model:value="item.name" size="small" placeholder="如 金额" @update:value="commit" />
      </div>
      <div class="prop-row">
        <span class="prop-label">类型</span>
        <n-select v-model:value="item.type" size="small" :options="propertyTypes" @update:value="commit" />
      </div>
      <div class="prop-row">
        <span class="prop-label">变量名</span>
        <n-input v-model:value="item.variable" size="small" placeholder="选填，提交时写入流程变量名" @update:value="commit" />
      </div>
      <div v-if="item.type === 'date'" class="prop-row">
        <span class="prop-label">日期格式</span>
        <n-input v-model:value="item.datePattern" size="small" placeholder="如 yyyy-MM-dd" @update:value="commit" />
      </div>
      <div class="prop-row">
        <span class="prop-label">默认值</span>
        <n-input v-model:value="item.defaultValue" size="small" placeholder="选填" @update:value="commit" />
      </div>
      <div class="prop-row">
        <span class="prop-label">表达式</span>
        <n-input v-model:value="item.expression" size="small" placeholder="选填，如 ${amount}" @update:value="commit" />
      </div>
      <div v-if="item.type === 'enum'" class="prop-row">
        <span class="prop-label">枚举值</span>
        <div class="prop-list">
          <div v-for="(v, vi) in item.values" :key="vi" class="prop-list__row">
            <n-input v-model:value="v.id" size="small" placeholder="值 ID" @update:value="commit" />
            <n-input v-model:value="v.name" size="small" placeholder="显示名" @update:value="commit" />
            <n-button text size="tiny" type="error" @click="removeValue(item, vi)">删</n-button>
          </div>
          <n-button text size="tiny" type="primary" @click="addValue(item)">+ 添加枚举值</n-button>
        </div>
      </div>
      <div class="prop-flags">
        <n-checkbox v-model:checked="item.required" size="small" @update:checked="commit">必填</n-checkbox>
        <n-checkbox v-model:checked="item.readable" size="small" @update:checked="commit">可读</n-checkbox>
        <n-checkbox v-model:checked="item.writable" size="small" @update:checked="commit">可写</n-checkbox>
      </div>
    </div>
    <n-button size="tiny" type="primary" secondary @click="addProperty">+ 添加表单属性</n-button>
  </template>
</template>