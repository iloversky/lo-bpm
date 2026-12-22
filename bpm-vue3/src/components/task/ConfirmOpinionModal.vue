<script setup lang="ts">
import { ref, watch } from 'vue'
import { NAlert, NButton, NInput, NModal, NSpace } from 'naive-ui'

/**
 * 通用「二次确认 + 原因/说明」弹窗（U-13 终止 / U-14 撤回 复用）。
 *
 * <p>标题、说明文案、原因是否必填、确认按钮类型均由页面注入；
 * 确认时 emit `confirm(opinion)`（已 trim），取消 emit `cancel` 并关闭。</p>
 */
const props = withDefaults(
  defineProps<{
    show: boolean
    title: string
    loading?: boolean
    /** 顶部说明文案（如“下一环节已处理时将无法撤回”） */
    tip?: string
    opinionLabel?: string
    opinionPlaceholder?: string
    requireOpinion?: boolean
    confirmText?: string
    confirmType?: 'primary' | 'error'
  }>(),
  {
    loading: false,
    tip: '',
    opinionLabel: '原因',
    opinionPlaceholder: '',
    requireOpinion: false,
    confirmText: '确定',
    confirmType: 'primary'
  }
)

const emit = defineEmits<{
  'update:show': [show: boolean]
  confirm: [opinion: string]
  cancel: []
}>()

const opinion = ref('')
const formError = ref('')

/** 每次打开重置输入与错误 */
watch(
  () => props.show,
  (visible) => {
    if (visible) resetForm()
  }
)

function resetForm(): void {
  opinion.value = ''
  formError.value = ''
}

function close(): void {
  emit('update:show', false)
  emit('cancel')
}

/** 校验必填后 emit 确认 */
function handleConfirm(): void {
  const text = opinion.value.trim()
  if (props.requireOpinion && !text) {
    formError.value = `请填写${props.opinionLabel}`
    return
  }
  formError.value = ''
  emit('confirm', text)
}
</script>

<template>
  <n-modal
    :show="show"
    preset="card"
    :title="title"
    style="width: 520px"
    :mask-closable="false"
    @update:show="(value: boolean) => !value && close()"
  >
    <n-space vertical :size="12">
      <n-alert v-if="tip" type="warning" :bordered="false">{{ tip }}</n-alert>

      <div>
        <label class="field-label">
          {{ opinionLabel }}
          <span v-if="requireOpinion">*</span>
        </label>
        <n-input
          v-model:value="opinion"
          class="opinion-input"
          type="textarea"
          :rows="3"
          :placeholder="opinionPlaceholder"
          @update:value="formError = ''"
        />
      </div>

      <div v-if="formError" class="form-error" role="alert">{{ formError }}</div>
    </n-space>

    <template #footer>
      <n-space justify="end">
        <n-button @click="close">取消</n-button>
        <n-button :type="confirmType" :loading="loading" @click="handleConfirm">
          {{ confirmText }}
        </n-button>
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
</style>
