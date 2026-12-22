<script setup lang="ts">
import { h, onMounted } from 'vue'
import { NButton, NInput, NSelect, NTag, useMessage } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import TaskListShell from '@/components/task/TaskListShell.vue'
import TaskDetailDrawer from '@/components/task/TaskDetailDrawer.vue'
import type { ReadItem } from '@/api/types'
import { useTaskDetail } from '@/composables/useTaskDetail'
import { CC_TYPE_OPTIONS, ccTypeLabel, formatReadTime, useReadList } from '@/composables/useReadList'
import { showError } from '@/utils/feedback'

/**
 * 我的已阅（U-17）：列表来自 GET /api/my/read-done（服务端按会话登录人过滤已阅记录），
 * 只读展示，不再提供标记动作；详情与流程轨迹复用 U-08 抽屉。
 */
const message = useMessage()

const {
  query,
  list,
  total,
  loading,
  error,
  load,
  search,
  reset,
  setPage,
  setPageSize
} = useReadList('done')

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

/** 列表壳行类型（Record<string, unknown>），渲染时断言为 ReadItem */
type TaskRow = Record<string, unknown>
const itemOf = (row: TaskRow): ReadItem => row as unknown as ReadItem

/** 打开详情抽屉：已阅记录不带 taskId，统一按 procInstId 查 */
async function openDetail(row: ReadItem): Promise<void> {
  await openTaskDetail({
    procInstId: row.procInstId ?? '',
    busKey: row.busKey,
    nodeName: row.nodeName,
    sender: row.sender
  } as unknown as Parameters<typeof openTaskDetail>[0])
  if (detailError.value) showError(message, detailError.value)
  if (historyError.value) showError(message, historyError.value)
}

/** 查看流程轨迹：缺少模型信息时只提示不跳转 */
function handleTrace(): void {
  const ok = goTrace()
  if (!ok && detailError.value) showError(message, detailError.value)
}

const columns: DataTableColumns<TaskRow> = [
  { title: '标题', key: 'title', minWidth: 220, render: (row) => itemOf(row).title || '-' },
  { title: '业务单号', key: 'busKey', render: (row) => itemOf(row).busKey || '-' },
  { title: '来源节点', key: 'nodeName', render: (row) => itemOf(row).nodeName || '-' },
  {
    title: '知会来源',
    key: 'ccType',
    render: (row) =>
      h(NTag, { size: 'small', type: 'success' }, { default: () => ccTypeLabel(itemOf(row).ccType) })
  },
  { title: '触发人', key: 'sender', render: (row) => itemOf(row).sender || '-' },
  { title: '生成时间', key: 'createTime', render: (row) => formatReadTime(itemOf(row).createTime) },
  { title: '已阅时间', key: 'readTime', render: (row) => formatReadTime(itemOf(row).readTime) },
  {
    title: '操作',
    key: 'actions',
    render: (row) =>
      h(
        NButton,
        { size: 'small', secondary: true, onClick: () => void openDetail(itemOf(row)) },
        { default: () => '详情' }
      )
  }
]

/** 首屏加载 */
onMounted(load)
</script>

<template>
  <TaskListShell
    title="我的已阅"
    :columns="columns"
    :data="list"
    :loading="loading"
    :error="error"
    :total="total"
    :page="query.pageNo"
    :page-size="query.pageSize"
    :row-key="(row) => String(itemOf(row).id)"
    empty-text="暂无已阅的记录"
    @refresh="load"
    @update:page="setPage"
    @update:page-size="setPageSize"
  >
    <template #filters>
      <n-select
        v-model:value="query.ccType"
        :options="CC_TYPE_OPTIONS"
        size="small"
        style="width: 150px"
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
