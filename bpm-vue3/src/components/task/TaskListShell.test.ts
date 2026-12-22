import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

/** mock Naive UI 为轻量标签，专注验证壳的逻辑与事件转发 */
vi.mock('naive-ui', () => ({
  NCard: {
    name: 'NCard',
    props: ['title', 'bordered'],
    template: '<section class="n-card"><h3 v-if="title">{{ title }}</h3><slot /></section>'
  },
  NSpace: { name: 'NSpace', template: '<div class="n-space"><slot /></div>' },
  NButton: {
    name: 'NButton',
    props: ['size', 'loading'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
  },
  NDataTable: {
    name: 'NDataTable',
    props: ['columns', 'data', 'loading', 'rowKey', 'bordered', 'singleLine'],
    template: '<div class="n-data-table"><slot name="empty" /></div>'
  },
  NEmpty: {
    name: 'NEmpty',
    props: ['description'],
    template: '<div class="n-empty">{{ description }}</div>'
  },
  NPagination: {
    name: 'NPagination',
    props: ['page', 'pageSize', 'itemCount', 'pageSizes', 'showSizePicker'],
    template: '<div class="n-pagination"></div>'
  }
}))

import TaskListShell from './TaskListShell.vue'

const columns = [{ title: '业务单号', key: 'busKey' }]
const data = [{ busKey: 'B001' }]

function mountShell(props: Record<string, unknown> = {}) {
  return mount(TaskListShell, {
    props: {
      title: '我的待办',
      columns,
      data,
      total: 1,
      page: 1,
      pageSize: 10,
      rowKey: (row: Record<string, unknown>) => String(row.busKey),
      ...props
    },
    slots: {
      filters: '<input class="filter-slot" />',
      toolbar: '<button class="toolbar-slot">操作</button>'
    }
  })
}

describe('TaskListShell 任务列表壳', () => {
  it('渲染标题、筛选/工具栏插槽与刷新按钮', () => {
    const wrapper = mountShell()
    expect(wrapper.find('h3').text()).toBe('我的待办')
    expect(wrapper.find('.filter-slot').exists()).toBe(true)
    expect(wrapper.find('.toolbar-slot').exists()).toBe(true)
    expect(wrapper.find('.n-data-table').exists()).toBe(true)
    expect(wrapper.findAll('.n-button').some((b) => b.text() === '刷新')).toBe(true)
    wrapper.unmount()
  })

  it('点击刷新按钮 emit refresh', async () => {
    const wrapper = mountShell()
    const refreshButton = wrapper.findAll('.n-button').find((b) => b.text() === '刷新')
    await refreshButton!.trigger('click')
    expect(wrapper.emitted('refresh')).toHaveLength(1)
    wrapper.unmount()
  })

  it('分页组件转发 update:page / update:pageSize 事件', async () => {
    const wrapper = mountShell()
    const pagination = wrapper.findComponent({ name: 'NPagination' })
    expect(pagination.props('itemCount')).toBe(1)
    await pagination.vm.$emit('update:page', 2)
    await pagination.vm.$emit('update:pageSize', 20)
    expect(wrapper.emitted('update:page')).toEqual([[2]])
    expect(wrapper.emitted('update:pageSize')).toEqual([[20]])
    wrapper.unmount()
  })

  it('error 非空时展示错误态并隐藏表格', () => {
    const wrapper = mountShell({ error: '待办列表加载失败' })
    expect(wrapper.find('[role="alert"]').text()).toBe('待办列表加载失败')
    expect(wrapper.find('.n-data-table').exists()).toBe(false)
    wrapper.unmount()
  })

  it('空数据时通过 NEmpty 展示自定义空态文案', () => {
    const wrapper = mountShell({ data: [], emptyText: '没有符合条件的任务' })
    expect(wrapper.find('.n-empty').text()).toBe('没有符合条件的任务')
    wrapper.unmount()
  })
})
