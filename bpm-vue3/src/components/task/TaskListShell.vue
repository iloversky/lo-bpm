<script setup lang="ts">
import { NButton, NCard, NDataTable, NEmpty, NPagination, NSpace } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'

/** 表格行数据（对齐 Naive UI 默认 InternalRowData = Record<string, unknown>） */
type TaskRow = Record<string, unknown>

/**
 * 任务列表通用壳（U-03）。
 *
 * <p>统一封装「筛选区 + 工具栏 + 数据表格 + 加载/空态/错误 + 分页 + 刷新」，
 * 后续我的发起/待办/已办/待阅/已阅 5 个列表页复用，不重复写分页与空态逻辑。
 * 列定义、筛选控件、操作按钮由页面通过 props / 插槽注入。</p>
 */
withDefaults(
  defineProps<{
    title: string
    columns: DataTableColumns<TaskRow>
    data: TaskRow[]
    loading?: boolean
    /** 加载失败提示（非空时展示错误态，替代表格） */
    error?: string | null
    total: number
    page: number
    pageSize: number
    pageSizes?: number[]
    rowKey: (row: TaskRow) => string | number
    emptyText?: string
    /** 选中的行 key（U-16 待阅批量标记用；不传则该页无多选） */
    checkedRowKeys?: Array<string | number>
  }>(),
  {
    loading: false,
    error: null,
    pageSizes: () => [5, 10, 20, 50],
    emptyText: '暂无数据',
    checkedRowKeys: undefined
  }
)

const emit = defineEmits<{
  refresh: []
  'update:page': [page: number]
  'update:pageSize': [size: number]
  'update:checkedRowKeys': [keys: Array<string | number>]
}>()
</script>

<template>
  <n-card :title="title" :bordered="false">
    <n-space vertical :size="16">
      <!-- 筛选区：由页面注入具体查询控件 -->
      <n-space align="center" :size="12">
        <slot name="filters" />
      </n-space>

      <!-- 工具栏：操作按钮 + 统一刷新入口 -->
      <n-space align="center" :size="12">
        <slot name="toolbar" />
        <n-button size="small" :loading="loading" @click="emit('refresh')">刷新</n-button>
      </n-space>

      <!-- 错误态：加载失败时替代表格，避免与空态混淆 -->
      <div v-if="error" class="task-list-error" role="alert">{{ error }}</div>
      <!-- 数据表格：Naive UI 自带 loading 与空数据 slot -->
      <n-data-table
        v-else
        :columns="columns"
        :data="data"
        :loading="loading"
        :row-key="rowKey"
        :checked-row-keys="checkedRowKeys"
        :bordered="false"
        :single-line="false"
        @update:checked-row-keys="(keys: Array<string | number>) => emit('update:checkedRowKeys', keys)"
      >
        <template #empty>
          <n-empty :description="emptyText" />
        </template>
      </n-data-table>

      <n-space justify="end">
        <n-pagination
          :page="page"
          :page-size="pageSize"
          :item-count="total"
          :page-sizes="pageSizes"
          show-size-picker
          @update:page="(value: number) => emit('update:page', value)"
          @update:page-size="(value: number) => emit('update:pageSize', value)"
        />
      </n-space>
    </n-space>
  </n-card>
</template>

<style scoped>
.task-list-error {
  padding: 24px 0;
  text-align: center;
  color: var(--app-red);
}
</style>
