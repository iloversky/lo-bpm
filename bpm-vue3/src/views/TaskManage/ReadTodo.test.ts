import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, ref } from 'vue'
import { mount } from '@vue/test-utils'
import type { ReadItem } from '@/api/types'

const messageSuccess = vi.fn()
const messageError = vi.fn()
const messageWarning = vi.fn()

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError, warning: messageWarning }),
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
    template: '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'size'],
    emits: ['update:value'],
    template: '<select class="n-select"><option v-for="opt in options" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NTag: {
    name: 'NTag',
    props: ['type', 'size'],
    template: '<span class="n-tag"><slot /></span>'
  }
}))

const markOne = vi.fn()
const markChecked = vi.fn()
const load = vi.fn()
const search = vi.fn()
const reset = vi.fn()
const state = {
  query: reactive({ busKey: '', ccType: '', pageNo: 1, pageSize: 10 }),
  list: ref<ReadItem[]>([]),
  total: ref(0),
  loading: ref(false),
  error: ref<string | null>(null),
  marking: ref(false),
  checkedKeys: ref<Array<string | number>>([]),
  load,
  search,
  reset,
  setPage: vi.fn(),
  setPageSize: vi.fn(),
  markOne,
  markChecked
}

vi.mock('@/composables/useReadList', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/composables/useReadList')>()
  return { ...actual, useReadList: () => state }
})

const openDetail = vi.fn()
const closeDetail = vi.fn()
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
  close: closeDetail,
  goTrace
}

vi.mock('@/composables/useTaskDetail', () => ({
  useTaskDetail: () => detailState
}))

/** 列表壳桩：只渲染插槽，便于断言筛选区与工具栏 */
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

import ReadTodo from './ReadTodo.vue'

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

/** 取操作列渲染出的按钮（原生 vnode 数组） */
function actionButtonsOf(
  wrapper: ReturnType<typeof mount>,
  row: Record<string, unknown>
): Array<{ text: string; onClick?: () => void }> {
  const vnode = columnByTitle(wrapper, '操作').render?.(row) as
    | { children?: unknown }
    | undefined
  const children = vnode?.children
  if (!Array.isArray(children)) return []
  return children.map((child) => {
    const item = child as { props?: { onClick?: () => void }; children?: { default?: () => string } }
    return { text: item.children?.default?.() ?? '', onClick: item.props?.onClick }
  })
}

function mountPage() {
  return mount(ReadTodo, {
    global: {
      stubs: { TaskListShell: TaskListShellStub, TaskDetailDrawer: TaskDetailDrawerStub }
    }
  })
}

async function flush(): Promise<void> {
  await Promise.resolve()
  await Promise.resolve()
}

const readRow: ReadItem = {
  id: 'r1',
  title: '请假申请 / TEST-0001',
  ccType: 'USER',
  ccValue: 'LISI',
  procInstId: '30094',
  nodeId: 'usertask2',
  nodeName: '部门经理审批',
  busKey: 'TEST-0001',
  sender: 'ADMIN',
  readFlag: 'N',
  createTime: '2026-12-19 10:00:00'
}

describe('ReadTodo.vue（U-16 我的待阅）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.list.value = []
    state.total.value = 0
    state.loading.value = false
    state.error.value = null
    state.marking.value = false
    state.checkedKeys.value = []
  })

  it('首屏加载并渲染标题与空态文案，列含勾选列', () => {
    const wrapper = mountPage()

    expect(load).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.shell-title').text()).toBe('我的待阅')
    expect(wrapper.find('.shell-empty').text()).toBe('暂无待阅的记录')
    expect(columnsOf(wrapper)[0].type).toBe('selection')
  })

  it('筛选区含来源下拉、业务单号输入与查询/重置', () => {
    const wrapper = mountPage()

    expect(wrapper.find('.shell-filters .n-select').exists()).toBe(true)
    expect(wrapper.find('.shell-filters .n-input').exists()).toBe(true)
    const texts = wrapper.findAll('.shell-filters button').map((b) => b.text())
    expect(texts).toEqual(['查询', '重置'])
  })

  it('行内「标记已阅」调用 markOne 并提示成功', async () => {
    markOne.mockResolvedValue({ ok: true, count: 1, message: '' })
    const wrapper = mountPage()

    const markButton = actionButtonsOf(wrapper, readRow as unknown as Record<string, unknown>).find(
      (b) => b.text === '标记已阅'
    )
    markButton?.onClick?.()
    await flush()

    expect(markOne).toHaveBeenCalledWith('r1')
    expect(messageSuccess).toHaveBeenCalledWith('已标记为已阅')
  })

  it('标记失败透传中文原因', async () => {
    markOne.mockResolvedValue({ ok: false, count: 0, message: '记录已被他人处理' })
    const wrapper = mountPage()

    const markButton = actionButtonsOf(wrapper, readRow as unknown as Record<string, unknown>).find(
      (b) => b.text === '标记已阅'
    )
    markButton?.onClick?.()
    await flush()

    expect(messageError.mock.calls[0][0]).toBe('记录已被他人处理')
  })

  it('未勾选时点批量：提示先选择且不调接口', async () => {
    const wrapper = mountPage()

    await wrapper.find('.shell-toolbar button').trigger('click')

    expect(messageWarning).toHaveBeenCalledWith('请先选择要标记的记录')
    expect(markChecked).not.toHaveBeenCalled()
  })

  it('勾选后点批量：调用 markChecked 并提示条数', async () => {
    markChecked.mockResolvedValue({ ok: true, count: 2, message: '' })
    state.checkedKeys.value = ['r1', 'r2']
    const wrapper = mountPage()

    await wrapper.find('.shell-toolbar button').trigger('click')

    expect(markChecked).toHaveBeenCalledTimes(1)
    expect(messageSuccess).toHaveBeenCalledWith('已标记 2 条为已阅')
  })

  it('详情按 procInstId 打开抽屉（不带 taskId）', async () => {
    const wrapper = mountPage()

    const detailButton = actionButtonsOf(wrapper, readRow as unknown as Record<string, unknown>).find(
      (b) => b.text === '详情'
    )
    detailButton?.onClick?.()
    await flush()

    expect(openDetail).toHaveBeenCalledTimes(1)
    const arg = openDetail.mock.calls[0][0] as Record<string, unknown>
    expect(arg.procInstId).toBe('30094')
    expect('taskId' in arg).toBe(false)
  })

  it('加载失败时错误文案透传到列表壳', () => {
    state.error.value = '我的待阅列表加载失败'
    const wrapper = mountPage()

    expect(wrapper.find('.shell-error').text()).toBe('我的待阅列表加载失败')
  })
})
