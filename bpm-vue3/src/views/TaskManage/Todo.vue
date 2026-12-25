<script setup lang="ts">
import { h, onMounted, ref } from 'vue'
import { NButton, NInput, useMessage } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import TaskListShell from '@/components/task/TaskListShell.vue'
import ApprovalModal from '@/components/task/ApprovalModal.vue'
import ReassignModal from '@/components/task/ReassignModal.vue'
import TaskDetailDrawer from '@/components/task/TaskDetailDrawer.vue'
import type { ApprovalPayload, TodoItem } from '@/api/types'
import {
  formatAssignee,
  formatTodoTime,
  useTaskTodo
} from '@/composables/useTaskTodo'
import { useTaskSubmit } from '@/composables/useTaskSubmit'
import { NO_PRE_NODE_ERROR, useTaskBack } from '@/composables/useTaskBack'
import { REASSIGN_MODE_LABELS, useTaskReassign, type ReassignPayload } from '@/composables/useTaskReassign'
import { useTaskDetail } from '@/composables/useTaskDetail'
import { showError } from '@/utils/feedback'
import { useAuthStore } from '@/stores/auth'
import { canResolveDelegation, useTaskConsultResolve } from '@/composables/useTaskConsultResolve'

/**
 * 我的待办（U-04）：列表来自 GET /api/v1/flow/tasks，支持业务单号筛选与分页。
 * 操作列：提交（U-05）、回退（U-06）、加签 分办/委派/转办（U-07）、详情与审批历史抽屉（U-08）。
 */
const message = useMessage()
const authStore = useAuthStore()
const {
  resolving: delegationResolving,
  resolveError: delegationError,
  resolve: resolveDelegation,
  reset: resetDelegation
} = useTaskConsultResolve()
const { query, list, total, loading, error, load, search, reset, setPage, setPageSize } =
  useTaskTodo()
const {
  submitting,
  preparing,
  prepareError,
  submitError,
  context,
  prepare,
  submit,
  reset: resetSubmit
} = useTaskSubmit()
const {
  preparing: backPreparing,
  backing,
  prepareError: backPrepareError,
  backError,
  targetNodes: backTargets,
  nodeParticipants: backParticipants,
  fallbackUsers: backFallbackUsers,
  prepare: prepareBack,
  back,
  reset: resetBack
} = useTaskBack()
const {
  reassigning,
  reassignError,
  usersLoading,
  usersError,
  userOptions,
  loadUsers,
  reassign,
  reset: resetReassign
} = useTaskReassign()
const {
  visible: detailVisible,
  historyLoading,
  history: detailHistory,
  fields: detailFields,
  error: detailError,
  historyError,
  traceDisabled,
  traceTip,
  open: openTaskDetail,
  close: closeTaskDetail,
  goTrace
} = useTaskDetail()

/** 列表壳行类型（Record<string, unknown>），渲染时断言为 TodoItem */
type TaskRow = Record<string, unknown>
const itemOf = (row: TaskRow): TodoItem => row as unknown as TodoItem

/** 提交弹窗状态 */
const submitShow = ref(false)
const currentRow = ref<TodoItem | null>(null)

/** 打开提交弹窗：先取详情与下一节点候选 */
async function openSubmit(row: TodoItem): Promise<void> {
  currentRow.value = row
  submitShow.value = true
  await prepare(row)
}

/** 确认提交：成功则关闭弹窗、刷新列表、提示；失败透传中文错误 */
async function handleSubmitConfirm(payload: ApprovalPayload): Promise<void> {
  if (!currentRow.value || !context.value) return
  const ok = await submit(currentRow.value, payload, context.value)
  if (ok) {
    submitShow.value = false
    resetSubmit()
    message.success('提交成功')
    await load()
  } else {
    showError(message, submitError.value || '提交失败')
  }
}

/** 取消/关闭提交弹窗 */
function handleSubmitCancel(): void {
  resetSubmit()
  currentRow.value = null
}

/* ==================== U-06 回退 ==================== */

/** 回退弹窗状态 */
const backShow = ref(false)
const backRow = ref<TodoItem | null>(null)

/** 打开回退弹窗：先拉可取退回节点；无可退节点/失败时直接提示，不打开弹窗 */
async function openBack(row: TodoItem): Promise<void> {
  if (backPreparing.value) return
  backRow.value = row
  const ready = await prepareBack(row)
  if (!ready) {
    showError(message, backPrepareError.value || NO_PRE_NODE_ERROR)
    backRow.value = null
    resetBack()
    return
  }
  backShow.value = true
}

/** 确认回退：成功关闭、刷新并提示；失败展示中文原因 */
async function handleBackConfirm(payload: ApprovalPayload): Promise<void> {
  if (!backRow.value) return
  const ok = await back(backRow.value, payload)
  if (ok) {
    backShow.value = false
    resetBack()
    backRow.value = null
    message.success('回退成功')
    await load()
  } else {
    showError(message, backError.value || '回退失败')
  }
}

/** 取消/关闭回退弹窗 */
function handleBackCancel(): void {
  resetBack()
  backRow.value = null
}

/* ==================== U-07 加签 ==================== */

/** 加签弹窗状态 */
const reassignShow = ref(false)
const reassignRow = ref<TodoItem | null>(null)

/** 打开加签弹窗：同时加载处理人候选 */
function openReassign(row: TodoItem): void {
  reassignRow.value = row
  resetReassign()
  reassignShow.value = true
  void loadUsers()
}

/** 确认加签：按所选方式成功关闭、刷新并提示；失败展示中文原因 */
async function handleReassignConfirm(payload: ReassignPayload): Promise<void> {
  if (!reassignRow.value) return
  const ok = await reassign(reassignRow.value, payload)
  if (ok) {
    reassignShow.value = false
    resetReassign()
    reassignRow.value = null
    message.success(`${REASSIGN_MODE_LABELS[payload.mode]}成功`)
    await load()
  } else {
    showError(message, reassignError.value || '加签失败')
  }
}

/** 取消/关闭加签弹窗 */
function handleReassignCancel(): void {
  resetReassign()
  reassignRow.value = null
}

/* ==================== Q-04 委派完成 ==================== */

const delegationShow = ref(false)
const delegationRow = ref<TodoItem | null>(null)

function openDelegation(row: TodoItem): void {
  resetDelegation()
  delegationRow.value = row
  delegationShow.value = true
}

async function handleDelegationConfirm(payload: ApprovalPayload): Promise<void> {
  if (!delegationRow.value) return
  const ok = await resolveDelegation(delegationRow.value, payload.opinion ?? '')
  if (ok) {
    delegationShow.value = false
    resetDelegation()
    delegationRow.value = null
    message.success('委派已完成')
    await load()
  } else {
    showError(message, delegationError.value || '委派完成失败')
  }
}

function handleDelegationCancel(): void {
  resetDelegation()
  delegationRow.value = null
}

/* ==================== U-08 详情 ==================== */

/** 打开详情抽屉：详情与审批历史并行加载，失败分别提示 */
async function openDetail(row: TodoItem): Promise<void> {
  await openTaskDetail(row)
  if (detailError.value) showError(message, detailError.value)
  if (historyError.value) showError(message, historyError.value)
}

/** 查看流程轨迹：缺少模型信息时只提示不跳转 */
function handleTrace(): void {
  const ok = goTrace()
  if (!ok && detailError.value) showError(message, detailError.value)
}

const columns: DataTableColumns<TaskRow> = [
  { title: '流程名称', key: 'procName', render: (row) => (row.procName as string) || '-' },
  { title: '业务单号', key: 'busKey', render: (row) => (row.busKey as string) || '-' },
  { title: '当前节点', key: 'nodeName', render: (row) => (row.nodeName as string) || '-' },
  {
    title: '提交人/发起人',
    key: 'startUser',
    render: (row) => {
      const item = itemOf(row)
      const start = item.startUser || '-'
      const submit = item.submitUser || '-'
      return start === submit ? start : `${start} / ${submit}`
    }
  },
  { title: '接收时间', key: 'submitTime', render: (row) => formatTodoTime(row.submitTime as string) },
  {
    title: '处理人',
    key: 'assignee',
    render: (row) => formatAssignee(row.assignee as string)
  },
  {
    title: '操作',
    key: 'actions',
    render: (row) => {
      const item = itemOf(row)
      return h('div', { class: 'todo-actions' }, [
        ...(canResolveDelegation(item, authStore.username)
          ? [
              h(
                NButton,
                {
                  size: 'small',
                  type: 'warning',
                  secondary: true,
                  disabled: delegationResolving.value,
                  onClick: () => openDelegation(item)
                },
                { default: () => '委派完成' }
              )
            ]
          : []),
        h(
          NButton,
          {
            size: 'small',
            type: 'primary',
            secondary: true,
            disabled: preparing.value || submitting.value,
            onClick: () => void openSubmit(item)
          },
          { default: () => '提交' }
        ),
        h(
          NButton,
          {
            size: 'small',
            secondary: true,
            disabled: backPreparing.value || backing.value,
            onClick: () => void openBack(item)
          },
          { default: () => '回退' }
        ),
        h(
          NButton,
          {
            size: 'small',
            secondary: true,
            disabled: reassigning.value,
            onClick: () => openReassign(item)
          },
          { default: () => '加签' }
        ),
        h(
          NButton,
          {
            size: 'small',
            quaternary: true,
            onClick: () => void openDetail(item)
          },
          { default: () => '详情' }
        )
      ])
    }
  }
]

/** 首屏加载 */
onMounted(load)
</script>

<template>
  <TaskListShell
    title="我的待办"
    :columns="columns"
    :data="list"
    :loading="loading"
    :error="error"
    :total="total"
    :page="query.pageNo"
    :page-size="query.pageSize"
    :row-key="(row) => itemOf(row).taskId"
    empty-text="暂无待办任务"
    @refresh="load"
    @update:page="setPage"
    @update:page-size="setPageSize"
  >
    <template #filters>
      <n-input
        v-model:value="query.busKey"
        placeholder="业务单号"
        clearable
        size="small"
        style="width: 220px"
        @keyup.enter="search"
      />
      <n-button size="small" type="primary" :loading="loading" @click="search">查询</n-button>
      <n-button size="small" @click="reset">重置</n-button>
    </template>
  </TaskListShell>

  <ApprovalModal
    v-model:show="submitShow"
    title="提交审批"
    confirm-text="提交"
    :loading="submitting"
    :hint="prepareError || ''"
    :preview-nodes="context?.nextNodes || []"
    :node-previews="context?.nextNodePreviews || []"
    :fallback-participants="context?.fallbackUsers || []"
    @confirm="handleSubmitConfirm"
    @cancel="handleSubmitCancel"
  />

  <ApprovalModal
    v-model:show="backShow"
    title="退回任务"
    confirm-text="回退"
    :loading="backing"
    :hint="backPrepareError || ''"
    :target-nodes="backTargets"
    :node-participants="backParticipants"
    :fallback-participants="backFallbackUsers"
    opinion-label="回退原因"
    @confirm="handleBackConfirm"
    @cancel="handleBackCancel"
  />

  <ReassignModal
    v-model:show="reassignShow"
    title="加签"
    confirm-text="确认加签"
    :loading="reassigning"
    :user-options="userOptions"
    :users-loading="usersLoading"
    :users-error="usersError"
    @confirm="handleReassignConfirm"
    @cancel="handleReassignCancel"
  />


  <ApprovalModal
    v-model:show="delegationShow"
    title="委派完成"
    confirm-text="确认完成"
    :loading="delegationResolving"
    :hint="delegationError || ''"
    opinion-label="委派意见"
    :require-opinion="true"
    @confirm="handleDelegationConfirm"
    @cancel="handleDelegationCancel"
  />
  <TaskDetailDrawer
    :show="detailVisible"
    title="流程详情"
    :fields="detailFields"
    :history="detailHistory"
    :history-loading="historyLoading"
    :trace-disabled="traceDisabled"
    :trace-tip="traceTip"
    @update:show="(value: boolean) => !value && closeTaskDetail()"
    @trace="handleTrace"
  />
</template>

<style scoped>
.todo-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
</style>

