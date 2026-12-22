<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { NAlert, NCard, NSwitch } from 'naive-ui'
import HomeChart from '@/components/home/HomeChart.vue'
import HomeTimeoutList from '@/components/home/HomeTimeoutList.vue'
import TaskDetailDrawer from '@/components/task/TaskDetailDrawer.vue'
import { useHomeSummary } from '@/composables/useHomeSummary'
import { useTaskDetail } from '@/composables/useTaskDetail'
import type { ApprovedItem, HomeChartSeries, HomeTimeoutTodo } from '@/api/types'

/**
 * 首页工作台（U-18；U-20 深色玻璃拟态视觉改造；U-23 超时列表并排重排）。
 *
 * <p>结构：Hero 渐变横幅（欢迎语 + 全局开关）→ 6 个统计卡片 →
 * 图表区第一行三列并排（业务系统分布 | 超时节点分布 | 超时待办 Top 5）→
 * 图表区第二行（近 7 日趋势加宽 + 流程实例 Top 5 环形）→ 图标式快捷入口。
 * 统计/超时/图表均由 GET /api/home/summary 一次返回；超时只看设计器到期日期，
 * 未配置到期日期的待办不算超时。待阅统计位自 U-17 起接真实未阅数
 * （counts.readTodo），无双记录时显示 0，不再展示"待开通"。</p>
 *
 * <p>U-20 范围：不做 AI 洞察卡、不做趋势 delta 与迷你 sparkline（C-22/C-23），
 * 不做顶栏搜索与通知（C-24）；Hero 简化为「横幅 + 欢迎语 + 全局开关」（C-25）。</p>
 *
 * <p>U-23 变更：超时待办由独占一整块区域改为并入图表区第三列，
 * 条目样式重排为「序号圆标 + 流程名·业务键 / 节点·处理人 + 状态徽章 / 停留时长」，
 * 详见 {@link HomeTimeoutList}。</p>
 *
 * <p>U-24 变更：超时预警统计、节点分布、超时待办列表三者改为同源同口径——
 * 统计卡显示全量超时数，节点分布按全量聚合（加总 = 统计数），列表标注「共 N 条」，
 * 不再出现「统计量与列表条数对不上」或「统计量是 0、列表却有数据」。</p>
 */

const {
  scope,
  summary,
  loading,
  error,
  counts,
  timeoutTodos,
  timeoutCount,
  bySystem,
  byProcess,
  trend7d,
  timeoutByNode,
  canViewAll,
  load,
  setScope
} = useHomeSummary()

const {
  visible: detailVisible,
  loading: detailLoading,
  historyLoading: detailHistoryLoading,
  history: detailHistory,
  fields: detailFields,
  error: detailError,
  historyError: detailHistoryError,
  traceDisabled,
  traceTip,
  open: openTaskDetail,
  close: closeTaskDetail,
  goTrace
} = useTaskDetail()

onMounted(() => void load())

/** 快捷入口：图标 + 名称 + 副标题（U-20 改为卡片式） */
const shortcutLinks = [
  { key: 'started', label: '我的发起', to: '/task/started', hint: '启动 / 终止 / 撤回', icon: 'play' },
  { key: 'todo', label: '我的待办', to: '/task/todo', hint: '提交 / 回退 / 加签', icon: 'check' },
  { key: 'done', label: '我的已办', to: '/task/done', hint: '详情 / 撤回', icon: 'archive' },
  { key: 'read-todo', label: '我的待阅', to: '/task/read-todo', hint: '知会 / 标记已阅', icon: 'mail' },
  { key: 'read-done', label: '我的已阅', to: '/task/read-done', hint: '阅读记录', icon: 'book' },
  { key: 'designer', label: '流程设计器', to: '/designer', hint: '新建 / 建模 / 部署', icon: 'design' }
]

const systemCategories = computed(() => bySystem.value.map((row) => row.name || '未分类'))
const systemSeries = computed<HomeChartSeries[]>(() => [
  { name: '待办', values: bySystem.value.map((row) => row.todo ?? 0) },
  { name: '运行中', values: bySystem.value.map((row) => row.running ?? 0) },
  { name: '已结束', values: bySystem.value.map((row) => row.finished ?? 0) }
])

const processCategories = computed(() => byProcess.value.map((row) => row.name))
const processSeries = computed<HomeChartSeries[]>(() => [
  { name: '实例数', values: byProcess.value.map((row) => row.count ?? 0) }
])

const trendCategories = computed(() => trend7d.value.map((row) => row.date))
const trendSeries = computed<HomeChartSeries[]>(() => [
  { name: '发起', values: trend7d.value.map((row) => row.started) },
  { name: '办结', values: trend7d.value.map((row) => row.finished) }
])

const timeoutCategories = computed(() => timeoutByNode.value.map((row) => row.name))
const timeoutSeries = computed<HomeChartSeries[]>(() => [
  { name: '超时数', values: timeoutByNode.value.map((row) => row.count ?? 0) }
])

/** 统计卡片配置（U-20：6 张，含新增的运行中实例与超时预警） */
const statCards = computed(() => [
  { key: 'todo', label: '我的待办', value: counts.value.todo, tone: 'blue', to: '/task/todo' },
  { key: 'started', label: '我的发起', value: counts.value.started, tone: 'indigo', to: '/task/started' },
  { key: 'approved', label: '我的已办', value: counts.value.approved, tone: 'green', to: '/task/done' },
  { key: 'running', label: '运行中实例', value: counts.value.runningInstances, tone: 'cyan', to: '' },
  // U-24：超时预警取「全量超时数」，与超时待办列表的「共 N 条」角标同源
  { key: 'timeout', label: '超时预警', value: timeoutCount.value, tone: 'red', to: '' },
  // U-17：待阅接真实未阅数（counts.readTodo 由 /api/home/summary 聚合 act_cu_read_record）
  { key: 'read-todo', label: '我的待阅', value: counts.value.readTodo ?? 0, tone: 'violet', to: '/task/read-todo' }
])

/**
 * 当前角色名称（U-22）。
 *
 * <p>系统暂无角色表与角色字段，角色由后端管理员白名单（HOME_ADMIN_USERS）推导，
 * 即首页接口随 canViewAll 一并返回的判定结果。此处只展示角色，登录名由顶栏承担，
 * 两处不再重复显示同一信息。数据未就绪时留占位，避免先闪一下再跳变。</p>
 */
const roleLabel = computed(() => {
  if (!summary.value) return '—'
  return canViewAll.value ? '管理员' : '普通用户'
})

/** 超时行点开详情：按 procInstId 复用 U-08 抽屉（已办页已验证该路径） */
function openTimeout(row: HomeTimeoutTodo): void {
  void openTaskDetail({
    procInstId: row.procInstId,
    procName: row.procName,
    busKey: row.busKey,
    currNodeName: row.nodeName,
    currUser: row.assignee,
    createTime: row.createTime
  } as ApprovedItem)
}

/** 管理员切换全局视图；非管理员开关禁用，后端仍会二次校验 */
function handleScopeChange(enabled: boolean): void {
  void setScope(enabled ? 'all' : 'mine')
}
</script>

<template>
  <div class="home-workbench">
    <!-- Hero 渐变横幅：欢迎语 + 全局开关（U-20 C-25，简化版） -->
    <section class="hero">
      <div class="hero-main">
        <span class="hero-tag">BPM 工作流管理平台</span>
        <h1>
          欢迎使用 <span class="grad">BPM 流程管理平台</span>
        </h1>
        <p class="hero-desc">
          驾驶舱聚合待办、发起、已办事项，并按节点到期日期识别超时风险，帮助高效推进每一条工作流。
        </p>
      </div>
      <div class="hero-side">
        <div class="role-badge">
          <span class="role-caption">当前角色</span>
          <span class="role-name" data-role="role-name">{{ roleLabel }}</span>
        </div>
        <label class="scope-switch">
          <span class="scope-label">查看全局超时待办</span>
          <span class="scope-sub">仅管理员可见</span>
          <n-switch
            :value="scope === 'all'"
            :disabled="!canViewAll"
            @update:value="handleScopeChange"
          />
        </label>
      </div>
    </section>

    <n-alert v-if="error" type="error" class="home-error">{{ error }}</n-alert>

    <!-- 6 个统计卡片（U-20） -->
    <section class="kpi-grid">
      <component
        :is="card.to ? 'router-link' : 'div'"
        v-for="card in statCards"
        :key="card.key"
        :to="card.to || undefined"
        class="kpi"
        :class="[`tone-${card.tone}`, { 'kpi-link': card.to }]"
        :data-stat="card.key"
      >
        <span class="kpi-icon" aria-hidden="true" />
        <span class="kpi-label">{{ card.label }}</span>
        <span class="kpi-num">{{ card.value }}</span>
      </component>
    </section>

    <!-- 图表区：U-23 起超时待办不再独占整块区域，改为与图表三列并排 -->
    <section class="charts-row">
      <HomeChart
        class="chart-cell"
        title="业务系统分布"
        chart-type="bar"
        :categories="systemCategories"
        :series="systemSeries"
      />
      <HomeChart
        class="chart-cell"
        title="超时节点分布"
        chart-type="bar"
        :horizontal="true"
        :extra="`全量 ${timeoutCount} 条`"
        :categories="timeoutCategories"
        :series="timeoutSeries"
      />
      <HomeTimeoutList
        class="chart-cell"
        :items="timeoutTodos"
        :total="timeoutCount"
        :loading="loading"
        :scope="scope"
        @select="openTimeout"
      />
    </section>

    <!-- 第二行图表：趋势加宽 + 流程 Top5 环形 -->
    <section class="charts-row charts-row-secondary">
      <HomeChart
        class="chart-wide"
        title="近 7 日发起 / 办结趋势"
        chart-type="line"
        :categories="trendCategories"
        :series="trendSeries"
        :height="300"
      />
      <HomeChart
        class="chart-cell"
        title="流程实例 Top 5"
        chart-type="pie"
        :categories="processCategories"
        :series="processSeries"
        :height="300"
      />
    </section>

    <!-- 图标式快捷入口（U-20） -->
    <n-card title="快捷入口" class="shortcut-card" :bordered="false">
      <div class="quick-grid">
        <router-link v-for="link in shortcutLinks" :key="link.to" :to="link.to" class="quick">
          <span class="quick-icon" :class="`qi-${link.icon}`" aria-hidden="true" />
          <span class="quick-name">{{ link.label }}</span>
          <span class="quick-sub">{{ link.hint }}</span>
        </router-link>
      </div>
    </n-card>

    <TaskDetailDrawer
      :show="detailVisible"
      title="超时待办详情"
      :fields="detailFields"
      :history="detailHistory"
      :loading="detailLoading"
      :history-loading="detailHistoryLoading"
      :error="detailError"
      :history-error="detailHistoryError"
      :trace-disabled="traceDisabled"
      :trace-tip="traceTip"
      @update:show="closeTaskDetail"
      @trace="goTrace"
    />
  </div>
</template>

<style scoped>
.home-workbench {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* ===== Hero 横幅（U-20） ===== */
.hero {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 30px 32px;
  border-radius: 24px;
  border: 1px solid var(--app-border);
  background: linear-gradient(
    120deg,
    rgba(99, 102, 241, 0.18),
    rgba(139, 92, 246, 0.1) 50%,
    rgba(34, 211, 238, 0.1)
  );
}

.hero::before {
  content: "";
  position: absolute;
  right: -80px;
  top: -80px;
  width: 300px;
  height: 300px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(139, 92, 246, 0.3), transparent 70%);
}

.hero-main {
  flex: 1;
  position: relative;
  min-width: 0;
}

.hero-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 14px;
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 12px;
  color: var(--app-cyan);
  background: rgba(34, 211, 238, 0.12);
  border: 1px solid rgba(34, 211, 238, 0.25);
}

.hero h1 {
  margin: 0;
  font-size: 26px;
  font-weight: 500;
  letter-spacing: 0.3px;
  color: var(--app-text);
}

.hero .grad {
  background: linear-gradient(90deg, #c7d2fe, var(--app-cyan));
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.hero-desc {
  margin: 10px 0 0;
  max-width: 620px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--app-text-sub);
}

.hero-side {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 280px;
}

.role-badge {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 12px 16px;
  border-radius: 16px;
  background: var(--app-card);
  border: 1px solid var(--app-border);
}

.role-caption {
  font-size: 12px;
  color: var(--app-text-mute);
}

.role-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--app-text);
}

.scope-switch {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border-radius: 16px;
  background: var(--app-card);
  border: 1px solid var(--app-border);
}

.scope-label {
  font-size: 13px;
  color: var(--app-text);
}

.scope-sub {
  margin-left: auto;
  font-size: 12px;
  color: var(--app-text-mute);
}

/* ===== KPI 卡片（U-20） ===== */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 18px;
}

.kpi {
  position: relative;
  overflow: hidden;
  display: block;
  padding: 20px;
  border-radius: var(--app-radius);
  background: var(--app-card);
  border: 1px solid var(--app-border);
  transition: transform 0.25s, border-color 0.25s;
}

.kpi-link {
  cursor: pointer;
  color: inherit;
  text-decoration: none;
}

.kpi:hover {
  transform: translateY(-3px);
  border-color: var(--app-border-hover);
}

.kpi-icon {
  display: block;
  width: 40px;
  height: 40px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.28), rgba(34, 211, 238, 0.18));
}

.tone-blue .kpi-icon {
  background: linear-gradient(135deg, rgba(59, 130, 246, 0.3), rgba(34, 211, 238, 0.16));
}

.tone-green .kpi-icon {
  background: linear-gradient(135deg, rgba(16, 185, 129, 0.3), rgba(34, 211, 238, 0.16));
}

.tone-cyan .kpi-icon {
  background: linear-gradient(135deg, rgba(34, 211, 238, 0.3), rgba(99, 102, 241, 0.16));
}

.tone-red .kpi-icon {
  background: linear-gradient(135deg, rgba(239, 68, 68, 0.3), rgba(245, 158, 11, 0.16));
}

.tone-violet .kpi-icon {
  background: linear-gradient(135deg, rgba(139, 92, 246, 0.3), rgba(99, 102, 241, 0.16));
}

.kpi-label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--app-text-sub);
}

.kpi-num {
  display: block;
  font-size: 30px;
  font-weight: 500;
  letter-spacing: 0.5px;
  color: var(--app-text);
}

/* ===== 图表区（U-23：三列并排，超时列表不再独占整块） ===== */
.charts-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  align-items: stretch;
}

/* 第二行：趋势图占 2 列，环形图占 1 列 */
.charts-row-secondary {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.charts-row-secondary .chart-wide {
  grid-column: span 2;
}

/* 栅格单元：统一最小宽度为 0，避免长文本撑破列宽 */
.chart-cell,
.chart-wide {
  min-width: 0;
}

/* ===== 快捷入口（U-20） ===== */
.shortcut-card {
  background: var(--app-card);
  border: 1px solid var(--app-border);
  border-radius: var(--app-radius);
  backdrop-filter: blur(12px);
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 16px;
}

.quick {
  display: block;
  padding: 22px 18px;
  text-align: center;
  border-radius: var(--app-radius);
  background: var(--app-card);
  border: 1px solid var(--app-border);
  color: inherit;
  text-decoration: none;
  transition: all 0.25s;
}

.quick:hover {
  transform: translateY(-3px);
  border-color: rgba(34, 211, 238, 0.4);
  background: var(--app-card-hover);
}

.quick-icon {
  display: block;
  width: 46px;
  height: 46px;
  margin: 0 auto 12px;
  border-radius: 14px;
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.25), rgba(34, 211, 238, 0.18));
}

.qi-play {
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.3), rgba(139, 92, 246, 0.18));
}

.qi-check {
  background: linear-gradient(135deg, rgba(16, 185, 129, 0.3), rgba(34, 211, 238, 0.18));
}

.qi-archive {
  background: linear-gradient(135deg, rgba(139, 92, 246, 0.3), rgba(59, 130, 246, 0.18));
}

.qi-mail {
  background: linear-gradient(135deg, rgba(34, 211, 238, 0.3), rgba(99, 102, 241, 0.18));
}

.qi-book {
  background: linear-gradient(135deg, rgba(59, 130, 246, 0.3), rgba(16, 185, 129, 0.18));
}

.qi-design {
  background: linear-gradient(135deg, rgba(245, 158, 11, 0.3), rgba(239, 68, 68, 0.18));
}

.quick-name {
  display: block;
  margin-bottom: 5px;
  font-size: 14px;
  font-weight: 500;
  color: var(--app-text);
}

.quick-sub {
  display: block;
  font-size: 11px;
  color: var(--app-text-mute);
}

/* ===== 响应式（对齐参考稿断点） ===== */
@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(3, 1fr);
  }

  /* 中屏两列：超时列表与图表同排 */
  .charts-row,
  .charts-row-secondary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .charts-row-secondary .chart-wide {
    grid-column: span 2;
  }

  .quick-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 768px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  /* 小屏单列 */
  .charts-row,
  .charts-row-secondary {
    grid-template-columns: minmax(0, 1fr);
  }

  .charts-row-secondary .chart-wide {
    grid-column: span 1;
  }

  .hero {
    flex-direction: column;
    align-items: flex-start;
  }

  .hero-side {
    min-width: 0;
    width: 100%;
  }

  .quick-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

/* ===== 亮色主题（主题 2）：Clean White + 蓝主色 ===== */
html[data-theme="light"] .hero {
  border-color: #dbeafe;
  background: linear-gradient(
    120deg,
    rgba(37, 99, 235, 0.1),
    rgba(124, 58, 237, 0.06) 50%,
    rgba(14, 165, 233, 0.08)
  );
  box-shadow: 0 8px 28px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .hero::before {
  background: radial-gradient(circle, rgba(124, 58, 237, 0.14), transparent 70%);
}

html[data-theme="light"] .hero-tag {
  color: #1d4ed8;
  background: rgba(37, 99, 235, 0.08);
  border-color: rgba(37, 99, 235, 0.18);
}

html[data-theme="light"] .hero .grad {
  background: linear-gradient(90deg, #1d4ed8, #7c3aed);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

html[data-theme="light"] .role-badge,
html[data-theme="light"] .scope-switch {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.04);
}

html[data-theme="light"] .kpi {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .kpi:hover {
  border-color: #93c5fd;
  box-shadow: 0 10px 26px rgba(37, 99, 235, 0.1);
}

html[data-theme="light"] .shortcut-card {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .quick {
  background: #f8fafc;
  border-color: #e2e8f0;
}

html[data-theme="light"] .quick:hover {
  border-color: #93c5fd;
  background: #ffffff;
  box-shadow: 0 8px 22px rgba(37, 99, 235, 0.1);
}

html[data-theme="light"] .kpi-icon,
html[data-theme="light"] .quick-icon {
  filter: saturate(0.92);
}
</style>
