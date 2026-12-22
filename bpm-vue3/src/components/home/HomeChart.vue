<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { NCard } from 'naive-ui'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import type { EChartsType } from 'echarts/core'
import type { HomeChartSeries } from '@/api/types'
import { DARK_TOKENS } from '@/theme/dark'
import { LIGHT_TOKENS } from '@/theme/light'
import { useTheme } from '@/theme/useTheme'

/**
 * 首页通用图表卡片（U-18；U-20 暗色配色）。
 *
 * <p>按需注册柱状/折线/饼图与 Canvas 渲染器，避免整包引入 echarts；
 * 数据为空时显示中文空态，不初始化图表实例。</p>
 *
 * <p>U-20：配色改为深色玻璃拟态方案，规格取自参考设计稿
 * （轴 #64728f、分割线 rgba(255,255,255,.06)、tooltip rgba(15,20,40,.92)），
 * 折线带渐变面积、柱状堆叠圆角、环形 52%~74% 带描边。</p>
 */

const props = withDefaults(
  defineProps<{
    title: string
    chartType?: 'bar' | 'line' | 'pie'
    categories: string[]
    series: HomeChartSeries[]
    emptyText?: string
    height?: number
    /** 横向条形图（超时节点分布用） */
    horizontal?: boolean
    /** 标题右侧的补充说明（U-24：超时节点分布标注全量条数） */
    extra?: string
  }>(),
  {
    chartType: 'bar',
    emptyText: '暂无数据',
    height: 280,
    horizontal: false,
    extra: ''
  }
)

echarts.use([
  BarChart,
  LineChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  CanvasRenderer
])

const chartEl = ref<HTMLDivElement | null>(null)
let chart: EChartsType | null = null

const theme = useTheme()

const hasData = computed(() => props.categories.length > 0 && props.series.length > 0)

/** 深色（主题 1）：折线/柱状/环形色序，与参考稿趋势图一致 */
const DARK_LINE_COLORS = [DARK_TOKENS.blue, '#84cc16', DARK_TOKENS.cyan, DARK_TOKENS.violet]
const DARK_BAR_COLORS = [DARK_TOKENS.blue, '#a3e635', '#475569', DARK_TOKENS.cyan]
const DARK_PIE_COLORS = [
  DARK_TOKENS.blue,
  '#a3e635',
  DARK_TOKENS.violet,
  DARK_TOKENS.cyan,
  DARK_TOKENS.amber,
  DARK_TOKENS.indigo,
  DARK_TOKENS.red,
  '#f472b6'
]

/** 亮色（主题 2）：白底蓝主色，色序更克制、与 Clean White 工作区一致 */
const LIGHT_LINE_COLORS = ['#2563eb', '#16a34a', '#0891b2', '#7c3aed']
const LIGHT_BAR_COLORS = ['#2563eb', '#22c55e', '#94a3b8', '#06b6d4']
const LIGHT_PIE_COLORS = [
  '#2563eb',
  '#22c55e',
  '#7c3aed',
  '#06b6d4',
  '#f59e0b',
  '#6366f1',
  '#ef4444',
  '#ec4899'
]

interface ChartPalette {
  line: string[]
  bar: string[]
  pie: string[]
  text: string
  textSub: string
  textMute: string
  axisLine: string
  splitLine: string
  tooltip: {
    backgroundColor: string
    borderColor: string
    textStyle: { color: string; fontSize: number }
  }
  pieBorder: string
  linePointBorder: string
}

function currentPalette(): ChartPalette {
  if (theme.isLight.value) {
    return {
      line: LIGHT_LINE_COLORS,
      bar: LIGHT_BAR_COLORS,
      pie: LIGHT_PIE_COLORS,
      text: LIGHT_TOKENS.text,
      textSub: LIGHT_TOKENS.textSub,
      textMute: LIGHT_TOKENS.textMute,
      axisLine: '#e2e8f0',
      splitLine: '#e2e8f0',
      tooltip: {
        backgroundColor: 'rgba(255, 255, 255, 0.98)',
        borderColor: '#e2e8f0',
        textStyle: { color: LIGHT_TOKENS.text, fontSize: 12 }
      },
      pieBorder: '#ffffff',
      linePointBorder: '#ffffff'
    }
  }
  return {
    line: DARK_LINE_COLORS,
    bar: DARK_BAR_COLORS,
    pie: DARK_PIE_COLORS,
    text: DARK_TOKENS.text,
    textSub: DARK_TOKENS.textSub,
    textMute: DARK_TOKENS.textMute,
    axisLine: 'rgba(255,255,255,0.06)',
    splitLine: 'rgba(255,255,255,0.06)',
    tooltip: {
      backgroundColor: 'rgba(15, 20, 40, 0.92)',
      borderColor: 'rgba(255, 255, 255, 0.1)',
      textStyle: { color: DARK_TOKENS.text, fontSize: 12 }
    },
    pieBorder: DARK_TOKENS.bg2,
    linePointBorder: DARK_TOKENS.bg2
  }
}

/** 构造 ECharts 配置：饼图用首条序列，柱/折线用全部序列 */
function chartOption(): Record<string, unknown> {
  const palette = currentPalette()
  /** 坐标轴统一配置 */
  const axisStyle = {
    axisLine: { lineStyle: { color: palette.axisLine } },
    axisTick: { show: false },
    axisLabel: { color: palette.textMute }
  }

  if (props.chartType === 'pie') {
    const values = props.series[0]?.values ?? []
    return {
      textStyle: { color: palette.textSub, fontFamily: 'Noto Sans SC' },
      tooltip: { trigger: 'item', ...palette.tooltip },
      legend: {
        bottom: 0,
        icon: 'circle',
        textStyle: { color: palette.textSub, fontSize: 11 },
        itemWidth: 10,
        itemHeight: 10
      },
      series: [
        {
          name: props.series[0]?.name || props.title,
          type: 'pie',
          radius: ['52%', '74%'],
          center: ['50%', '40%'],
          avoidLabelOverlap: true,
          itemStyle: { borderColor: palette.pieBorder, borderWidth: 3 },
          label: { show: false },
          data: props.categories.map((name, index) => ({
            name,
            value: values[index] ?? 0,
            itemStyle: { color: palette.pie[index % palette.pie.length] }
          }))
        }
      ]
    }
  }

  const isLine = props.chartType === 'line'
  const categoryAxis = {
    type: 'category',
    data: props.categories,
    ...axisStyle
  }
  // 计数类图表的数值轴固定整数刻度，避免只有 1 个类目时出现 0.2/0.4 这类小数
  const valueAxis = {
    type: 'value',
    splitLine: { lineStyle: { color: palette.splitLine } },
    axisLabel: { color: palette.textMute },
    minInterval: 1
  }

  return {
    textStyle: { color: palette.textSub, fontFamily: 'Noto Sans SC' },
    // 底部预留图例高度，避免图例与类目标签重叠
    grid: { left: 10, right: 20, top: isLine ? 30 : 20, bottom: 36, containLabel: true },
    tooltip: { trigger: 'axis', ...palette.tooltip },
    legend: {
      bottom: 0,
      icon: 'circle',
      textStyle: { color: palette.textSub, fontSize: 11 },
      itemWidth: 10,
      itemHeight: 10
    },
    xAxis: props.horizontal ? valueAxis : categoryAxis,
    yAxis: props.horizontal ? categoryAxis : valueAxis,
    series: props.series.map((item, seriesIndex) => {
      const color = isLine
        ? palette.line[seriesIndex % palette.line.length]
        : palette.bar[seriesIndex % palette.bar.length]
      if (isLine) {
        return {
          name: item.name,
          type: 'line',
          smooth: true,
          symbol: 'circle',
          symbolSize: 8,
          data: item.values,
          lineStyle: { color, width: 3 },
          itemStyle: { color, borderColor: palette.linePointBorder, borderWidth: 2 },
          areaStyle: {
            color: {
              type: 'linear',
              x: 0,
              y: 0,
              x2: 0,
              y2: 1,
              colorStops: [
                { offset: 0, color: `${color}44` },
                { offset: 1, color: `${color}00` }
              ]
            }
          }
        }
      }
      const isLast = seriesIndex === props.series.length - 1
      return {
        name: item.name,
        type: 'bar',
        stack: 's',
        barWidth: props.horizontal ? '55%' : '38%',
        data: item.values,
        itemStyle: {
          color,
          borderRadius: props.horizontal ? [0, 8, 8, 0] : isLast ? [6, 6, 0, 0] : [0, 0, 0, 0]
        }
      }
    })
  }
}

function render(): void {
  if (!hasData.value) {
    if (chart) {
      chart.clear()
    }
    return
  }
  if (!chart && chartEl.value) {
    chart = echarts.init(chartEl.value)
  }
  if (chart) {
    chart.setOption(chartOption(), true)
  }
}

/**
 * 渲染并保证容器已挂载。
 *
 * <p>图表容器由 `v-if="hasData"` 控制，而数据是异步到达的：watch 默认 pre-flush，
 * 回调触发时 DOM 尚未更新，ref 仍为 null，ECharts 不会初始化。此处统一等
 * nextTick 让 DOM 就位后再渲染，避免出现「有数据但没有画布」的空图。</p>
 *
 * <p>nextTick 后同步执行渲染主体，保证调用方在下一个微任务后即可拿到
 * setOption 结果（单测据此断言）。</p>
 */
function renderWhenReady(): Promise<void> {
  return nextTick().then(() => {
    render()
  })
}

function resize(): void {
  if (chart) chart.resize()
}

onMounted(() => {
  void renderWhenReady()
  window.addEventListener('resize', resize)
})

watch(
  () => [theme.resolvedTheme.value, props.categories, props.series, props.chartType, props.horizontal],
  () => void renderWhenReady(),
  { deep: true }
)

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<template>
  <n-card class="home-chart" :bordered="false" size="small">
    <template #header>
      <span class="chart-title-bar" aria-hidden="true" />
      <span class="chart-title-text">{{ title }}</span>
    </template>
    <template v-if="extra" #header-extra>
      <span class="chart-extra">{{ extra }}</span>
    </template>
    <div v-if="hasData" ref="chartEl" class="chart-canvas" :style="{ height: `${height}px` }" />
    <div v-else class="chart-empty">{{ emptyText }}</div>
  </n-card>
</template>

<style scoped>
.home-chart {
  min-width: 0;
  background: var(--app-card);
  border: 1px solid var(--app-border);
  border-radius: var(--app-radius);
  backdrop-filter: blur(12px);
  transition: border-color 0.25s;
}

.home-chart:hover {
  border-color: var(--app-border-hover);
}

/* 标题区：竖条 + 文字横向排布（参考稿中竖条在标题左侧） */
.home-chart :deep(.n-card-header__main) {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

/* 标题前的渐变竖条，与参考稿一致 */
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

/* 标题右侧补充说明（U-24） */
.chart-extra {
  font-size: 11px;
  color: var(--app-text-mute);
  white-space: nowrap;
}

.chart-canvas {
  width: 100%;
}

.chart-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--app-text-mute);
  font-size: 13px;
}

/* 亮色主题（主题 2）适配 */
html[data-theme="light"] .home-chart {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

html[data-theme="light"] .home-chart:hover {
  border-color: #93c5fd;
}

html[data-theme="light"] .chart-title-bar {
  background: linear-gradient(180deg, #2563eb, #0284c7);
}
</style>
