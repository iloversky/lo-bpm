<script setup lang="ts">
import { h, onMounted, ref } from 'vue'
import { NButton, NInput, NSelect, NTag, useMessage } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import TaskListShell from '@/components/task/TaskListShell.vue'
import TaskDetailDrawer from '@/components/task/TaskDetailDrawer.vue'
import ConfirmOpinionModal from '@/components/task/ConfirmOpinionModal.vue'
import type { ApprovedItem } from '@/api/types'
import { useTaskDetail } from '@/composables/useTaskDetail'
import { DONE_RECALL_CONFIRM_TIP, useDoneRecall } from '@/composables/useDoneRecall'
import {
  DONE_STATUS_OPTIONS,
  doneStatusLabel,
  formatDoneTime,
  isRunningDone,
  useDoneList
} from '@/composables/useDoneList'
import { showError } from '@/utils/feedback'

/**
 * 我的已办（U-09）：列表来自 GET /api/my/approved（服务端按会话登录人过滤，
 * 排除发起时的提交工单节点），支持运行状态/业务单号筛选与分页；详情复用 U-08 抽屉。
 */
const message = useMessage()
const { query, list, total, loading, error, load, search, reset, setPage, setPageSize } = useDoneList()

const {
  visible: detailVisible,
  historyLoading: detailHistoryLoading,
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

/* ==================== U-10 撤回至本人节点 ==================== */

const {
  preparing: recallPreparing,
  recalling,
  prepareError: recallPrepareError,
  recallError,
  prepare: prepareRecall,
  recall: doRecall,
  reset: resetRecall
} = useDoneRecall()

/** 撤回确认弹窗状态 */
const recallShow = ref(false)
const recallRow = ref<ApprovedItem | null>(null)

/**
 * 打开撤回：先加载审批历史解析本人已办节点与当前待办；
 * 失败直接提示中文原因（无本人已办/无待办/已在本人节点），不打开弹窗。
 */
async function openRecall(row: ApprovedItem): Promise<void> {
  if (recallPreparing.value) return
  resetRecall()
  recallRow.value = row
  const ready = await prepareRecall(row)
  if (ready) {
    recallShow.value = true
  } else {
    recallRow.value = null
    showError(message, recallPrepareError.value || '加载审批历史失败，无法撤回')
  }
}

/** 确认撤回：成功关闭、复位、提示并刷新；失败透传中文原因并保留弹窗 */
async function handleRecallConfirm(opinion: string): Promise<void> {
  if (!recallRow.value) return
  const ok = await doRecall(recallRow.value, opinion)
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

/** 列表壳行类型（Record<string, unknown>），渲染时断言为 ApprovedItem */
type TaskRow = Record<string, unknown>
const itemOf = (row: TaskRow): ApprovedItem => row as unknown as ApprovedItem

/** 打开详情抽屉：详情与审批历史并行加载，失败分别提示 */
async function openDetail(row: ApprovedItem): Promise<void> {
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
  { title: '流程实例号', key: 'procInstId', render: (row) => itemOf(row).procInstId || '-' },
  { title: '业务单号', key: 'busKey', render: (row) => itemOf(row).busKey || '-' },
  { title: '当前节点', key: 'currNodeName', render: (row) => itemOf(row).currNodeName || '-' },
  { title: '当前处理人', key: 'currUser', render: (row) => itemOf(row).currUser || '-' },
  { title: '发起人', key: 'startUser', render: (row) => itemOf(row).startUser || '-' },
  {
    title: '状态',
    key: 'endTime',
    render: (row) => {
      const item = itemOf(row)
      return h(
        NTag,
        { size: 'small', type: isRunningDone(item) ? 'success' : 'default' },
        { default: () => doneStatusLabel(item) }
      )
    }
  },
  { title: '开始时间', key: 'startTime', render: (row) => formatDoneTime(itemOf(row).startTime) },
  { title: '结束时间', key: 'endTimeText', render: (row) => formatDoneTime(itemOf(row).endTime) },
  {
    title: '操作',
    key: 'actions',
    render: (row) => {
      const item = itemOf(row)
      const detailButton = h(
        NButton,
        { size: 'small', secondary: true, onClick: () => void openDetail(item) },
        { default: () => '详情' }
      )
      if (!isRunningDone(item)) return detailButton
      return h('div', { class: 'done-actions' }, [
        h(
          NButton,
          {
            size: 'small',
            type: 'primary',
            secondary: true,
            disabled: recallPreparing.value || recalling.value,
            onClick: () => void openRecall(item)
          },
          { default: () => '撤回' }
        ),
        detailButton
      ])
    }
  }
]

/** 首屏加载 */
onMounted(load)
</script>

<template>
  <TaskListShell
    title="我的已办"
    :columns="columns"
    :data="list"
    :loading="loading"
    :error="error"
    :total="total"
    :page="query.pageNo"
    :page-size="query.pageSize"
    :row-key="(row) => itemOf(row).procInstId"
    empty-text="暂无已办的流程"
    @refresh="load"
    @update:page="setPage"
    @update:page-size="setPageSize"
  >
    <template #filters>
      <n-select
        v-model:value="query.status"
        :options="DONE_STATUS_OPTIONS"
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
  </TaskListShell>

  <ConfirmOpinionModal
    v-model:show="recallShow"
    title="撤回流程"
    :tip="DONE_RECALL_CONFIRM_TIP"
    opinion-label="撤回说明"
    opinion-placeholder="请输入撤回说明（选填）"
    :require-opinion="false"
    confirm-text="确认撤回"
    :loading="recalling"
    @confirm="handleRecallConfirm"
    @cancel="handleRecallCancel"
  />

  <TaskDetailDrawer
    :show="detailVisible"
    title="流程详情"
    :fields="detailFields"
    :history="detailHistory"
    :history-loading="detailHistoryLoading"
    :trace-disabled="traceDisabled"
    :trace-tip="traceTip"
    @update:show="(value: boolean) => !value && closeTaskDetail()"
    @trace="handleTrace"
  />
</template>

<style scoped>
.done-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
</style>
