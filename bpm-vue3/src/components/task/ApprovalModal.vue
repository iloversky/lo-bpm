<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  NAlert,
  NButton,
  NInput,
  NModal,
  NSelect,
  NSpace,
  NTag,
  type SelectOption
} from 'naive-ui'
import type { ApprovalPayload, NextNodeAssignment } from '@/api/types'
import type { NextNodePreview } from '@/composables/useTaskSubmit'
import { listUsers } from '@/api/task'
import { usersToOptions } from '@/utils/participants'

/**
 * 审批操作通用弹窗（U-03）。
 *
 * <p>统一封装「审批意见 + 下一步处理人/目标节点选择 + 表单校验 + 二次确认」，
 * 提交/回退/终止/加签（分办·委派·转办）/撤回等审批类操作复用，避免每个页面各写弹窗。
 * 具体选项由页面组装后通过 props 注入；提交时 emit `confirm` 携带 {@link ApprovalPayload}。</p>
 */
const props = withDefaults(
  defineProps<{
    show: boolean
    title: string
    loading?: boolean
    /** 操作说明文案（如「当前为分办，不含多人并行会签」） */
    hint?: string
    opinionLabel?: string
    /** 意见是否必填，默认必填 */
    requireOpinion?: boolean
    /** 直接指定的下一步处理人候选（不随目标节点联动；非空时展示下拉） */
    nextUsers?: SelectOption[]
    /** 目标节点 → 该节点参与人；提供时处理人下拉按所选目标节点联动 */
    nodeParticipants?: Record<string, SelectOption[]>
    /** 目标节点未取到参与人时的兜底参与人（系统前 10 个用户） */
    fallbackParticipants?: SelectOption[]
    /** 目标节点候选；非空时展示下拉（回退选节点） */
    targetNodes?: SelectOption[]
    /** 下一节点预览（只读展示，兼容旧提交/回退场景） */
    previewNodes?: SelectOption[]
    /** 提交场景：下一节点及按节点选人（multi=true 时多选；并行分支逐节点展示） */
    nodePreviews?: NextNodePreview[]
    /** 结束节点（流程结束）的 nodeId：选中后无需处理人，隐藏处理人下拉且不携带 nextUser */
    endNodeIds?: string[]
    /**
     * 目标节点是否必选（提交场景为 true）：打开/候选到达时默认选中第一个，
     * 不可清空，未选时本地拦截；回退保持原有“手动选择、可清空”行为（默认 false）
     */
    targetNodeRequired?: boolean
    confirmText?: string
  }>(),
  {
    loading: false,
    hint: '',
    opinionLabel: '审批意见',
    requireOpinion: true,
    nextUsers: () => [],
    /** 未传（undefined）表示按直接 nextUsers 展示；传对象则按目标节点联动 */
    nodeParticipants: undefined,
    targetNodes: () => [],
    previewNodes: () => [],
    nodePreviews: () => [],
    endNodeIds: () => [],
    targetNodeRequired: false,
    fallbackParticipants: () => [],
    confirmText: '确定'
  }
)

const emit = defineEmits<{
  'update:show': [show: boolean]
  confirm: [payload: ApprovalPayload]
  cancel: []
}>()

/** 表单态 */
const opinion = ref('')
const nextUser = ref<string | null>(null)
const targetNodeId = ref<string | null>(
  props.targetNodeRequired ? firstTargetNodeValue() : null
)
/** 本地校验错误（不替代请求层统一提示，仅拦表单必填） */
const formError = ref('')
/** 二次确认步骤：false=填表，true=确认提交 */
const confirming = ref(false)

/** 下一节点处理人选择：nodeId -> usernames[]（单选节点也存数组，最多 1 项） */
const nodeUserValues = ref<Record<string, string[]>>({})
/** 远程搜索得到的全量系统用户选项（username -> option） */
const knownUserOptions = ref<Record<string, SelectOption>>({})
const userSearchLoading = ref(false)
let userSearchTimer: ReturnType<typeof setTimeout> | undefined

/** 所选目标节点是否为结束节点（流程结束，无需处理人） */
const isEndTarget = computed<boolean>(() => {
  if (targetNodeId.value === null) return false
  return props.endNodeIds.includes(String(targetNodeId.value))
})

/**
 * 当前生效的处理人候选：提供 nodeParticipants 时按所选目标节点取该节点参与人，
 * 该节点为空则用 fallbackParticipants（系统前 10 个用户）；未选目标节点前不展示；
 * 目标节点为结束（流程结束）时不展示任何处理人。
 */
const effectiveNextUsers = computed<SelectOption[]>(() => {
  if (isEndTarget.value) return []
  if (props.targetNodes.length > 0 && !targetNodeId.value) return []
  if (props.nodeParticipants) {
    const key = targetNodeId.value === null ? '' : String(targetNodeId.value)
    const byNode = key ? props.nodeParticipants[key] ?? [] : []
    if (byNode.length > 0) return byNode
    return props.fallbackParticipants ?? []
  }
  return props.nextUsers.length > 0 ? props.nextUsers : (props.fallbackParticipants ?? [])
})

/** 参与人选项的第一个 value；空选项或空值返回 null */
function firstOptionValue(options: SelectOption[]): string | null {
  const value = options[0]?.value
  if (value === undefined || value === null || String(value).trim() === '') return null
  return String(value)
}

function addUserOption(map: Map<string, SelectOption>, option: SelectOption | null | undefined): void {
  if (!option || option.value === undefined || option.value === null) return
  const value = String(option.value).trim()
  if (!value) return
  const label = String(option.label ?? value).trim() || value
  const prev = map.get(value)
  if (!prev || ((prev.label === value || !prev.label) && label !== value)) {
    map.set(value, { label, value })
  }
}

/** 注册一批已知用户（节点默认参与人、兜底用户、远程搜索结果），保留更完整的姓名 label */
function registerUserOptions(options: SelectOption[]): void {
  const next: Record<string, SelectOption> = { ...knownUserOptions.value }
  let changed = false
  for (const option of options) {
    if (!option || option.value === undefined || option.value === null) continue
    const value = String(option.value).trim()
    if (!value) continue
    const label = String(option.label ?? value).trim() || value
    const prev = next[value]
    if (!prev || ((prev.label === value || !prev.label) && label !== value)) {
      next[value] = { label, value }
      changed = true
    }
  }
  if (changed) knownUserOptions.value = next
}

function registerPreviewParticipants(): void {
  const options: SelectOption[] = []
  for (const node of props.nodePreviews) options.push(...(node.participants ?? []))
  options.push(...(props.fallbackParticipants ?? []))
  registerUserOptions(options)
}

/** 某节点下拉选项：节点默认参与人 + 兜底用户 + 已搜索到的全量用户（去重） */
function optionsForNode(node: NextNodePreview): SelectOption[] {
  const map = new Map<string, SelectOption>()
  for (const option of node.participants ?? []) addUserOption(map, option)
  for (const option of props.fallbackParticipants ?? []) addUserOption(map, option)
  for (const option of Object.values(knownUserOptions.value)) addUserOption(map, option)
  return Array.from(map.values())
}

/**
 * 初始化/补齐下一节点默认处理人：
 * 单选默认取第一个候选；多实例默认选中节点配置解析出的全部候选（无候选时留空让用户搜索选择）。
 */
function initNodeSelections(force = false): void {
  registerPreviewParticipants()
  const next: Record<string, string[]> = force ? {} : { ...nodeUserValues.value }
  for (const node of props.nodePreviews) {
    if (node.isEnd) continue
    const options = node.participants.length > 0 ? node.participants : (props.fallbackParticipants ?? [])
    const values = options
      .map((opt) => (opt.value === undefined || opt.value === null ? '' : String(opt.value).trim()))
      .filter(Boolean)
    const current = next[node.nodeId]
    const initialized = Object.prototype.hasOwnProperty.call(next, node.nodeId)
    if (!force && initialized) {
      // 单选节点候选异步到达时补齐默认第一人；多实例无配置候选时保留用户手选
      if (!(current.length === 0 && values.length > 0 && !node.multi)) continue
    }
    if (node.multi) {
      next[node.nodeId] = node.participants.length > 0 ? values : []
    } else {
      next[node.nodeId] = values.slice(0, 1)
    }
  }
  nodeUserValues.value = next
}

function setNodeUsers(nodeId: string, value: unknown): void {
  const users = Array.isArray(value)
    ? value.map((item) => String(item).trim()).filter(Boolean)
    : value === null || value === undefined || String(value).trim() === ''
      ? []
      : [String(value).trim()]
  nodeUserValues.value = { ...nodeUserValues.value, [nodeId]: Array.from(new Set(users)) }
}

function singleValue(nodeId: string): string | null {
  return nodeUserValues.value[nodeId]?.[0] ?? null
}

function setSingleNodeUser(nodeId: string, value: unknown): void {
  nodeUserValues.value = {
    ...nodeUserValues.value,
    [nodeId]: value === null || value === undefined || String(value).trim() === '' ? [] : [String(value).trim()]
  }
}

function selectedUserLabels(node: NextNodePreview): string {
  const labels = new Map(optionsForNode(node).map((opt) => [String(opt.value), String(opt.label)]))
  return (nodeUserValues.value[node.nodeId] ?? []).map((user) => labels.get(user) || user).join('、')
}

/** 二次确认页节点处理人摘要 */
const selectedNodeSummaries = computed(() =>
  props.nodePreviews
    .filter((node) => !node.isEnd && (nodeUserValues.value[node.nodeId] ?? []).length > 0)
    .map((node) => ({ label: node.label, people: selectedUserLabels(node) }))
)

/** 搜索全量系统用户（防抖 250ms，最多展示前 100 条匹配；允许超出节点默认候选范围） */
function handleUserSearch(query: string): void {
  if (userSearchTimer) clearTimeout(userSearchTimer)
  userSearchTimer = setTimeout(async () => {
    userSearchLoading.value = true
    try {
      const result = await listUsers((query || '').trim() || undefined)
      if (result.ok && Array.isArray(result.data)) {
        registerUserOptions(usersToOptions(result.data, 100))
      }
    } catch {
      // 搜索失败不打断当前已选值与已加载选项
    } finally {
      userSearchLoading.value = false
    }
  }, 250)
}

function validateNodeSelections(): string {
  for (const node of props.nodePreviews) {
    if (node.isEnd) continue
    const selected = nodeUserValues.value[node.nodeId] ?? []
    if (selected.length === 0) {
      return node.multi
        ? `请为节点「${node.label}」至少选择一名处理人`
        : `请为节点「${node.label}」选择处理人`
    }
    if (node.multi) {
      const card = (node.cardinality ?? '').trim()
      if (/^\d+$/.test(card) && selected.length !== Number(card)) {
        return `节点「${node.label}」需要选择 ${card} 名处理人`
      }
    } else if (selected.length !== 1) {
      return `节点「${node.label}」只能选择一名处理人`
    }
  }
  return ''
}

/** 有候选时默认选中第一个处理人；选项异步到达或当前选中失效时补齐 */
watch(
  effectiveNextUsers,
  (options) => {
    if (!props.show) return
    const current = nextUser.value
    if (current && options.some((opt) => String(opt.value) === current)) return
    nextUser.value = firstOptionValue(options)
  },
  { immediate: true }
)

/** 目标节点切换：处理人候选联动重置为所选节点的第一个参与人 */
watch(targetNodeId, () => {
  if (!props.show) return
  nextUser.value = firstOptionValue(effectiveNextUsers.value)
})

const CONFIRM_HINT = '确认执行该操作？提交后将无法在当前环节修改。'

/** 每次打开重置表单，避免上一次残留（immediate 兼容初始 show=true 的挂载） */
watch(
  () => props.show,
  (visible) => {
    if (visible) resetForm()
  },
  { immediate: true }
)

/** 必选模式下默认选中第一个目标节点；候选异步到达或行切换时补齐有效选中 */
watch(
  () => props.targetNodes,
  (nodes) => {
    if (!props.show || !props.targetNodeRequired) return
    const current = targetNodeId.value
    const exists = !!current && nodes.some((opt) => String(opt.value) === current)
    if (!exists) targetNodeId.value = firstTargetNodeValue()
  }
)

/** 必选模式下第一个目标节点的 value；非必选或无候选时返回 null */
function firstTargetNodeValue(): string | null {
  if (!props.targetNodeRequired) return null
  const first = props.targetNodes[0]
  const value = first?.value
  if (value === undefined || value === null || String(value).trim() === '') return null
  return String(value)
}

/** 下一节点/兜底候选异步到达时补齐默认处理人，不覆盖用户已手动修改的选择 */
watch(
  () => [props.nodePreviews, props.fallbackParticipants],
  () => {
    if (!props.show) return
    initNodeSelections(false)
  },
  { deep: true }
)

function resetForm(): void {
  opinion.value = ''
  targetNodeId.value = firstTargetNodeValue()
  nextUser.value = firstOptionValue(effectiveNextUsers.value)
  formError.value = ''
  confirming.value = false
  nodeUserValues.value = {}
  if (props.nodePreviews.length > 0 || props.fallbackParticipants.length > 0) {
    initNodeSelections(true)
  }
}

function close(): void {
  emit('update:show', false)
  emit('cancel')
}

/** 第一步：校验后进入二次确认；校验失败仅本地提示 */
function handlePrimary(): void {
  if (props.requireOpinion && !opinion.value.trim()) {
    formError.value = `请填写${props.opinionLabel}`
    return
  }
  if (props.targetNodeRequired && props.targetNodes.length > 0 && !targetNodeId.value) {
    formError.value = '请选择目标节点'
    return
  }
  if (props.nodePreviews.length > 0) {
    const nodeError = validateNodeSelections()
    if (nodeError) {
      formError.value = nodeError
      return
    }
  }
  formError.value = ''
  confirming.value = true
}

/** 第二步：二次确认后提交载荷 */
function handleConfirm(): void {
  const payload: ApprovalPayload = { opinion: opinion.value.trim() }
  if (props.nodePreviews.length > 0) {
    const assignments: NextNodeAssignment[] = []
    for (const node of props.nodePreviews) {
      if (node.isEnd) continue
      const users = nodeUserValues.value[node.nodeId] ?? []
      if (users.length > 0) assignments.push({ nodeId: node.nodeId, users: [...users] })
    }
    if (assignments.length > 0) payload.nextAssignments = assignments
  } else {
    const options = effectiveNextUsers.value
    if (nextUser.value && options.some((opt) => String(opt.value) === nextUser.value)) {
      payload.nextUser = nextUser.value
    }
    if (props.targetNodes.length > 0 && targetNodeId.value) payload.targetNodeId = targetNodeId.value
  }
  emit('confirm', payload)
}

defineExpose({ resetForm })
</script>

<template>
  <n-modal
    :show="show"
    preset="card"
    :title="title"
    style="width: 560px"
    :mask-closable="false"
    @update:show="(value: boolean) => !value && close()"
  >
    <n-space vertical :size="12">
      <n-alert v-if="hint" type="info" :bordered="false">{{ hint }}</n-alert>

      <template v-if="!confirming">
        <div>
          <label class="field-label">{{ opinionLabel }}<span v-if="requireOpinion"> *</span></label>
          <n-input
            v-model:value="opinion"
            type="textarea"
            :rows="3"
            :placeholder="`请输入${opinionLabel}`"
            @update:value="formError = ''"
          />
        </div>

        <div v-if="nodePreviews.length > 0">
          <label class="field-label">下一节点及处理人</label>
          <div class="node-preview-list">
            <div v-for="node in nodePreviews" :key="node.nodeId" class="node-preview-item">
              <div class="node-preview-head">
                <span class="node-preview-name">{{ node.label }}</span>
                <n-tag v-if="node.parallel" size="small" type="warning" :bordered="false">并行分支</n-tag>
                <n-tag v-if="node.multi" size="small" type="info" :bordered="false">
                  {{ node.multiInstanceType === 'sequential' ? '顺序多实例' : '并行多实例' }}
                </n-tag>
              </div>
              <div v-if="!node.isEnd" class="node-preview-select">
                <n-select
                  v-if="node.multi"
                  :value="nodeUserValues[node.nodeId] || []"
                  :options="optionsForNode(node)"
                  multiple
                  filterable
                  remote
                  clearable
                  :loading="userSearchLoading"
                  placeholder="请选择处理人（可多选，支持搜索）"
                  @update:value="(value) => setNodeUsers(node.nodeId, value)"
                  @search="handleUserSearch"
                />
                <n-select
                  v-else
                  :value="singleValue(node.nodeId)"
                  :options="optionsForNode(node)"
                  filterable
                  remote
                  clearable
                  :loading="userSearchLoading"
                  placeholder="请选择处理人（支持搜索）"
                  @update:value="(value) => setSingleNodeUser(node.nodeId, value)"
                  @search="handleUserSearch"
                />
              </div>
              <div v-else class="node-end-tip">流程到此结束，无需选择处理人</div>
            </div>
            <span class="preview-tip">
              提交后由流程引擎按流程定义自动流转；并行分支可分别为各节点选择处理人，多实例节点可多选处理人。
            </span>
          </div>
        </div>

        <div v-else-if="previewNodes.length > 0">
          <label class="field-label">下一节点预览</label>
          <div class="preview-nodes">
            <n-tag
              v-for="node in previewNodes"
              :key="String(node.value)"
              size="small"
              type="info"
              :bordered="false"
            >
              {{ node.label }}
            </n-tag>
            <span class="preview-tip">提交后由流程引擎按流程定义自动流转，条件分支与并行分支自动判断。</span>
          </div>
        </div>

        <div v-if="targetNodes.length > 0">
          <label class="field-label">目标节点<span v-if="targetNodeRequired"> *</span></label>
          <n-select
            v-model:value="targetNodeId"
            :options="targetNodes"
            placeholder="请选择目标节点"
            :clearable="!targetNodeRequired"
          />
        </div>

        <div v-if="nodePreviews.length === 0 && effectiveNextUsers.length > 0">
          <label class="field-label">下一步处理人</label>
          <n-select
            v-model:value="nextUser"
            :options="effectiveNextUsers"
            placeholder="请选择处理人"
            clearable
          />
        </div>

        <div v-if="formError" class="form-error" role="alert">{{ formError }}</div>
      </template>

      <template v-else>
        <p class="confirm-hint">{{ CONFIRM_HINT }}</p>
        <p v-if="opinion" class="confirm-opinion">{{ opinionLabel }}：{{ opinion }}</p>
        <div v-if="selectedNodeSummaries.length > 0" class="confirm-assignments">
          <p v-for="item in selectedNodeSummaries" :key="item.label" class="confirm-assign-item">
            {{ item.label }}：{{ item.people }}
          </p>
        </div>
      </template>
    </n-space>

    <template #footer>
      <n-space justify="end">
        <n-button v-if="confirming" @click="confirming = false">返回修改</n-button>
        <n-button v-else @click="close">取消</n-button>
        <n-button
          v-if="confirming"
          type="primary"
          :loading="loading"
          @click="handleConfirm"
        >
          确认执行
        </n-button>
        <n-button v-else type="primary" @click="handlePrimary">{{ confirmText }}</n-button>
      </n-space>
    </template>
  </n-modal>
</template>

<style scoped>
.field-label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
}
.field-label span {
  color: var(--app-red);
}
.form-error {
  color: var(--app-red);
  font-size: 13px;
}
.confirm-hint {
  font-weight: 600;
}
.confirm-opinion {
  color: var(--app-text-sub);
  word-break: break-all;
}
.preview-nodes {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.node-preview-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.node-preview-item {
  padding: 10px 12px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
  background: var(--app-item);
}
.node-preview-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
}
.node-preview-name {
  font-weight: 600;
}
.node-preview-select {
  width: 100%;
}
.node-end-tip {
  color: var(--app-text-sub);
  font-size: 12px;
}
.confirm-assignments {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.confirm-assign-item {
  color: var(--app-text-sub);
  font-size: 13px;
  word-break: break-all;
}
.preview-tip {
  color: var(--app-text-sub);
  font-size: 12px;
}
</style>
