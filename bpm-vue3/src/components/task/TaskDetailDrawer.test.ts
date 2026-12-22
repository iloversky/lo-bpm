import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import type { DetailField, HistoryItem } from '@/api/types'

vi.mock('naive-ui', () => ({
  NDrawer: {
    name: 'NDrawer',
    props: ['show', 'width', 'placement'],
    template: '<div v-if="show" class="n-drawer"><slot /></div>'
  },
  NDescriptions: { name: 'NDescriptions', template: '<div class="n-descriptions"><slot /></div>' },
  NDescriptionsItem: {
    name: 'NDescriptionsItem',
    props: ['label'],
    template: '<div class="n-descriptions-item"><span class="label">{{ label }}</span><span class="value"><slot /></span></div>'
  },
  NButton: {
    name: 'NButton',
    props: ['quaternary', 'circle', 'size', 'type', 'disabled'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="disabled" @click="$emit(\'click\')"><slot /></button>'
  },
  NEmpty: {
    name: 'NEmpty',
    props: ['description'],
    template: '<div class="n-empty">{{ description }}</div>'
  },
  NTimeline: { name: 'NTimeline', template: '<div class="n-timeline"><slot /></div>' },
  NTimelineItem: {
    name: 'NTimelineItem',
    props: ['title', 'content'],
    template: '<div class="n-timeline-item"><b>{{ title }}</b><span>{{ content }}</span></div>'
  },
  NSpace: { name: 'NSpace', template: '<div class="n-space"><slot /></div>' }
}))

import TaskDetailDrawer from './TaskDetailDrawer.vue'

const fields: Array<DetailField & { value?: string | number | null }> = [
  { label: '业务单号', key: 'busKey', value: 'B001' },
  { label: '当前节点', key: 'curNode', value: null },
  { label: '流程实例号', key: 'procInstId', value: '5032' }
]

const history: HistoryItem[] = [
  {
    taskId: 't1',
    nodeName: '部门审批',
    submitUser: 'LISI',
    submitDate: '2026-12-17 10:00:00',
    comments: '同意'
  }
]

function mountDrawer(props: Record<string, unknown> = {}) {
  return mount(TaskDetailDrawer, {
    props: { show: true, fields, ...props }
  })
}

describe('TaskDetailDrawer 详情/历史抽屉', () => {
  it('show=false 时不渲染抽屉', () => {
    const wrapper = mountDrawer({ show: false })
    expect(wrapper.find('.n-drawer').exists()).toBe(false)
    wrapper.unmount()
  })

  it('渲染详情字段，空值统一显示 -', () => {
    const wrapper = mountDrawer()
    const items = wrapper.findAll('.n-descriptions-item')
    expect(items).toHaveLength(3)
    expect(items[0].find('.value').text()).toBe('B001')
    expect(items[1].find('.value').text()).toBe('-')
    wrapper.unmount()
  })

  it('按时间线渲染审批历史（节点名 + 时间 + 意见）', () => {
    const wrapper = mountDrawer({ history })
    expect(wrapper.find('.n-timeline-item').exists()).toBe(true)
    expect(wrapper.find('.n-timeline-item b').text()).toBe('部门审批')
    expect(wrapper.find('.n-timeline-item span').text()).toContain('2026-12-17 10:00:00')
    expect(wrapper.find('.n-timeline-item span').text()).toContain('同意')
    wrapper.unmount()
  })

  it('无历史时展示空态；加载中展示中文提示', () => {
    const empty = mountDrawer()
    expect(empty.find('.n-empty').text()).toBe('暂无审批历史')
    empty.unmount()

    const loading = mountDrawer({ historyLoading: true })
    expect(loading.find('.section-loading').text()).toBe('加载中...')
    loading.unmount()
  })

  it('查看流程轨迹 emit trace；modelId 缺失时按钮禁用并提示', async () => {
    const wrapper = mountDrawer({
      history,
      traceDisabled: true,
      traceTip: '缺少流程模型信息，无法查看轨迹'
    })
    const traceButton = wrapper.findAll('.n-button').find((b) => b.text() === '查看流程轨迹')!
    expect(traceButton.attributes('disabled')).toBeDefined()
    expect(wrapper.find('.trace-tip').text()).toContain('缺少流程模型信息')

    await wrapper.setProps({ traceDisabled: false })
    await traceButton.trigger('click')
    expect(wrapper.emitted('trace')).toHaveLength(1)
    wrapper.unmount()
  })

  it('关闭按钮 emit update:show=false', async () => {
    const wrapper = mountDrawer()
    const closeButton = wrapper.findAll('.n-button').find((b) => b.text() === '×')!
    await closeButton.trigger('click')
    expect(wrapper.emitted('update:show')).toEqual([[false]])
    wrapper.unmount()
  })
})
