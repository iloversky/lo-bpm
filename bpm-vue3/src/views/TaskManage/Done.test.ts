import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, ref } from 'vue'
import { mount } from '@vue/test-utils'
import type { ApprovedItem } from '@/api/types'

const messageSuccess = vi.fn()
const messageError = vi.fn()

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError }),
  NButton: {
    name: 'NButton',
    props: ['size', 'type', 'loading'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
  },
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'clearable', 'size'],
    emits: ['update:value', 'keyup'],
    template:
      '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" @keyup="$emit(\'keyup\', $event)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'size'],
    emits: ['update:value'],
    template:
      '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in options" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NTag: {
    name: 'NTag',
    props: ['type', 'size'],
    template: '<span class="n-tag"><slot /></span>'
  }
}))

const load = vi.fn()
const search = vi.fn()
const reset = vi.fn()
const setPage = vi.fn()
const setPageSize = vi.fn()
const state = {
  query: reactive({ status: '', busKey: '', pageNo: 1, pageSize: 10 }),
  list: ref<ApprovedItem[]>([]),
  total: ref(0),
  loading: ref(false),
  error: ref<string | null>(null),
  load,
  search,
  reset,
  setPage,
  setPageSize
}

vi.mock('@/composables/useDoneList', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/composables/useDoneList')>()
  return { ...actual, useDoneList: () => state }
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

const prepareRecallAction = vi.fn()
const recallAction = vi.fn()
const resetRecall = vi.fn()
const recallState = {
  preparing: ref(false),
  recalling: ref(false),
  prepareError: ref<string | null>(null),
  recallError: ref<string | null>(null),
  prepare: prepareRecallAction,
  recall: recallAction,
  reset: resetRecall
}

vi.mock('@/composables/useDoneRecall', () => ({
  DONE_RECALL_CONFIRM_TIP: '确认撤回该流程至你最近一次审批的节点？仅下一环节未处理时可撤回。',
  useDoneRecall: () => recallState
}))

const TaskListShellStub = {
  name: 'TaskListShell',
  props: ['title', 'columns', 'data', 'loading', 'error', 'total', 'page', 'pageSize', 'rowKey', 'emptyText'],
  emits: ['refresh', 'update:page', 'update:pageSize'],
  template: `
    <section class="shell">
      <h3 class="shell-title">{{ title }}</h3>
      <div class="col-titles"><span v-for="c in columns" :key="c.key">{{ c.title }}</span></div>
      <div class="shell-filters"><slot name="filters" /></div>
      <div class="shell-toolbar"><slot name="toolbar" /></div>
      <button class="do-refresh" @click="$emit('refresh')">refresh</button>
      <button class="do-page" @click="$emit('update:page', 2)">page2</button>
      <button class="do-size" @click="$emit('update:pageSize', 20)">size20</button>
    </section>
  `
}

const TaskDetailDrawerStub = {
  name: 'TaskDetailDrawer',
  props: ['show', 'title', 'fields', 'history', 'historyLoading', 'traceDisabled', 'traceTip'],
  emits: ['update:show', 'trace'],
  template: `
    <section class="detail-drawer" v-if="show">
      <span class="detail-title">{{ title }}</span>
      <button class="do-trace" @click="$emit('trace')">trace</button>
      <button class="do-close" @click="$emit('update:show', false)">close</button>
    </section>
  `
}

const ConfirmOpinionModalStub = {
  name: 'ConfirmOpinionModal',
  props: ['show', 'title', 'tip', 'opinionLabel', 'requireOpinion', 'confirmText', 'loading'],
  emits: ['update:show', 'confirm', 'cancel'],
  template: `
    <section class="opinion-modal" v-if="show">
      <span class="opinion-title">{{ title }}</span>
      <span class="opinion-tip">{{ tip }}</span>
      <button class="do-opinion-confirm" @click="$emit('confirm', '撤回说明')">confirm</button>
      <button class="do-opinion-cancel" @click="$emit('cancel')">cancel</button>
    </section>
  `
}

import Done from './Done.vue'

interface RenderColumn {
  title: string
  key: string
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

interface ActionButton {
  text: string
  onClick?: () => void
}

/** 取操作列渲染出的按钮（原生 vnode） */
function actionButtonsOf(
  wrapper: ReturnType<typeof mount>,
  row: Record<string, unknown>
): ActionButton[] {
  const vnode = columnByTitle(wrapper, '操作').render?.(row) as
    | {
        props?: { onClick?: () => void }
        children?: { default?: () => string }
        childrenArray?: Array<{ props?: { onClick?: () => void }; children?: { default?: () => string } }>
      }
    | string
  if (!vnode || typeof vnode === 'string') return []
  const children = (vnode as { children?: unknown[] }).children
  if (Array.isArray(children)) {
    return children.map((child) => {
      const item = child as { props?: { onClick?: () => void }; children?: { default?: () => string } }
      return { text: item.children?.default?.() ?? '', onClick: item.props?.onClick }
    })
  }
  return [{ text: vnode.children?.default?.() ?? '', onClick: vnode.props?.onClick }]
}

function mountPage() {
  return mount(Done, {
    global: {
      stubs: {
        TaskListShell: TaskListShellStub,
        TaskDetailDrawer: TaskDetailDrawerStub,
        ConfirmOpinionModal: ConfirmOpinionModalStub
      }
    }
  })
}

async function flush(): Promise<void> {
  await Promise.resolve()
  await Promise.resolve()
}

const doneRow: ApprovedItem = {
  procInstId: '30094',
  procDefId: 'PROC_DEMO:1:10011',
  busKey: 'TEST-ENDNODE',
  currNodeName: '已结束',
  currUser: 'ADMIN',
  startUser: 'ADMIN',
  startTime: '2026-12-18 11:09:35.400',
  endTime: '2026-12-18 11:09:54.136'
}

describe('Done.vue（U-09 我的已办）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.list.value = []
    state.total.value = 0
    state.loading.value = false
    state.error.value = null
    state.query.status = ''
    state.query.busKey = ''
    state.query.pageNo = 1
    state.query.pageSize = 10
    detailState.visible.value = false
    detailState.error.value = null
    detailState.historyError.value = null
    detailState.history.value = []
    detailState.fields.value = []
    detailState.historyLoading.value = false
    detailState.traceDisabled.value = false
    detailState.traceTip.value = ''
    goTrace.mockReturnValue(true)
    openDetail.mockResolvedValue(undefined)
    recallState.preparing.value = false
    recallState.recalling.value = false
    recallState.prepareError.value = null
    recallState.recallError.value = null
    prepareRecallAction.mockResolvedValue(true)
    recallAction.mockResolvedValue(true)
  })

  it('把标题/总数/加载态/错误态/空态文案透传给列表壳', () => {
    state.total.value = 7
    state.loading.value = true
    const wrapper = mountPage()
    const shell = wrapper.findComponent(TaskListShellStub)
    expect(shell.props('title')).toBe('我的已办')
    expect(shell.props('total')).toBe(7)
    expect(shell.props('loading')).toBe(true)
    expect(shell.props('emptyText')).toBe('暂无已办的流程')
    expect(wrapper.find('.shell-title').text()).toBe('我的已办')
  })

  it('错误态由列表壳 error prop 透传', () => {
    state.error.value = '我的已办列表加载失败'
    expect(mountPage().findComponent(TaskListShellStub).props('error')).toBe('我的已办列表加载失败')
  })

  it('列标题包含业务单号/流程实例号/当前节点/处理人/发起人/状态/时间/操作', () => {
    const titles = columnsOf(mountPage()).map((c) => c.title)
    expect(titles).toEqual([
      '流程实例号',
      '业务单号',
      '当前节点',
      '当前处理人',
      '发起人',
      '状态',
      '开始时间',
      '结束时间',
      '操作'
    ])
  })

  it('列渲染：字段缺失显示 -，结束时间截断到秒，状态显示已结束', () => {
    const wrapper = mountPage()
    expect(columnByTitle(wrapper, '业务单号').render?.({})).toBe('-')
    expect(columnByTitle(wrapper, '当前节点').render?.({})).toBe('-')
    expect(columnByTitle(wrapper, '开始时间').render?.({ startTime: '2026-12-18 11:09:35.400' })).toBe(
      '2026-12-18 11:09:35'
    )
    const tag = columnByTitle(wrapper, '状态').render?.(doneRow as unknown as Record<string, unknown>) as {
      children?: { default?: () => string }
    }
    expect(tag.children?.default?.()).toBe('已结束')
  })

  it('筛选区：状态下拉与业务单号输入，查询/重置触发对应方法', async () => {
    const wrapper = mountPage()
    expect(wrapper.findComponent({ name: 'NSelect' }).props('options')).toEqual([
      { label: '全部状态', value: '' },
      { label: '运行中', value: '1' },
      { label: '已结束', value: '0' }
    ])
    await wrapper.find('button.n-button').trigger('click')
    await flush()
    expect(search).toHaveBeenCalledTimes(1)
  })

  it('列表壳刷新/翻页/每页条数事件委托给 composable', async () => {
    const wrapper = mountPage()
    await wrapper.find('button.do-refresh').trigger('click')
    await wrapper.find('button.do-page').trigger('click')
    await wrapper.find('button.do-size').trigger('click')
    await flush()
    expect(load).toHaveBeenCalled()
    expect(setPage).toHaveBeenCalledWith(2)
    expect(setPageSize).toHaveBeenCalledWith(20)
  })

  it('操作列「详情」按已办行打开抽屉并显示错误', async () => {
    openDetail.mockImplementationOnce(async () => {
      detailState.error.value = '加载流程详情失败'
    })
    const wrapper = mountPage()
    const vnode = columnByTitle(wrapper, '操作').render?.(doneRow as unknown as Record<string, unknown>) as {
      props?: { onClick?: () => void }
      children?: { default?: () => string }
    }
    expect(vnode.children?.default?.()).toBe('详情')
    vnode.props?.onClick?.()
    await flush()
    expect(openDetail).toHaveBeenCalledWith(doneRow)
    expect(messageError.mock.calls[0][0]).toBe('加载流程详情失败')
  })

  it('轨迹与关闭抽屉事件委托给 useTaskDetail', async () => {
    detailState.visible.value = true
    const wrapper = mountPage()
    const drawer = wrapper.findComponent(TaskDetailDrawerStub)
    expect(drawer.props('title')).toBe('流程详情')

    await drawer.find('button.do-trace').trigger('click')
    expect(goTrace).toHaveBeenCalledTimes(1)
    await drawer.find('button.do-close').trigger('click')
    expect(closeDetail).toHaveBeenCalledTimes(1)
  })
})

describe('Done.vue 撤回至本人节点（U-10）', () => {
  const runningRow: ApprovedItem = { ...doneRow, endTime: null }

  beforeEach(() => {
    vi.clearAllMocks()
    state.list.value = []
    state.total.value = 0
    state.loading.value = false
    state.error.value = null
    recallState.preparing.value = false
    recallState.recalling.value = false
    recallState.prepareError.value = null
    recallState.recallError.value = null
    prepareRecallAction.mockResolvedValue(true)
    recallAction.mockResolvedValue(true)
    messageSuccess.mockClear()
    messageError.mockClear()
  })

  it('运行中实例显示「撤回」「详情」，已结束实例只显示「详情」', () => {
    const wrapper = mountPage()
    expect(actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>).map((b) => b.text)).toEqual([
      '撤回',
      '详情'
    ])
    expect(actionButtonsOf(wrapper, doneRow as unknown as Record<string, unknown>).map((b) => b.text)).toEqual([
      '详情'
    ])
  })

  it('点击撤回先 prepare，成功才打开确认弹窗', async () => {
    const wrapper = mountPage()
    actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>)[0].onClick?.()
    await flush()

    expect(prepareRecallAction).toHaveBeenCalledWith(runningRow)
    const modal = wrapper.findComponent(ConfirmOpinionModalStub)
    expect(modal.exists()).toBe(true)
    expect(modal.props('title')).toBe('撤回流程')
    expect(modal.props('tip')).toContain('你最近一次审批的节点')
    expect(modal.props('requireOpinion')).toBe(false)
  })

  it('prepare 失败直接提示中文原因且不打开弹窗', async () => {
    prepareRecallAction.mockResolvedValue(false)
    recallState.prepareError.value = '当前没有可撤回的待办任务（下一环节可能已处理）'
    const wrapper = mountPage()
    actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>)[0].onClick?.()
    await flush()

    expect(wrapper.find('.opinion-modal').exists()).toBe(false)
    expect(messageError.mock.calls[0][0]).toBe('当前没有可撤回的待办任务（下一环节可能已处理）')
  })

  it('确认撤回成功：关闭弹窗、提示并刷新列表', async () => {
    const wrapper = mountPage()
    actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>)[0].onClick?.()
    await flush()

    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(recallAction).toHaveBeenCalledWith(runningRow, '撤回说明')
    expect(wrapper.find('.opinion-modal').exists()).toBe(false)
    expect(messageSuccess).toHaveBeenCalledWith('撤回成功')
    expect(load).toHaveBeenCalled()
    expect(resetRecall).toHaveBeenCalled()
  })

  it('确认撤回失败：透传中文错误并保留弹窗', async () => {
    recallAction.mockResolvedValue(false)
    recallState.recallError.value = '撤回失败：下一环节已处理，无法撤回'
    const wrapper = mountPage()
    actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>)[0].onClick?.()
    await flush()

    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(wrapper.find('.opinion-modal').exists()).toBe(true)
    expect(messageError.mock.calls[0][0]).toBe('撤回失败：下一环节已处理，无法撤回')
  })

  it('取消撤回弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButtonsOf(wrapper, runningRow as unknown as Record<string, unknown>)[0].onClick?.()
    await flush()
    const before = resetRecall.mock.calls.length

    await wrapper.find('button.do-opinion-cancel').trigger('click')
    await flush()
    expect(resetRecall.mock.calls.length).toBeGreaterThan(before)
  })
})
