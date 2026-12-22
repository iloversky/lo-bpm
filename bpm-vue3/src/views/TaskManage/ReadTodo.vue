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
 * 我的待阅（U-16）：列表来自 GET /api/my/read-todo（服务端按会话登录人过滤未阅记录），
 * 行内「标记已阅」与工具栏批量标记都调 POST /api/my/read，成功后重新拉取列表；
 * 详情复用 U-08 抽屉（按 procInstId 查，知会记录没有待办的 taskId 通道）。
 */
const message = useMessage()

const {
  query,
  list,
  total,
  loading,
  error,
  marking,
  checkedKeys,
  load,
  search,
  reset,
  setPage,
  setPageSize,
  markOne,
  markChecked
} = useReadList('todo')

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

/** 勾选变化（批量标记用） */
function handleChecked(keys: Array<string | number>): void {
  checkedKeys.value = keys
}

/** 单条标记已阅：成功提示并刷新，失败透传中文原因 */
async function handleMark(row: ReadItem): Promise<void> {
  const result = await markOne(row.id)
  if (result.ok) {
    message.success(result.count > 0 ? '已标记为已阅' : '该记录已是已阅状态')
  } else {
    showError(message, result.message)
  }
}

/** 批量标记已阅：未勾选时提示，成功后由列表刷新带走记录 */
async function handleMarkChecked(): Promise<void> {
  if (checkedKeys.value.length === 0) {
    message.warning('请先选择要标记的记录')
    return
  }
  const result = await markChecked()
  if (result.ok) {
    message.success(`已标记 ${result.count} 条为已阅`)
  } else {
    showError(message, result.message)
  }
}

/** 打开详情抽屉：知会记录不带 taskId，统一按 procInstId 查 */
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
  { type: 'selection' },
  { title: '标题', key: 'title', minWidth: 220, render: (row) => itemOf(row).title || '-' },
  { title: '业务单号', key: 'busKey', render: (row) => itemOf(row).busKey || '-' },
  { title: '来源节点', key: 'nodeName', render: (row) => itemOf(row).nodeName || '-' },
  {
    title: '知会来源',
    key: 'ccType',
    render: (row) =>
      h(NTag, { size: 'small', type: 'info' }, { default: () => ccTypeLabel(itemOf(row).ccType) })
  },
  { title: '触发人', key: 'sender', render: (row) => itemOf(row).sender || '-' },
  { title: '生成时间', key: 'createTime', render: (row) => formatReadTime(itemOf(row).createTime) },
  { title: '流程实例号', key: 'procInstId', render: (row) => itemOf(row).procInstId || '-' },
  {
    title: '操作',
    key: 'actions',
    render: (row) => {
      const item = itemOf(row)
      return h('div', { class: 'read-actions' }, [
        h(
          NButton,
          {
            size: 'small',
            type: 'primary',
            secondary: true,
            disabled: marking.value,
            onClick: () => void handleMark(item)
          },
          { default: () => '标记已阅' }
        ),
        h(
          NButton,
          { size: 'small', secondary: true, onClick: () => void openDetail(item) },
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
    title="我的待阅"
    :columns="columns"
    :data="list"
    :loading="loading"
    :error="error"
    :total="total"
    :page="query.pageNo"
    :page-size="query.pageSize"
    :row-key="(row) => String(itemOf(row).id)"
    :checked-row-keys="checkedKeys"
    empty-text="暂无待阅的记录"
    @refresh="load"
    @update:page="setPage"
    @update:page-size="setPageSize"
    @update:checked-row-keys="handleChecked"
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

    <template #toolbar>
      <n-button
        size="small"
        type="primary"
        :disabled="checkedKeys.length === 0"
        :loading="marking"
        @click="handleMarkChecked"
      >
        批量标记已阅
      </n-button>
      <span class="read-selected">已选 {{ checkedKeys.length }} 条</span>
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

<style scoped>
.read-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.read-selected {
  font-size: 12px;
  color: var(--app-text-secondary, #8c8c8c);
}
</style>
