import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, ref } from 'vue'
import { mount } from '@vue/test-utils'
import type { ReadItem } from '@/api/types'

const messageError = vi.fn()

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: vi.fn(), error: messageError, warning: vi.fn() }),
  NButton: {
    name: 'NButton',
    props: ['size', 'type', 'loading', 'secondary', 'disabled'],
    emits: ['click'],
    template: '<button class="n-button" @click="$emit(\'click\')"><slot /></button>'
  },
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'clearable', 'size'],
    emits: ['update:value', 'keyup'],
    template: '<input class="n-input" :value="value" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'size'],
    emits: ['update:value'],
    template: '<select class="n-select"><option v-for="opt in options" :key="opt.value">{{ opt.label }}</option></select>'
  },
  NTag: {
    name: 'NTag',
    props: ['type', 'size'],
    template: '<span class="n-tag"><slot /></span>'
  }
}))

const load = vi.fn()
const state = {
  query: reactive({ busKey: '', ccType: '', pageNo: 1, pageSize: 10 }),
  list: ref<ReadItem[]>([]),
  total: ref(0),
  loading: ref(false),
  error: ref<string | null>(null),
  load,
  search: vi.fn(),
  reset: vi.fn(),
  setPage: vi.fn(),
  setPageSize: vi.fn()
}

vi.mock('@/composables/useReadList', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/composables/useReadList')>()
  return { ...actual, useReadList: () => state }
})

const openDetail = vi.fn()
const goTrace = vi.fn(() => true)
const detailState = {
  visible: ref(false),
  historyLoading: ref(false),
  history: ref<unknown[]>([]),
  fields: ref<unknown[]>([]),
  error: ref<string | null>(null),
  historyError: ref<string | null>(null),
  traceDisabled: ref(false),
  traceTip: ref(''),
  open: openDetail,
  close: vi.fn(),
  goTrace
}

vi.mock('@/composables/useTaskDetail', () => ({
  useTaskDetail: () => detailState
}))

const TaskListShellStub = {
  name: 'TaskListShell',
  props: [
    'title',
    'columns',
    'data',
    'loading',
    'error',
    'total',
    'page',
    'pageSize',
    'rowKey',
    'emptyText',
    'checkedRowKeys'
  ],
  emits: ['refresh', 'update:page', 'update:pageSize', 'update:checkedRowKeys'],
  template: `
    <section class="shell">
      <h3 class="shell-title">{{ title }}</h3>
      <span class="shell-error">{{ error }}</span>
      <span class="shell-empty">{{ emptyText }}</span>
      <div class="shell-filters"><slot name="filters" /></div>
      <div class="shell-toolbar"><slot name="toolbar" /></div>
    </section>
  `
}

const TaskDetailDrawerStub = {
  name: 'TaskDetailDrawer',
  props: ['show', 'title', 'fields', 'history', 'historyLoading', 'traceDisabled', 'traceTip'],
  emits: ['update:show', 'trace'],
  template: '<section class="detail-drawer" v-if="show"><span class="detail-title">{{ title }}</span></section>'
}

import ReadDone from './ReadDone.vue'

interface RenderColumn {
  title?: string
  key?: string
  type?: string
  render?: (row: Record<string, unknown>) => unknown
}

function columnsOf(wrapper: ReturnType<typeof mount>): RenderColumn[] {
  return wrapper.findComponent(TaskListShellStub).props('columns') as RenderColumn[]
}

function columnByTitle(wrapper: ReturnType<typeof mount>, title: string): RenderColumn {
  const column = columnsOf(wrapper).find((c) => c.title === title)
  if (!column) throw new Error(`未找到列：${title}`)
  return column
}

/** 取操作列渲染出的按钮（单个按钮时为原生 vnode） */
function actionButtonOf(
  wrapper: ReturnType<typeof mount>,
  row: Record<string, unknown>
): { text: string; onClick?: () => void } {
  const vnode = columnByTitle(wrapper, '操作').render?.(row) as
    | { props?: { onClick?: () => void }; children?: { default?: () => string } }
    | undefined
  return { text: vnode?.children?.default?.() ?? '', onClick: vnode?.props?.onClick }
}

function mountPage() {
  return mount(ReadDone, {
    global: {
      stubs: { TaskListShell: TaskListShellStub, TaskDetailDrawer: TaskDetailDrawerStub }
    }
  })
}

const readRow: ReadItem = {
  id: 'r2',
  title: '请假申请 / TEST-0002',
  ccType: 'ROLE',
  procInstId: '30095',
  nodeName: '部门经理审批',
  busKey: 'TEST-0002',
  sender: 'ADMIN',
  readFlag: 'Y',
  createTime: '2026-12-19 10:00:00',
  readTime: '2026-12-19 11:00:00'
}

describe('ReadDone.vue（U-17 我的已阅）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.list.value = []
    state.error.value = null
  })

  it('首屏加载并渲染标题与空态文案', () => {
    const wrapper = mountPage()

    expect(load).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.shell-title').text()).toBe('我的已阅')
    expect(wrapper.find('.shell-empty').text()).toBe('暂无已阅的记录')
  })

  it('只读列：无勾选列、有已阅时间列、无工具栏', () => {
    const wrapper = mountPage()
    const columns = columnsOf(wrapper)

    expect(columns.some((c) => c.type === 'selection')).toBe(false)
    expect(columns.map((c) => c.title)).toContain('已阅时间')
    expect(wrapper.find('.shell-toolbar button').exists()).toBe(false)
  })

  it('时间列展示到秒，空值显示 -', () => {
    const wrapper = mountPage()
    const column = columnByTitle(wrapper, '已阅时间')

    expect(column.render?.(readRow as unknown as Record<string, unknown>)).toBe('2026-12-19 11:00:00')
    expect(column.render?.({ readTime: null })).toBe('-')
  })

  it('详情按 procInstId 打开抽屉（不带 taskId）', async () => {
    const wrapper = mountPage()

    actionButtonOf(wrapper, readRow as unknown as Record<string, unknown>).onClick?.()
    await Promise.resolve()

    expect(openDetail).toHaveBeenCalledTimes(1)
    const arg = openDetail.mock.calls[0][0] as Record<string, unknown>
    expect(arg.procInstId).toBe('30095')
    expect('taskId' in arg).toBe(false)
  })

  it('加载失败时错误文案透传到列表壳', () => {
    state.error.value = '我的已阅列表加载失败'
    const wrapper = mountPage()

    expect(wrapper.find('.shell-error').text()).toBe('我的已阅列表加载失败')
  })
})
