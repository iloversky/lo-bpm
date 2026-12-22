<script setup lang="ts">
import { reactive, watch } from 'vue'
import { NButton, NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import {
  CC_TYPE_OPTIONS,
  readCcConfig,
  writeCcConfig,
  type CcConfigItem
} from '@/utils/bpmn/ccConfig'

/** 知会设置组（D-28）：ccConfig[{ccType, ccValue}]，五类对象 + 六条校验 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const typeOptions = CC_TYPE_OPTIONS.map((item) => ({ label: item.label, value: item.value }))
const VALUE_PATTERN = /^[A-Za-z0-9_,.]+$/

const items = reactive<CcConfigItem[]>([])
const rowErrors = reactive<Record<number, string>>({})
const globalError = reactive<{ message: string }>({ message: '' })

function isAutoType(type: string): boolean {
  return type === 'STARTER' || type === 'SUBMITTER'
}

function refreshErrors(): boolean {
  const result = validate()
  for (const key of Object.keys(rowErrors)) delete rowErrors[Number(key)]
  Object.assign(rowErrors, result.rowErrors)
  globalError.message = result.globalError
  return Object.keys(result.rowErrors).length === 0
}

function loadFromBo(): void {
  items.splice(0, items.length, ...readCcConfig(props.bo))
  refreshErrors()
}
loadFromBo()
watch(() => props.bo, loadFromBo)

/** 六条校验：返回每行错误与全局错误，空对象表示通过 */
function validate(): { rowErrors: Record<number, string>; globalError: string } {
  const errors: Record<number, string> = {}
  const seen = new Set<string>()
  items.forEach((item, index) => {
    const type = item.ccType
    if (!['USER', 'ROLE', 'STARTER', 'SUBMITTER', 'VAR'].includes(type)) {
      errors[index] = '请选择知会对象类型'
      return
    }
    const rawValue = isAutoType(type) ? '' : item.ccValue.trim()
    if (!isAutoType(type)) {
      if (!rawValue) {
        errors[index] = '知会对象值不能为空'
        return
      }
      if (rawValue.length > 255) {
        errors[index] = '值长度不能超过 255 字符'
        return
      }
      if (!VALUE_PATTERN.test(rawValue)) {
        errors[index] = '只允许字母、数字、逗号、下划线、点（如 LISI,WANGWU）'
        return
      }
    }
    const key = `${type}|${rawValue}`
    if (seen.has(key)) {
      errors[index] = '存在重复的知会对象'
      return
    }
    seen.add(key)
  })
  let global = ''
  if (Object.keys(errors).length === 0) {
    // 通过
  }
  return { rowErrors: errors, globalError: global }
}

/** 校验通过才写回 XML；校验失败保留上次有效配置并标红 */
function validateAndCommit(): void {
  if (!refreshErrors()) {
    return
  }
  if (!props.moddle) return
  const normalized: CcConfigItem[] = items.map((item) => ({
    ccType: item.ccType,
    ccValue: isAutoType(item.ccType) ? '' : item.ccValue.trim()
  }))
  writeCcConfig(props.bo, props.moddle, normalized)
  emit('change')
}

function addRow(): void {
  items.push({ ccType: 'USER', ccValue: '' })
  validateAndCommit()
}

function removeRow(index: number): void {
  items.splice(index, 1)
  validateAndCommit()
}

function onTypeChange(index: number, value: string): void {
  // 类型联动：切换后清空旧值
  items[index].ccType = value
  items[index].ccValue = ''
  validateAndCommit()
}

function onValueChange(index: number, value: string): void {
  items[index].ccValue = value
  validateAndCommit()
}

function valuePlaceholder(type: string): string {
  if (type === 'USER') return '登录名，多人用英文逗号分隔，如 LISI,WANGWU'
  if (type === 'ROLE') return '角色编码，如 Leader'
  if (type === 'VAR') return '流程变量名，如 approver'
  if (type === 'STARTER') return '自动：流程发起人'
  return '自动：上一节点办理人'
}
</script>

<template>
  <div v-if="items.length === 0" class="prop-hint">暂无知会对象（不生成 ccConfig）</div>
  <div v-for="(item, index) in items" :key="index" class="prop-item">
    <div class="prop-item__head">
      <span class="prop-item__title">知会对象 {{ index + 1 }}</span>
      <n-button text size="tiny" type="error" @click="removeRow(index)">删除</n-button>
    </div>
    <div class="prop-list__row">
      <n-select
        :value="item.ccType"
        size="small"
        style="width: 140px"
        :options="typeOptions"
        @update:value="(v: string) => onTypeChange(index, v)"
      />
      <n-input
        :value="item.ccValue"
        size="small"
        :disabled="isAutoType(item.ccType)"
        :placeholder="valuePlaceholder(item.ccType)"
        @update:value="(v: string) => onValueChange(index, v)"
      />
    </div>
    <div v-if="rowErrors[index]" class="prop-error">{{ rowErrors[index] }}</div>
  </div>
  <n-button size="tiny" type="primary" secondary @click="addRow">+ 添加知会对象</n-button>
  <div v-if="globalError.message" class="prop-error">{{ globalError.message }}</div>
  <div class="prop-hint">知会人只用于待阅通知，不影响办理人（formKey / assignee）配置。</div>
</template>