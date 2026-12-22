<script setup lang="ts">
import { h, onMounted, ref } from 'vue'
import { NButton, NInput, NSelect, NTag, useMessage } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import TaskListShell from '@/components/task/TaskListShell.vue'
import StartProcModal from '@/components/task/StartProcModal.vue'
import ConfirmOpinionModal from '@/components/task/ConfirmOpinionModal.vue'
import type { StartedItem } from '@/api/types'
import { useTaskStart, type StartProcessPayload } from '@/composables/useTaskStart'
import { useStartedTerminate } from '@/composables/useStartedTerminate'
import { RECALL_CONFIRM_TIP, useStartedRecall } from '@/composables/useStartedRecall'
import { useAuthStore } from '@/stores/auth'
import { showError } from '@/utils/feedback'
import {
  STARTED_STATUS_OPTIONS,
  formatStartedTime,
  isRunningStarted,
  startedStatusLabel,
  useStartedList
} from '@/composables/useStartedList'

/**
 * 我的发起（U-11）：列表来自 GET /api/my/started（后端按当前会话登录人精确过滤），
 * 支持运行状态/业务单号筛选与分页。后续步骤在此页接入启动（U-12）、终止（U-13）、撤回（U-14）。
 */
const message = useMessage()
const authStore = useAuthStore()
const { query, list, total, loading, error, load, search, reset, setPage, setPageSize } =
  useStartedList()

/* ==================== U-12 启动流程 ==================== */

const {
  starting,
  loadingDefs,
  defsError,
  startError,
  processOptions,
  loadProcessDefs,
  start,
  reset: resetStart
} = useTaskStart()

/** 启动弹窗状态 */
const startShow = ref(false)

/** 打开启动流程弹窗：同时加载已部署流程选项（默认 nextUser 预填当前登录人） */
function openStart(): void {
  resetStart()
  startShow.value = true
  void loadProcessDefs()
}

/** 确认启动：成功关闭弹窗、提示并回到第一页刷新（清筛选保证新实例可见）；失败透传中文错误 */
async function handleStartConfirm(payload: StartProcessPayload): Promise<void> {
  const ok = await start(payload)
  if (ok) {
    startShow.value = false
    resetStart()
    message.success('流程启动成功')
    await reset()
  } else {
    showError(message, startError.value || '启动流程失败')
  }
}

/** 取消/关闭启动弹窗 */
function handleStartCancel(): void {
  resetStart()
}

/* ==================== U-13 终止流程 ==================== */

const { terminating, terminateError, terminate, reset: resetTerminate } = useStartedTerminate()

/** 终止弹窗状态 */
const terminateShow = ref(false)
const terminateRow = ref<StartedItem | null>(null)

/** 打开终止确认弹窗（仅运行中实例可操作） */
function openTerminate(row: StartedItem): void {
  terminateRow.value = row
  resetTerminate()
  terminateShow.value = true
}

/** 确认终止：成功关闭、复位、提示并刷新；失败透传中文错误并保留弹窗 */
async function handleTerminateConfirm(opinion: string): Promise<void> {
  if (!terminateRow.value) return
  const ok = await terminate(terminateRow.value, opinion)
  if (ok) {
    terminateShow.value = false
    resetTerminate()
    terminateRow.value = null
    message.success('流程已终止')
    await load()
  } else {
    showError(message, terminateError.value || '终止流程失败')
  }
}

/** 取消/关闭终止弹窗 */
function handleTerminateCancel(): void {
  resetTerminate()
  terminateRow.value = null
}

/* ==================== U-14 撤回流程 ==================== */

const {
  preparing,
  recalling,
  prepareError,
  recallError,
  prepare: prepareRecall,
  recall,
  reset: resetRecall
} = useStartedRecall()

/** 撤回确认弹窗状态 */
const recallShow = ref(false)
const recallRow = ref<StartedItem | null>(null)

/**
 * 打开撤回：先加载审批历史解析目标节点与待办（prepare），成功才弹出确认弹窗；
 * 失败直接提示中文原因（如无待办、已在发起人节点），不打开弹窗。
 */
async function openRecall(row: StartedItem): Promise<void> {
  resetRecall()
  recallRow.value = row
  const ready = await prepareRecall(row)
  if (ready) {
    recallShow.value = true
  } else {
    recallRow.value = null
    showError(message, prepareError.value || '加载审批历史失败，无法撤回')
  }
}

/** 确认撤回：成功关闭、复位、提示并刷新；失败透传中文原因并保留弹窗 */
async function handleRecallConfirm(opinion: string): Promise<void> {
  if (!recallRow.value) return
  const ok = await recall(recallRow.value, opinion)
  if (ok) {
    recallShow.value = false
    resetRecall()
    recallRow.value = null
    message.success('撤回成功')
    await load()
  } else {
    showError(message, recallError.value || '撤回失败')
  }
}

/** 取消/关闭撤回弹窗 */
function handleRecallCancel(): void {
  resetRecall()
  recallRow.value = null
}

/** 列表壳行类型（Record<string, unknown>），渲染时断言为 StartedItem */
type TaskRow = Record<string, unknown>
const itemOf = (row: TaskRow): StartedItem => row as unknown as StartedItem

const columns: DataTableColumns<TaskRow> = [
  { title: '流程名称', key: 'procName', render: (row) => itemOf(row).procName || '-' },
  { title: '业务单号', key: 'busKey', render: (row) => itemOf(row).busKey || '-' },
  { title: '当前节点', key: 'curNode', render: (row) => itemOf(row).curNode || '-' },
  { title: '当前处理人', key: 'currUser', render: (row) => itemOf(row).currUser || '-' },
  {
    title: '状态',
    key: 'runStat',
    render: (row) => {
      const item = itemOf(row)
      return h(
        NTag,
        { size: 'small', type: isRunningStarted(item) ? 'success' : 'default' },
        { default: () => startedStatusLabel(item.runStat) }
      )
    }
  },
  { title: '开始时间', key: 'startTime', render: (row) => formatStartedTime(itemOf(row).startTime) },
  { title: '结束时间', key: 'endTime', render: (row) => formatStartedTime(itemOf(row).endTime) },
  {
    title: '操作',
    key: 'actions',
    render: (row) => {
      const item = itemOf(row)
      if (!isRunningStarted(item)) return '-'
      return h('div', { class: 'started-actions' }, [
        h(
          NButton,
          {
            size: 'small',
            type: 'primary',
            secondary: true,
            disabled: preparing.value || recalling.value,
            onClick: () => void openRecall(item)
          },
          { default: () => '撤回' }
        ),
        h(
          NButton,
          {
            size: 'small',
            type: 'error',
            secondary: true,
            disabled: terminating.value,
            onClick: () => openTerminate(item)
          },
          { default: () => '终止' }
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
    title="我的发起"
    :columns="columns"
    :data="list"
    :loading="loading"
    :error="error"
    :total="total"
    :page="query.pageNo"
    :page-size="query.pageSize"
    :row-key="(row) => itemOf(row).procInstId"
    empty-text="暂无发起的流程"
    @refresh="load"
    @update:page="setPage"
    @update:page-size="setPageSize"
  >
    <template #filters>
      <n-select
        v-model:value="query.status"
        :options="STARTED_STATUS_OPTIONS"
        size="small"
        style="width: 140px"
      />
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

    <template #toolbar>
      <n-button size="small" type="primary" @click="openStart">启动流程</n-button>
    </template>
  </TaskListShell>

  <StartProcModal
    v-model:show="startShow"
    :loading="starting"
    :process-options="processOptions"
    :processes-loading="loadingDefs"
    :processes-error="defsError"
    :default-next-user="authStore.username"
    @confirm="handleStartConfirm"
    @cancel="handleStartCancel"
  />

  <ConfirmOpinionModal
    v-model:show="terminateShow"
    title="终止流程"
    tip="确认终止该流程？终止后流程实例将结束，且无法恢复。"
    opinion-label="终止原因"
    opinion-placeholder="请输入终止原因（必填）"
    :require-opinion="true"
    confirm-text="确认终止"
    confirm-type="error"
    :loading="terminating"
    @confirm="handleTerminateConfirm"
    @cancel="handleTerminateCancel"
  />

  <ConfirmOpinionModal
    v-model:show="recallShow"
    title="撤回流程"
    :tip="RECALL_CONFIRM_TIP"
    opinion-label="撤回说明"
    opinion-placeholder="请输入撤回说明（选填）"
    :require-opinion="false"
    confirm-text="确认撤回"
    confirm-type="primary"
    :loading="recalling"
    @confirm="handleRecallConfirm"
    @cancel="handleRecallCancel"
  />
</template>

<style scoped>
.started-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
</style>
