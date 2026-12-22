<script setup lang="ts">
import { ref, watch } from 'vue'
import { NCheckbox, NInput, NInputNumber, NSelect } from 'naive-ui'
import type { ModdleElement } from '@/utils/bpmn/extension'
import { getEngineAttr, setEngineAttr } from '@/utils/bpmn/extension'

/**
 * 签批语义（B-03）：同节点去重、相邻重复审批人策略、多实例完成条件、驳回条件、自动通过开关。
 * 属性写入引擎扩展属性，后端 BpmApprovalConfigParser 按同名（忽略命名空间前缀）读取。
 */
const props = defineProps<{ bo: ModdleElement }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const adjacentOptions = [
  { label: '保留（照常审批）keep', value: 'keep' },
  { label: '自动通过 skip', value: 'skip' },
  { label: '合并意见 merge', value: 'merge' }
]

const rejectTypeOptions = [
  { label: '不自动驳回 none', value: 'none' },
  { label: '或签驳回 any', value: 'any' },
  { label: '全部驳回 all', value: 'all' },
  { label: '票数驳回 count:N', value: 'count' },
  { label: '比例驳回 ratio:0.x', value: 'ratio' }
]

const dedupe = ref(true)
const adjacentPolicy = ref('keep')
const rejectType = ref('none')
const rejectCount = ref(1)
const rejectRatio = ref(0.5)
const autoPassEnabled = ref(false)
const maxAutoPassChain = ref(20)
const error = ref<string | null>(null)
let loading = false

function splitRule(raw: string): { type: string; count: number; ratio: number } | null {
  const text = (raw || '').trim().toLowerCase()
  if (!text) return null
  if (text === 'all' || text === 'any' || text === 'none') return { type: text, count: 1, ratio: 0.6 }
  if (text.startsWith('count:')) {
    const n = Number(text.slice(6))
    return Number.isFinite(n) && n > 0 ? { type: 'count', count: n, ratio: 0.6 } : null
  }
  if (text.startsWith('ratio:')) {
    const r = Number(text.slice(6))
    return Number.isFinite(r) && r > 0 && r <= 1 ? { type: 'ratio', count: 1, ratio: r } : null
  }
  return null
}

function encodeRule(type: string, count: number, ratio: number): string | null {
  if (type === 'all' || type === 'any' || type === 'none') return type
  if (type === 'count') {
    if (!Number.isInteger(count) || count <= 0) return null
    return `count:${count}`
  }
  if (type === 'ratio') {
    if (!Number.isFinite(ratio) || ratio <= 0 || ratio > 1) return null
    return `ratio:${ratio}`
  }
  return null
}

function loadFromBo(): void {
  loading = true
  error.value = null
  dedupe.value = getEngineAttr(props.bo, 'approvalDedupe') !== 'false'
  const adjacent = (getEngineAttr(props.bo, 'approvalAdjacentPolicy') || 'keep').toLowerCase()
  adjacentPolicy.value = ['keep', 'skip', 'merge'].includes(adjacent) ? adjacent : 'keep'
  const reject = splitRule(getEngineAttr(props.bo, 'approvalRejectPolicy') || 'none')
  if (reject) {
    rejectType.value = reject.type
    rejectCount.value = reject.count
    rejectRatio.value = reject.ratio
  } else {
    rejectType.value = 'none'
  }
  autoPassEnabled.value = getEngineAttr(props.bo, 'approvalAutoPassEnabled') === 'true'
  const chain = Number(getEngineAttr(props.bo, 'approvalMaxAutoPassChain') || '20')
  maxAutoPassChain.value = Number.isFinite(chain) && chain > 0 ? chain : 20
  loading = false
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commit(): void {
  if (loading) return
  const reject = encodeRule(rejectType.value, rejectCount.value, rejectRatio.value)
  if (!reject) {
    error.value = rejectType.value === 'count' ? '驳回票数必须为正整数' : '驳回比例必须为 (0,1] 小数'
    return
  }
  if (!Number.isInteger(maxAutoPassChain.value) || maxAutoPassChain.value <= 0 || maxAutoPassChain.value > 200) {
    error.value = '自动通过环路保护上限须为 1~200 的整数'
    return
  }
  error.value = null
  setEngineAttr(props.bo, 'approvalDedupe', dedupe.value ? 'true' : 'false')
  setEngineAttr(props.bo, 'approvalAdjacentPolicy', adjacentPolicy.value)
  // 多实例完成条件以 BPMN 标准 loopCharacteristics.completionCondition 为唯一入口；
  // 保存签批语义时清理历史上写入的 approvalCompletionCondition，避免两份配置冲突。
  setEngineAttr(props.bo, 'approvalCompletionCondition', null)
  setEngineAttr(props.bo, 'approvalRejectPolicy', reject)
  setEngineAttr(props.bo, 'approvalAutoPassEnabled', autoPassEnabled.value ? 'true' : 'false')
  setEngineAttr(props.bo, 'approvalMaxAutoPassChain', String(maxAutoPassChain.value))
  emit('change')
}

function onToggle(fn: () => void): void {
  fn()
  commit()
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">相邻重复审批人策略</span>
    <n-select
      v-model:value="adjacentPolicy"
      size="small"
      :options="adjacentOptions"
      @update:value="commit"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">同节点重复人员去重</span>
    <n-checkbox :checked="dedupe" @update:checked="(v: boolean) => onToggle(() => { dedupe = v })">
      按 userId 去重（保留首次顺序）
    </n-checkbox>
  </div>
  <div class="prop-row">
    <span class="prop-label">驳回条件（默认不自动终止）</span>
    <n-select
      v-model:value="rejectType"
      size="small"
      :options="rejectTypeOptions"
      @update:value="commit"
    />
  </div>
  <div v-if="rejectType === 'count'" class="prop-row">
    <span class="prop-label">驳回票数（N）</span>
    <n-input-number v-model:value="rejectCount" size="small" :min="1" :step="1" @update:value="commit" />
  </div>
  <div v-if="rejectType === 'ratio'" class="prop-row">
    <span class="prop-label">驳回比例（0~1）</span>
    <n-input-number v-model:value="rejectRatio" size="small" :min="0.01" :max="1" :step="0.1" @update:value="commit" />
  </div>
  <div class="prop-row">
    <span class="prop-label">自动通过开关</span>
    <n-checkbox :checked="autoPassEnabled" @update:checked="(v: boolean) => onToggle(() => { autoPassEnabled = v })">
      允许重复审批人 / 空审批人自动通过（写系统意见与审计）
    </n-checkbox>
  </div>
  <div class="prop-row">
    <span class="prop-label">自动通过环路保护上限</span>
    <n-input
      :value="String(maxAutoPassChain)"
      size="small"
      placeholder="默认 20"
      @update:value="(v: string) => { maxAutoPassChain = Number(v); commit() }"
    />
  </div>
  <div v-if="error" class="prop-error">{{ error }}</div>
</template>
