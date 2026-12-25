<script setup lang="ts">
import { computed } from 'vue'
import { NCard } from 'naive-ui'
import type { HomeTimeoutTodo } from '@/api/types'

/**
 * 驾驶舱超时待办列表卡（U-23）。
 *
 * <p>按参考设计稿重排：不再独占一整块区域，而是作为图表区三列栅格的第三张卡
 * （业务系统分布 | 超时节点分布 | 超时待办 Top 5）并排展示。</p>
 *
 * <p>条目样式对齐参考稿：左侧序号圆标（前三名红/橙/灰高亮），右侧三行信息——
 * 标题「流程名 · 业务键」、次行「节点 + 处理人」与右侧状态徽章、末行「停留 Nh」，
 * 系统与到期时间收进末行的 tooltip，避免窄列内信息拥挤。</p>
 *
 * <p>后端已按超时时长倒序并截断 Top5（TOP_N=5），前端不再二次截断。</p>
 *
 * <p>U-24：标题右侧新增「共 N 条」角标，明确列表只展示前 5 条、总量以角标为准，
 * 与统计卡「超时预警」同源（后端全量计数），消除「列表 5 条 / 统计 9 条」的困惑。</p>
 */

const props = withDefaults(
  defineProps<{
    items: HomeTimeoutTodo[]
    loading?: boolean
    /** 查看范围：mine=仅本人，all=全局（仅管理员可用） */
    scope?: 'mine' | 'all'
    /** 超时待办全量条数（后端口径，与统计卡「超时预警」同源） */
    total?: number
  }>(),
  { loading: false, scope: 'mine', total: 0 }
)

const emit = defineEmits<{
  (e: 'select', item: HomeTimeoutTodo): void
}>()

/** 角标上的总量：优先用后端全量数，不足时退化为当前可见条数 */
const totalCount = computed(() => Math.max(props.total ?? 0, props.items.length))

/** 列表是否被 Top5 截断（总量大于可见条数） */
const truncated = computed(() => totalCount.value > props.items.length)

/** 角标 tooltip：把「只显示前 N 条」讲清楚 */
const totalTip = computed(() =>
  truncated.value
    ? `共 ${totalCount.value} 条超时待办，按超时时长排序，仅显示前 ${props.items.length} 条`
    : `共 ${totalCount.value} 条超时待办`
)

/** 超时状态分级：按超时小时数给出徽章文案与色调 */
function timeoutState(hours: number): { text: string; tone: 'over' | 'due' | 'run' } {
  if (hours >= 24) return { text: '已超时', tone: 'over' }
  if (hours >= 8) return { text: '即将超时', tone: 'due' }
  return { text: '处理中', tone: 'run' }
}

function formatTime(value: string | null | undefined): string {
  const text = (value ?? '').trim()
  return text ? text.slice(0, 19) : '-'
}

/** 末行 tooltip：补回窄列里放不下的系统与到期时间 */
function tipText(row: HomeTimeoutTodo): string {
  return `系统：${row.systemName || '未分类'} · 到期：${formatTime(row.dueDate)}`
}

function onSelect(row: HomeTimeoutTodo): void {
  emit('select', row)
}
</script>

<template>
  <n-card class="timeout-card" size="small" :bordered="false">
    <template #header>
      <span class="chart-title-bar" aria-hidden="true" />
      <span class="chart-title-text">超时待办 Top 5</span>
      <span class="timeout-total" :title="totalTip" data-timeout-total>共 {{ totalCount }} 条</span>
    </template>
    <template #header-extra>
      <span class="timeout-hint">
        {{ props.scope === 'all' ? '全局' : '我的' }} · 按超时配置生效任务判定
      </span>
    </template>

    <div v-if="loading" class="timeout-empty">加载中…</div>
    <div v-else-if="props.items.length === 0" class="timeout-empty">暂无超时待办</div>
    <div v-else class="todo-list">
      <div
        v-for="(row, index) in props.items"
        :key="row.taskId"
        class="todo-item"
        data-todo-row
        @click="onSelect(row)"
      >
        <span class="todo-rank" :class="`rank-${index < 3 ? index + 1 : 'n'}`">{{ index + 1 }}</span>
        <div class="todo-main">
          <div class="todo-title">
            <span class="todo-proc">{{ row.procName || '-' }}</span>
            <span class="todo-dot">·</span>
            <span class="todo-key">{{ row.busKey || '-' }}</span>
          </div>
          <div class="todo-meta">
            <span class="todo-meta-item">节点：{{ row.nodeName || '-' }}</span>
            <span class="todo-meta-item">处理人：{{ row.assignee || '-' }}</span>
            <span class="todo-state" :class="`st-${timeoutState(row.overdueHours).tone}`">
              {{ timeoutState(row.overdueHours).text }}
            </span>
          </div>
          <div class="todo-stay" :title="tipText(row)">停留 {{ row.overdueHours }}h</div>
        </div>
      </div>
    </div>
  </n-card>
</template>

<style scoped>
/* ===== 卡片外观：与图表卡（HomeChart）保持同一套玻璃质感 ===== */
.timeout-card {
  min-width: 0;
  background: var(--app-card);
  border: 1px solid var(--app-border);
  border-radius: var(--app-radius);
  backdrop-filter: blur(12px);
  transition: border-color 0.25s;
}

.timeout-card:hover {
  border-color: var(--app-border-hover);
}

/* 标题区：竖条 + 文字横向排布，与图表卡保持一致 */
.timeout-card :deep(.n-card-header__main) {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

/* 标题前的渐变竖条，与图表卡一致 */
.chart-title-bar {
  width: 4px;
  height: 15px;
  flex-shrink: 0;
  border-radius: 3px;
  background: linear-gradient(180deg, var(--app-indigo), var(--app-cyan));
}

.chart-title-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 标题后的「共 N 条」角标（U-24）：让列表条数与统计卡口径一眼可辨 */
.timeout-total {
  flex-shrink: 0;
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 11px;
  color: var(--app-cyan);
  background: rgba(34, 211, 238, 0.12);
  border: 1px solid rgba(34, 211, 238, 0.22);
  cursor: help;
  white-space: nowrap;
}

/* 标题右侧的判定口径说明，对齐参考稿的弱化文字 */
.timeout-hint {
  font-size: 11px;
  color: var(--app-text-mute);
}

/* ===== 列表 ===== */
.todo-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.todo-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--app-radius-sm);
  background: var(--app-item);
  border: 1px solid transparent;
  cursor: pointer;
  transition: background 0.2s, border-color 0.2s;
}

.todo-item:hover {
  background: var(--app-card-hover);
  border-color: var(--app-border);
}

/* 左侧序号圆标：前三名高亮，其余弱化 */
.todo-rank {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  font-size: 12px;
  font-weight: 500;
}

.rank-1 {
  background: rgba(239, 68, 68, 0.18);
  color: var(--app-red);
}

.rank-2 {
  background: rgba(245, 158, 11, 0.18);
  color: var(--app-amber);
}

.rank-3 {
  background: rgba(148, 163, 184, 0.16);
  color: var(--app-text-sub);
}

.rank-n {
  background: rgba(255, 255, 255, 0.05);
  color: var(--app-text-mute);
}

/* ===== 右侧三行信息 ===== */
.todo-main {
  flex: 1;
  min-width: 0;
}

.todo-title {
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin-bottom: 4px;
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
}

.todo-proc {
  color: var(--app-text);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
}

.todo-dot {
  color: var(--app-text-mute);
}

.todo-key {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--app-cyan);
}

.todo-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 3px;
  font-size: 11px;
  color: var(--app-text-mute);
  min-width: 0;
}

.todo-meta-item {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 状态徽章固定在次行右侧 */
.todo-state {
  flex-shrink: 0;
  margin-left: auto;
  padding: 2px 8px;
  border-radius: 8px;
  font-size: 11px;
}

.st-over {
  color: var(--app-red);
  background: rgba(239, 68, 68, 0.13);
}

.st-due {
  color: var(--app-amber);
  background: rgba(245, 158, 11, 0.13);
}

.st-run {
  color: var(--app-cyan);
  background: rgba(34, 211, 238, 0.13);
}

.todo-stay {
  font-size: 11px;
  color: var(--app-text-mute);
  cursor: help;
}

.timeout-empty {
  padding: 24px;
  text-align: center;
  font-size: 13px;
  color: var(--app-text-mute);
}

/* 亮色主题（主题 2）适配 */
html[data-theme="light"] .timeout-card {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .timeout-card:hover {
  border-color: #93c5fd;
}

html[data-theme="light"] .timeout-total {
  color: #1d4ed8;
  background: rgba(37, 99, 235, 0.08);
  border-color: rgba(37, 99, 235, 0.2);
}

html[data-theme="light"] .todo-item {
  background: #f8fafc;
}

html[data-theme="light"] .todo-item:hover {
  background: #f1f5f9;
  border-color: #e2e8f0;
}

html[data-theme="light"] .rank-n {
  background: #e2e8f0;
  color: #64748b;
}

html[data-theme="light"] .st-run {
  color: #0369a1;
  background: rgba(14, 165, 233, 0.1);
}
</style>
