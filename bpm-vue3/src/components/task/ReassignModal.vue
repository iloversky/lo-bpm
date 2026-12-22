<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { NAlert, NButton, NInput, NModal, NSelect, NSpace, type SelectOption } from 'naive-ui'
import { REASSIGN_MODE_LABELS, reassignHint, type ReassignMode, type ReassignPayload } from '@/composables/useTaskReassign'

/**
 * 加签弹窗（U-07）：分办 / 委派 / 转办 三种方式 + 选人 + 意见。
 *
 * <p>与 ApprovalModal 等宽卡片式弹窗风格一致；方式切换时顶部的口径说明同步变化，
 * 明确「不含多人并行会签」。选人下拉候选由页面注入（来源 /api/my/users）。</p>
 */
const props = withDefaults(
  defineProps<{
    show: boolean
    title?: string
    loading?: boolean
    /** 处理人候选项 */
    userOptions?: SelectOption[]
    /** 处理人候选加载中 */
    usersLoading?: boolean
    /** 处理人候选加载失败提示 */
    usersError?: string | null
    confirmText?: string
  }>(),
  {
    title: '加签',
    loading: false,
    userOptions: () => [],
    usersLoading: false,
    usersError: '',
    confirmText: '确定'
  }
)

const emit = defineEmits<{
  'update:show': [show: boolean]
  confirm: [payload: ReassignPayload]
  cancel: []
}>()

/** 方式下拉选项 */
const MODE_OPTIONS: Array<{ label: string; value: ReassignMode }> = [
  { label: REASSIGN_MODE_LABELS.assign, value: 'assign' },
  { label: REASSIGN_MODE_LABELS.consult, value: 'consult' },
  { label: REASSIGN_MODE_LABELS.taskAssign, value: 'taskAssign' }
]

const mode = ref<ReassignMode>('assign')
const nextUser = ref<string | null>(null)
const opinion = ref('')
const formError = ref('')

/** 当前方式口径说明 */
const hint = computed(() => reassignHint(mode.value))

/** 每次打开重置表单 */
watch(
  () => props.show,
  (visible) => {
    if (visible) resetForm()
  }
)

function resetForm(): void {
  mode.value = 'assign'
  nextUser.value = null
  opinion.value = ''
  formError.value = ''
}

function close(): void {
  emit('update:show', false)
  emit('cancel')
}

/** 校验处理人必填后确认 */
function handleConfirm(): void {
  const user = (nextUser.value ?? '').trim()
  if (!user) {
    formError.value = '请选择处理人'
    return
  }
  formError.value = ''
  emit('confirm', { mode: mode.value, nextUser: user, opinion: opinion.value.trim() })
}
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
      <n-alert type="info" :bordered="false">{{ hint }}</n-alert>

      <div>
        <label class="field-label">加签方式</label>
        <n-select v-model:value="mode" :options="MODE_OPTIONS" placeholder="请选择加签方式" />
      </div>

      <div>
        <label class="field-label">处理人 <span>*</span></label>
        <n-select
          v-model:value="nextUser"
          :options="userOptions"
          :loading="usersLoading"
          :placeholder="usersLoading ? '加载处理人中...' : '请选择处理人'"
          filterable
          clearable
          @update:value="formError = ''"
        />
        <div v-if="usersError" class="field-tip field-tip--error">{{ usersError }}</div>
      </div>

      <div>
        <label class="field-label">加签意见</label>
        <n-input
          v-model:value="opinion"
          type="textarea"
          :rows="3"
          placeholder="请输入加签意见（选填）"
        />
      </div>

      <div v-if="formError" class="form-error" role="alert">{{ formError }}</div>
    </n-space>

    <template #footer>
      <n-space justify="end">
        <n-button @click="close">取消</n-button>
        <n-button type="primary" :loading="loading" @click="handleConfirm">{{ confirmText }}</n-button>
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
.field-tip {
  margin-top: 4px;
  font-size: 12px;
  color: var(--app-text-mute);
}
.field-tip--error {
  color: var(--app-red);
}
.form-error {
  color: var(--app-red);
  font-size: 13px;
}
</style>
