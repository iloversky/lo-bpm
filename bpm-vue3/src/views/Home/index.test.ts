import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { ref } from 'vue'

const load = vi.fn()
const setScope = vi.fn()
const openDetail = vi.fn()
const closeDetail = vi.fn()
const goTrace = vi.fn()

const homeState = {
  scope: ref<'mine' | 'all'>('mine'),
  summary: ref<{ canViewAll: boolean } | null>({ canViewAll: true }),
  loading: ref(false),
  error: ref<string | null>(null),
  counts: ref({
    todo: 3,
    started: 12,
    approved: 9,
    readTodo: 0,
    runningInstances: 2,
    timeoutTotal: 1
  }),
  timeoutTodos: ref([
    {
      taskId: 'T1',
      procInstId: 'P1',
      procName: '测试流程',
      busKey: 'BK-1',
      nodeName: '部门领导审批',
      assignee: 'ADMIN',
      systemName: '演示',
      dueDate: '2026-12-18 08:00:00',
      overdueHours: 3
    }
  ]),
  // U-24：超时预警总数（后端全量口径，列表角标与统计卡共用）
  timeoutCount: ref(1),
  bySystem: ref([{ name: '演示', todo: 3, running: 1, finished: 10 }]),
  byProcess: ref([{ name: '测试流程', count: 11 }]),
  trend7d: ref([{ date: '2026-12-18', started: 2, finished: 1 }]),
  timeoutByNode: ref([{ name: '部门领导审批', count: 1 }]),
  canViewAll: ref(true)
}

vi.mock('@/composables/useHomeSummary', () => ({
  useHomeSummary: () => ({
    ...homeState,
    load,
    setScope
  })
}))

vi.mock('@/composables/useTaskDetail', () => ({
  useTaskDetail: () => ({
    visible: ref(false),
    loading: ref(false),
    historyLoading: ref(false),
    history: ref([]),
    fields: ref([]),
    error: ref(null),
    historyError: ref(null),
    traceDisabled: ref(false),
    traceTip: ref(''),
    open: openDetail,
    close: closeDetail,
    goTrace
  })
}))

import Home from './index.vue'

const HomeChartStub = {
  name: 'HomeChart',
  props: ['title', 'chartType', 'categories', 'series', 'horizontal', 'extra'],
  template: '<div class="chart-stub" :data-title="title" :data-type="chartType" />'
}

const TaskDetailDrawerStub = {
  name: 'TaskDetailDrawer',
  props: ['show', 'title', 'fields', 'history'],
  template: '<div class="drawer-stub">{{ show ? title : "" }}</div>'
}

const RouterLinkStub = {
  props: ['to'],
  template: '<a class="router-link-stub" :to="to"><slot /></a>'
}

const SwitchStub = {
  name: 'NSwitch',
  props: ['value', 'disabled'],
  emits: ['update:value'],
  template: '<button class="switch-stub" :disabled="disabled" @click="$emit(\'update:value\', true)" />'
}

function mountPage() {
  return mount(Home, {
    global: {
      stubs: {
        HomeChart: HomeChartStub,
        TaskDetailDrawer: TaskDetailDrawerStub,
        NSwitch: SwitchStub,
        'router-link': RouterLinkStub
      }
    }
  })
}

describe('首页工作台（U-18）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    homeState.scope.value = 'mine'
    homeState.summary.value = { canViewAll: true }
    homeState.loading.value = false
    homeState.error.value = null
    homeState.canViewAll.value = true
  })

  it('挂载即加载，并显示欢迎语与统计卡片', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(load).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('欢迎使用')
    expect(wrapper.text()).toContain('BPM 流程管理平台')
    expect(wrapper.find('[data-stat="todo"] .kpi-num').text()).toBe('3')
    expect(wrapper.find('[data-stat="started"] .kpi-num').text()).toBe('12')
    expect(wrapper.find('[data-stat="approved"] .kpi-num').text()).toBe('9')
    // U-20：新增运行中实例与超时预警两张卡
    expect(wrapper.find('[data-stat="running"] .kpi-num').text()).toBe('2')
    expect(wrapper.find('[data-stat="timeout"] .kpi-num').text()).toBe('1')
    // U-17：待阅接真实未阅数，无记录时显示 0（不再显示「待开通」）
    expect(wrapper.find('[data-stat="read-todo"] .kpi-num').text()).toBe('0')
  })

  it('待阅统计卡取 counts.readTodo（U-17 接真）', async () => {
    homeState.counts.value = { ...homeState.counts.value, readTodo: 5 }
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('[data-stat="read-todo"] .kpi-num').text()).toBe('5')
    homeState.counts.value = { ...homeState.counts.value, readTodo: 0 }
  })

  // ---- U-24：统计卡 / 节点图 / 列表角标共用同一个全量超时数 ----

  it('超时预警统计、列表角标、节点图标注三者同口径', async () => {
    homeState.timeoutCount.value = 9
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('[data-stat="timeout"] .kpi-num').text()).toBe('9')
    expect(wrapper.find('[data-timeout-total]').text()).toBe('共 9 条')
    const charts = wrapper.findAllComponents(HomeChartStub)
    expect(charts[1].props('extra')).toBe('全量 9 条')

    homeState.timeoutCount.value = 1
  })

  // ---- U-22：Hero 右侧展示角色，不重复顶栏用户名 ----

  it('Hero 右侧显示角色名而非用户名，不与顶栏重复', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('[data-role="role-name"]').text()).toBe('管理员')
    // 旧的用户名头像与用户名块已移除
    expect(wrapper.find('.hero-user').exists()).toBe(false)
    expect(wrapper.find('.avatar').exists()).toBe(false)
  })

  it('非管理员显示「普通用户」', async () => {
    homeState.summary.value = { canViewAll: false }
    homeState.canViewAll.value = false
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('[data-role="role-name"]').text()).toBe('普通用户')
  })

  it('数据未就绪时角色名显示占位符，避免先闪后跳变', async () => {
    homeState.summary.value = null
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('[data-role="role-name"]').text()).toBe('—')
  })

  it('错误态显示中文提示', async () => {
    homeState.error.value = '查询首页数据失败'
    const wrapper = mountPage()
    await flushPromises()
    expect(wrapper.find('.home-error').text()).toBe('查询首页数据失败')
  })

  it('超时列表展示行数据，点击按 procInstId 打开详情', async () => {
    const wrapper = mountPage()
    await flushPromises()
    // U-23：超时待办由独立整块区域移入图表区第三列，条目仍在列表组件内渲染
    const rows = wrapper.findAll('[data-todo-row]')
    expect(rows).toHaveLength(1)
    expect(rows[0].text()).toContain('测试流程')
    expect(rows[0].text()).toContain('BK-1')
    expect(rows[0].text()).toContain('3h')

    await rows[0].trigger('click')
    expect(openDetail).toHaveBeenCalledWith(expect.objectContaining({ procInstId: 'P1' }))
  })

  it('无超时数据时显示空态', async () => {
    homeState.timeoutTodos.value = []
    const wrapper = mountPage()
    await flushPromises()
    expect(wrapper.find('.timeout-empty').text()).toBe('暂无超时待办')
    homeState.timeoutTodos.value = [
      {
        taskId: 'T1',
        procInstId: 'P1',
        procName: '测试流程',
        busKey: 'BK-1',
        nodeName: '部门领导审批',
        assignee: 'ADMIN',
        systemName: '演示',
        dueDate: '2026-12-18 08:00:00',
        overdueHours: 3
      }
    ]
  })

  it('四张图表透传类目与序列', async () => {
    const wrapper = mountPage()
    await flushPromises()
    const charts = wrapper.findAllComponents(HomeChartStub)
    // U-23：第一行三列（业务系统 / 超时节点 / 超时待办），第二行趋势 + 流程 Top5
    expect(charts.map((c) => c.props('title'))).toEqual([
      '业务系统分布',
      '超时节点分布',
      '近 7 日发起 / 办结趋势',
      '流程实例 Top 5'
    ])
    expect(charts[0].props('categories')).toEqual(['演示'])
    expect(charts[0].props('series')).toEqual([
      { name: '待办', values: [3] },
      { name: '运行中', values: [1] },
      { name: '已结束', values: [10] }
    ])
    expect(charts[1].props('series')).toEqual([{ name: '超时数', values: [1] }])
    // U-20：超时节点图为横向条形
    expect(charts[1].props('horizontal')).toBe(true)
    expect(charts[2].props('categories')).toEqual(['2026-12-18'])
    expect(charts[2].props('series')).toEqual([
      { name: '发起', values: [2] },
      { name: '办结', values: [1] }
    ])
    expect(charts[3].props('categories')).toEqual(['测试流程'])
    expect(charts[3].props('series')).toEqual([{ name: '实例数', values: [11] }])
  })

  it('管理员可切全局，非管理员开关禁用', async () => {
    const wrapper = mountPage()
    await flushPromises()
    const sw = wrapper.find('.n-switch')
    expect(sw.classes()).not.toContain('n-switch--disabled')
    await sw.trigger('click')
    expect(setScope).toHaveBeenCalledWith('all')

    homeState.canViewAll.value = false
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.n-switch').classes()).toContain('n-switch--disabled')
  })

  it('展示任务管理快捷入口', async () => {
    const wrapper = mountPage()
    await flushPromises()
    // U-20：快捷入口改为图标卡，含 5 个任务页 + 流程设计器
    const quicks = wrapper.findAll('.quick')
    expect(quicks).toHaveLength(6)
    expect(wrapper.text()).toContain('我的待阅')
    expect(wrapper.text()).toContain('流程设计器')
    // 快捷入口「流程设计器」跳转新版设计器
    const designerQuick = quicks.find((item) => item.text().includes('流程设计器'))
    expect(designerQuick?.exists()).toBe(true)
    expect(designerQuick?.attributes('to')).toBe('/designer')
  })
})
