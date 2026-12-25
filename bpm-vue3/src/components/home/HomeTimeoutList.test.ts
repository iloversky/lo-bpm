import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import HomeTimeoutList from './HomeTimeoutList.vue'
import type { HomeTimeoutTodo } from '@/api/types'

function row(overrides: Partial<HomeTimeoutTodo> = {}): HomeTimeoutTodo {
  return {
    taskId: 'T1',
    procInstId: 'P1',
    procName: '采购审批流程',
    busKey: 'PO-20261218-003',
    nodeName: '部门负责人审批',
    assignee: 'ADMIN',
    systemName: '演示',
    createTime: '2026-12-17 09:00:00',
    dueDate: '2026-12-18 08:00:00',
    overdueHours: 36,
    ...overrides
  }
}

describe('HomeTimeoutList（U-23 超时待办列表卡）', () => {
  it('标题固定为「超时待办 Top 5」，并带判定口径说明', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()] } })
    expect(wrapper.text()).toContain('超时待办 Top 5')
    expect(wrapper.text()).toContain('按超时配置生效任务判定')
    wrapper.unmount()
  })

  // ---- U-24：列表标注「共 N 条」，与统计卡「超时预警」同源 ----

  it('标题后展示「共 N 条」角标，N 取后端全量数', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()], total: 9 } })
    const badge = wrapper.find('[data-timeout-total]')
    expect(badge.exists()).toBe(true)
    expect(badge.text()).toBe('共 9 条')
    wrapper.unmount()
  })

  it('列表被 Top5 截断时，角标 tooltip 说明「仅显示前 N 条」', () => {
    const items = [
      row({ taskId: 'A' }),
      row({ taskId: 'B' }),
      row({ taskId: 'C' }),
      row({ taskId: 'D' }),
      row({ taskId: 'E' })
    ]
    const wrapper = mount(HomeTimeoutList, { props: { items, total: 9 } })
    const badge = wrapper.find('[data-timeout-total]')
    expect(badge.text()).toBe('共 9 条')
    expect(badge.attributes('title')).toContain('仅显示前 5 条')
    wrapper.unmount()
  })

  it('未截断时角标 tooltip 只说明总量', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()], total: 1 } })
    const badge = wrapper.find('[data-timeout-total]')
    expect(badge.text()).toBe('共 1 条')
    expect(badge.attributes('title')).not.toContain('仅显示前')
    wrapper.unmount()
  })

  it('角标数不小于可见条数（后端全量数缺失时退化为列表长度）', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row(), row({ taskId: 'B' })], total: 0 } })
    expect(wrapper.find('[data-timeout-total]').text()).toBe('共 2 条')
    wrapper.unmount()
  })

  it('口径说明随 scope 变化：我的 / 全局', async () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()], scope: 'mine' } })
    expect(wrapper.find('.timeout-hint').text()).toContain('我的')
    await wrapper.setProps({ scope: 'all' })
    expect(wrapper.find('.timeout-hint').text()).toContain('全局')
    wrapper.unmount()
  })

  it('条目按参考稿排版：标题、节点处理人、状态徽章、停留时长', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()] } })
    const item = wrapper.find('[data-todo-row]')
    expect(item.exists()).toBe(true)
    // 标题：流程名 · 业务键
    expect(item.find('.todo-proc').text()).toBe('采购审批流程')
    expect(item.find('.todo-key').text()).toBe('PO-20261218-003')
    // 次行：节点与处理人
    expect(item.find('.todo-meta').text()).toContain('节点：部门负责人审批')
    expect(item.find('.todo-meta').text()).toContain('处理人：ADMIN')
    // 状态徽章：36h ≥ 24h → 已超时
    expect(item.find('.todo-state').text()).toBe('已超时')
    expect(item.find('.todo-state').classes()).toContain('st-over')
    // 末行：停留时长
    expect(item.find('.todo-stay').text()).toContain('停留 36h')
    wrapper.unmount()
  })

  it('状态徽章按超时小时数分级', () => {
    const wrapper = mount(HomeTimeoutList, {
      props: {
        items: [
          row({ taskId: 'A', overdueHours: 30 }),
          row({ taskId: 'B', overdueHours: 10 }),
          row({ taskId: 'C', overdueHours: 2 })
        ]
      }
    })
    const states = wrapper.findAll('.todo-state')
    expect(states.map((s) => s.text())).toEqual(['已超时', '即将超时', '处理中'])
    expect(states[1].classes()).toContain('st-due')
    expect(states[2].classes()).toContain('st-run')
    wrapper.unmount()
  })

  it('序号圆标前三名高亮，其余弱化', () => {
    const wrapper = mount(HomeTimeoutList, {
      props: {
        items: [
          row({ taskId: 'A' }),
          row({ taskId: 'B' }),
          row({ taskId: 'C' }),
          row({ taskId: 'D' })
        ]
      }
    })
    const ranks = wrapper.findAll('.todo-rank')
    expect(ranks.map((r) => r.text())).toEqual(['1', '2', '3', '4'])
    expect(ranks[0].classes()).toContain('rank-1')
    expect(ranks[1].classes()).toContain('rank-2')
    expect(ranks[2].classes()).toContain('rank-3')
    expect(ranks[3].classes()).toContain('rank-n')
    wrapper.unmount()
  })

  it('系统与到期时间收进末行 tooltip，窄列内不再平铺', () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()] } })
    const stay = wrapper.find('.todo-stay')
    expect(stay.attributes('title')).toContain('系统：演示')
    expect(stay.attributes('title')).toContain('到期：2026-12-18 08:00:00')
    wrapper.unmount()
  })

  it('点击条目向上抛 select 事件', async () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [row()] } })
    await wrapper.find('[data-todo-row]').trigger('click')
    const emitted = wrapper.emitted('select')
    expect(emitted).toBeTruthy()
    expect(emitted?.[0][0]).toMatchObject({ taskId: 'T1', procInstId: 'P1' })
    wrapper.unmount()
  })

  it('空数据与加载中显示对应状态', async () => {
    const wrapper = mount(HomeTimeoutList, { props: { items: [], loading: true } })
    expect(wrapper.find('.timeout-empty').text()).toBe('加载中…')
    await wrapper.setProps({ loading: false })
    expect(wrapper.find('.timeout-empty').text()).toBe('暂无超时待办')
    wrapper.unmount()
  })
})
