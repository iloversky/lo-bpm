<script setup lang="ts">
import { ref, watch } from 'vue'
import { NAlert, NButton, NInput, NModal, NSelect, NSpace, type SelectOption } from 'naive-ui'
import type { StartProcessPayload } from '@/composables/useTaskStart'

/**
 * 启动流程弹窗（U-12）。
 *
 * <p>选择已部署流程（value 为流程 key）、填写业务单号、动态键值对录入流程变量；
 * 默认预填 nextUser=当前登录人（可修改/删除）。变量名重复或空名本地拦截。</p>
 */
const props = withDefaults(
  defineProps<{
    show: boolean
    title?: string
    loading?: boolean
    /** 可发起流程选项（value=流程 key） */
    processOptions?: SelectOption[]
    processesLoading?: boolean
    /** 流程选项加载失败/为空的提示 */
    processesError?: string | null
    /** 默认 nextUser 值（当前登录人） */
    defaultNextUser?: string
    confirmText?: string
  }>(),
  {
    title: '启动流程',
    loading: false,
    processOptions: () => [],
    processesLoading: false,
    processesError: '',
    defaultNextUser: '',
    confirmText: '启动'
  }
)

type DynamicVariable = { key: string; value: string }

const emit = defineEmits<{
  'update:show': [show: boolean]
  confirm: [payload: StartProcessPayload]
  cancel: []
}>()

/** 流程 key */
const procDefKey = ref<string | null>(null)
/** 业务单号 */
const busKey = ref('')
/** 动态流程变量行（初始即按默认登录人预填，兼容挂载时 show 已为 true 的场景） */
const varRows = ref<DynamicVariable[]>([{ key: 'nextUser', value: props.defaultNextUser ?? '' }])
/** 本地校验错误 */
const formError = ref('')

/** 每次打开重置表单并预填 nextUser */
watch(
  () => props.show,
  (visible) => {
    if (visible) resetForm()
  }
)

function resetForm(): void {
  procDefKey.value = null
  busKey.value = ''
  varRows.value = [{ key: 'nextUser', value: props.defaultNextUser ?? '' }]
  formError.value = ''
}

function close(): void {
  emit('update:show', false)
  emit('cancel')
}

/** 添加一行变量 */
function addVariable(): void {
  varRows.value.push({ key: '', value: '' })
}

/** 删除一行变量 */
function removeVariable(index: number): void {
  varRows.value.splice(index, 1)
  formError.value = ''
}

/** 校验并组装变量对象；失败返回 null */
function collectVariables(): Record<string, string> | null {
  const variables: Record<string, string> = {}
  for (const row of varRows.value) {
    const key = row.key.trim()
    const value = row.value.trim()
    // 整行留空视为未填写，直接跳过
    if (!key && !value) continue
    if (!key) {
      formError.value = '流程变量名不能为空'
      return null
    }
    if (Object.prototype.hasOwnProperty.call(variables, key)) {
      formError.value = `流程变量 ${key} 重复`
      return null
    }
    variables[key] = value
  }
  return variables
}

/** 校验并确认启动 */
function handleConfirm(): void {
  formError.value = ''
  const key = (procDefKey.value ?? '').trim()
  if (!key) {
    formError.value = '请选择流程'
    return
  }
  const bus = busKey.value.trim()
  if (!bus) {
    formError.value = '请填写业务单号'
    return
  }
  const variables = collectVariables()
  if (variables === null) return
  emit('confirm', { procDefKey: key, busKey: bus, variables })
}
</script>

<template>
  <n-modal
    :show="show"
    preset="card"
    :title="title"
    style="width: 600px"
    :mask-closable="false"
    @update:show="(value: boolean) => !value && close()"
  >
    <n-space vertical :size="12">
      <n-alert v-if="processesError" type="warning" :bordered="false">{{ processesError }}</n-alert>

      <div>
        <label class="field-label">流程 <span>*</span></label>
        <n-select
          v-model:value="procDefKey"
          :options="processOptions"
          :loading="processesLoading"
          :placeholder="processesLoading ? '加载已部署流程中...' : '请选择要启动的流程'"
          filterable
          clearable
          @update:value="formError = ''"
        />
      </div>

      <div>
        <label class="field-label">业务单号 <span>*</span></label>
        <n-input
          v-model:value="busKey"
          class="bus-input"
          placeholder="请输入业务单号"
          clearable
          @update:value="formError = ''"
          @keyup.enter="handleConfirm"
        />
      </div>

      <div>
        <div class="variable-header">
          <label class="field-label variable-title">流程变量</label>
          <n-button size="tiny" secondary @click="addVariable">+ 添加变量</n-button>
        </div>
        <n-space vertical :size="8">
          <div v-for="(row, index) in varRows" :key="index" class="variable-row">
            <n-input
              v-model:value="row.key"
              class="var-key"
              placeholder="变量名（如 nextUser）"
              @update:value="formError = ''"
            />
            <n-input
              v-model:value="row.value"
              class="var-value"
              placeholder="变量值"
              @update:value="formError = ''"
            />
            <n-button size="small" quaternary class="var-remove" @click="removeVariable(index)">
              删除
            </n-button>
          </div>
        </n-space>
        <div class="field-tip">默认预填 nextUser=当前登录人（可修改或删除）</div>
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
.variable-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.variable-title {
  margin-bottom: 0;
}
.variable-row {
  display: flex;
  gap: 8px;
  align-items: center;
}
.field-tip {
  margin-top: 6px;
  font-size: 12px;
  color: var(--app-text-mute);
}
.form-error {
  color: var(--app-red);
  font-size: 13px;
}
</style>
