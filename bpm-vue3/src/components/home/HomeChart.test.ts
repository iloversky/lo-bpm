import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const chartInstance = {
  setOption: vi.fn(),
  clear: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn()
}
const echartsInit = vi.fn(() => chartInstance)
const echartsUse = vi.fn()

vi.mock('echarts/core', () => ({
  use: (...args: unknown[]) => { echartsUse(args) },
  init: () => echartsInit()
}))
vi.mock('echarts/charts', () => ({
  BarChart: 'BarChart',
  LineChart: 'LineChart',
  PieChart: 'PieChart'
}))
vi.mock('echarts/components', () => ({
  GridComponent: 'GridComponent',
  TooltipComponent: 'TooltipComponent',
  LegendComponent: 'LegendComponent'
}))
vi.mock('echarts/renderers', () => ({ CanvasRenderer: 'CanvasRenderer' }))

import HomeChart from './HomeChart.vue'

describe('HomeChart（U-18 首页图表）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('无数据时显示空态且不初始化图表', async () => {
    const wrapper = mount(HomeChart, {
      props: { title: '业务系统分布', categories: [], series: [] }
    })
    await flushPromises()
    expect(wrapper.find('.chart-empty').text()).toBe('暂无数据')
    expect(echartsInit).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('柱状图按类目与序列生成配置', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '业务系统分布',
        chartType: 'bar',
        categories: ['演示', '未分类'],
        series: [
          { name: '待办', values: [3, 1] },
          { name: '运行中', values: [1, 0] }
        ]
      }
    })
    await flushPromises()
    expect(echartsInit).toHaveBeenCalledTimes(1)
    const option = chartInstance.setOption.mock.calls[0][0] as {
      xAxis: { data: string[] }
      series: Array<{ type: string; data: number[] }>
    }
    expect(option.xAxis.data).toEqual(['演示', '未分类'])
    expect(option.series.map((s) => s.type)).toEqual(['bar', 'bar'])
    expect(option.series[0].data).toEqual([3, 1])
    wrapper.unmount()
  })

  it('饼图用首条序列生成 name/value 数据并带类目配色', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '流程 Top5',
        chartType: 'pie',
        categories: ['测试流程'],
        series: [{ name: '实例数', values: [11] }]
      }
    })
    await flushPromises()
    const option = chartInstance.setOption.mock.calls[0][0] as {
      series: Array<{
        type: string
        radius: string[]
        data: Array<{ name: string; value: number; itemStyle?: { color: string } }>
      }>
    }
    expect(option.series[0].type).toBe('pie')
    // U-20：环形图半径 52%~74%，与参考稿一致
    expect(option.series[0].radius).toEqual(['52%', '74%'])
    // U-20：类目色板固定，断言首项取色板第一色
    expect(option.series[0].data).toEqual([
      { name: '测试流程', value: 11, itemStyle: { color: '#3b82f6' } }
    ])
    wrapper.unmount()
  })

  it('序列变化后重新 setOption，卸载时 dispose', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '趋势',
        chartType: 'line',
        categories: ['2026-12-18'],
        series: [{ name: '发起', values: [1] }]
      }
    })
    await flushPromises()
    await wrapper.setProps({ series: [{ name: '发起', values: [2] }] })
    // U-20：watch 回调走 nextTick 等 DOM 就位后再渲染，需再等一个微任务
    await flushPromises()
    expect(chartInstance.setOption).toHaveBeenCalledTimes(2)
    wrapper.unmount()
    expect(chartInstance.dispose).toHaveBeenCalledTimes(1)
  })

  /** U-20：折线图带渐变面积与暗色 tooltip */
  it('折线图生成暗色配色与渐变面积', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '趋势',
        chartType: 'line',
        categories: ['2026-12-18'],
        series: [{ name: '发起', values: [1] }]
      }
    })
    await flushPromises()
    const option = chartInstance.setOption.mock.calls[0][0] as {
      tooltip: { backgroundColor: string }
      series: Array<{ type: string; smooth: boolean; areaStyle?: unknown }>
    }
    expect(option.tooltip.backgroundColor).toBe('rgba(15, 20, 40, 0.92)')
    expect(option.series[0].type).toBe('line')
    expect(option.series[0].smooth).toBe(true)
    expect(option.series[0].areaStyle).toBeTruthy()
    wrapper.unmount()
  })

  /** U-20：横向条形图把类目轴换到 y 轴 */
  it('横向条形图将类目放在 y 轴', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '超时节点分布',
        chartType: 'bar',
        horizontal: true,
        categories: ['财务审核'],
        series: [{ name: '超时数', values: [4] }]
      }
    })
    await flushPromises()
    const option = chartInstance.setOption.mock.calls[0][0] as {
      xAxis: { type: string }
      yAxis: { type: string; data: string[] }
    }
    expect(option.xAxis.type).toBe('value')
    expect(option.yAxis.type).toBe('category')
    expect(option.yAxis.data).toEqual(['财务审核'])
    wrapper.unmount()
  })

  /** U-23：计数类图表数值轴固定整数刻度，避免单类目时出现小数 */
  it('数值轴使用整数刻度', async () => {
    const wrapper = mount(HomeChart, {
      props: {
        title: '超时节点分布',
        chartType: 'bar',
        horizontal: true,
        categories: ['部门领导审批'],
        series: [{ name: '超时数', values: [1] }]
      }
    })
    await flushPromises()
    const option = chartInstance.setOption.mock.calls[0][0] as {
      xAxis: { minInterval: number }
      yAxis: { minInterval?: number }
    }
    expect(option.xAxis.minInterval).toBe(1)
    wrapper.unmount()
  })
})
