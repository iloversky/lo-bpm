import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, ref } from 'vue'
import { mount } from '@vue/test-utils'
import type { StartedItem } from '@/api/types'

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

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ username: 'ADMIN' })
}))

const load = vi.fn()
const search = vi.fn()
const reset = vi.fn()
const setPage = vi.fn()
const setPageSize = vi.fn()
const state = {
  query: reactive({ status: '', busKey: '', pageNo: 1, pageSize: 10 }),
  list: ref<StartedItem[]>([]),
  total: ref(0),
  loading: ref(false),
  error: ref<string | null>(null),
  load,
  search,
  reset,
  setPage,
  setPageSize
}

vi.mock('@/composables/useStartedList', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/composables/useStartedList')>()
  return { ...actual, useStartedList: () => state }
})

const loadProcessDefs = vi.fn()
const startAction = vi.fn()
const resetStart = vi.fn()
const startState = {
  starting: ref(false),
  loadingDefs: ref(false),
  defsError: ref<string | null>(null),
  startError: ref<string | null>(null),
  processOptions: ref([{ label: '测试流程demo（v1）', value: 'PROC_DEMO' }]),
  loadProcessDefs,
  start: startAction,
  reset: resetStart
}

vi.mock('@/composables/useTaskStart', () => ({
  useTaskStart: () => startState
}))

const terminateAction = vi.fn()
const resetTerminate = vi.fn()
const terminateState = {
  terminating: ref(false),
  terminateError: ref<string | null>(null),
  terminate: terminateAction,
  reset: resetTerminate
}

vi.mock('@/composables/useStartedTerminate', () => ({
  useStartedTerminate: () => terminateState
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

vi.mock('@/composables/useStartedRecall', () => ({
  RECALL_CONFIRM_TIP:
    '确认撤回该流程至发起人节点？仅下一环节未处理时可撤回，下一环节已处理时将撤回失败。',
  useStartedRecall: () => recallState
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

const StartProcModalStub = {
  name: 'StartProcModal',
  props: [
    'show',
    'title',
    'loading',
    'processOptions',
    'processesLoading',
    'processesError',
    'defaultNextUser',
    'confirmText'
  ],
  emits: ['update:show', 'confirm', 'cancel'],
  template: `
    <section class="start-modal" v-if="show">
      <button class="do-start-confirm" @click="$emit('confirm', { procDefKey: 'PROC_DEMO', busKey: 'BX-NEW', variables: { nextUser: 'ADMIN' } })">confirm</button>
      <button class="do-start-cancel" @click="$emit('cancel')">cancel</button>
    </section>
  `
}

const ConfirmOpinionModalStub = {
  name: 'ConfirmOpinionModal',
  props: [
    'show',
    'title',
    'loading',
    'tip',
    'opinionLabel',
    'opinionPlaceholder',
    'requireOpinion',
    'confirmText',
    'confirmType'
  ],
  emits: ['update:show', 'confirm', 'cancel'],
  template: `
    <section class="opinion-modal" v-if="show">
      <span class="opinion-title">{{ title }}</span>
      <button class="do-opinion-confirm" @click="$emit('confirm', '不再需要')">confirm</button>
      <button class="do-opinion-cancel" @click="$emit('cancel')">cancel</button>
    </section>
  `
}

import Started from './Started.vue'

interface RenderColumn {
  title: string
  key: string
  render?: (row: Record<string, unknown>) => unknown
}

function columnsOf(wrapper: ReturnType<typeof mount>): RenderColumn[] {
  return wrapper.findComponent(TaskListShellStub).props('columns') as RenderColumn[]
}

/** 活动列（U-13/U-14 加入操作列后按标题取） */
function columnByTitle(wrapper: ReturnType<typeof mount>, title: string): RenderColumn {
  const column = columnsOf(wrapper).find((c) => c.title === title)
  if (!column) throw new Error(`未找到列：${title}`)
  return column
}

function mountPage() {
  return mount(Started, {
    global: {
      stubs: {
        TaskListShell: TaskListShellStub,
        StartProcModal: StartProcModalStub,
        ConfirmOpinionModal: ConfirmOpinionModalStub
      }
    }
  })
}

function buttonByText(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('button.n-button').find((b) => b.text() === text)
  if (!button) throw new Error(`未找到按钮：${text}`)
  return button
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
  const column = columnByTitle(wrapper, '操作')
  const vnode = column.render?.(row) as
    | {
        children?: Array<{ props?: { onClick?: () => void }; children?: { default?: () => string } }>
      }
    | string
  if (!vnode || typeof vnode === 'string') return []
  return (vnode.children ?? []).map((child) => ({
    text: child.children?.default?.() ?? '',
    onClick: child.props?.onClick
  }))
}

function actionButton(
  wrapper: ReturnType<typeof mount>,
  row: Record<string, unknown>,
  label: string
): ActionButton {
  const button = actionButtonsOf(wrapper, row).find((b) => b.text === label)
  if (!button) throw new Error(`未找到操作按钮：${label}`)
  return button
}

/** 按标题找当前已渲染的确认弹窗 */
function opinionModalByTitle(wrapper: ReturnType<typeof mount>, title: string) {
  return (
    wrapper.findAll('.opinion-modal').find((m) => m.find('.opinion-title').text() === title) ?? null
  )
}

describe('Started.vue 我的发起列表页（U-11）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.query.status = ''
    state.query.busKey = ''
    state.query.pageNo = 1
    state.query.pageSize = 10
    state.list.value = []
    state.total.value = 0
    state.loading.value = false
    state.error.value = null
    startState.starting.value = false
    startState.loadingDefs.value = false
    startState.defsError.value = null
    startState.startError.value = null
    terminateState.terminating.value = false
    terminateState.terminateError.value = null
    recallState.preparing.value = false
    recallState.recalling.value = false
    recallState.prepareError.value = null
    recallState.recallError.value = null
    loadProcessDefs.mockResolvedValue(undefined)
    startAction.mockResolvedValue(true)
    terminateAction.mockResolvedValue(true)
    prepareRecallAction.mockResolvedValue(true)
    recallAction.mockResolvedValue(true)
  })

  it('首屏挂载触发一次加载', () => {
    mountPage()
    expect(load).toHaveBeenCalledTimes(1)
  })

  it('把状态透传给列表壳：标题/总数/分页/空态文案/加载态', () => {
    state.total.value = 6
    state.loading.value = true
    const wrapper = mountPage()
    const shell = wrapper.findComponent(TaskListShellStub)
    expect(shell.props('title')).toBe('我的发起')
    expect(shell.props('total')).toBe(6)
    expect(shell.props('page')).toBe(1)
    expect(shell.props('pageSize')).toBe(10)
    expect(shell.props('loading')).toBe(true)
    expect(shell.props('emptyText')).toBe('暂无发起的流程')
    expect(typeof shell.props('rowKey')).toBe('function')
    expect(shell.props('rowKey')({ procInstId: '25099' })).toBe('25099')
  })

  it('列定义覆盖流程名称/业务单号/当前节点/当前处理人/状态/开始时间/结束时间', () => {
    const wrapper = mountPage()
    expect(columnsOf(wrapper).map((c) => c.title)).toEqual([
      '流程名称',
      '业务单号',
      '当前节点',
      '当前处理人',
      '状态',
      '开始时间',
      '结束时间',
      '操作'
    ])
    const columns = columnsOf(wrapper)
    expect(columns[0].render?.({ procName: '测试流程' })).toBe('测试流程')
    expect(columns[0].render?.({ procName: null })).toBe('-')
    expect(columns[1].render?.({ busKey: 'BX-1' })).toBe('BX-1')
    expect(columns[1].render?.({ busKey: '' })).toBe('-')
    expect(columns[2].render?.({ curNode: '直线领导审批' })).toBe('直线领导审批')
    expect(columns[3].render?.({ currUser: 'ZHANGSAN' })).toBe('ZHANGSAN')
    expect(columns[3].render?.({ currUser: null })).toBe('-')
    expect(columns[5].render?.({ startTime: '2026-12-18 09:23:54.97' })).toBe('2026-12-18 09:23:54')
    expect(columns[5].render?.({ startTime: null })).toBe('-')
    expect(columns[6].render?.({ endTime: '2026-12-18 09:24:49.492' })).toBe('2026-12-18 09:24:49')
    expect(columns[6].render?.({ endTime: null })).toBe('-')
  })

  it('状态列：运行中展示 success 标签与“运行中”，已结束展示 default 与“已结束”', () => {
    const wrapper = mountPage()
    const status = columnByTitle(wrapper, '状态')
    const running = status.render?.({ runStat: '1' }) as {
      props: { type: string }
      children: { default: () => string }
    }
    expect(running.props.type).toBe('success')
    expect(running.children.default()).toBe('运行中')

    const ended = status.render?.({ runStat: '0' }) as {
      props: { type: string }
      children: { default: () => string }
    }
    expect(ended.props.type).toBe('default')
    expect(ended.children.default()).toBe('已结束')
  })

  it('状态下拉绑定查询状态，切换后更新 query.status', async () => {
    const wrapper = mountPage()
    const select = wrapper.find('select.n-select')
    await select.setValue('1')
    expect(state.query.status).toBe('1')

    await select.setValue('0')
    expect(state.query.status).toBe('0')

    await select.setValue('')
    expect(state.query.status).toBe('')
  })

  it('业务单号输入绑定查询，回车触发 search', async () => {
    const wrapper = mountPage()
    const input = wrapper.find('input.n-input')
    await input.setValue('RECALL')
    expect(state.query.busKey).toBe('RECALL')
    await input.trigger('keyup.enter')
    expect(search).toHaveBeenCalled()
  })

  it('查询/重置按钮分别触发 search/reset', async () => {
    const wrapper = mountPage()
    await buttonByText(wrapper, '查询').trigger('click')
    expect(search).toHaveBeenCalled()
    await buttonByText(wrapper, '重置').trigger('click')
    expect(reset).toHaveBeenCalled()
  })

  it('列表壳刷新与分页事件接回 composable', async () => {
    const wrapper = mountPage()
    const shell = wrapper.findComponent(TaskListShellStub)
    await shell.find('button.do-refresh').trigger('click')
    expect(load).toHaveBeenCalled()
    await shell.find('button.do-page').trigger('click')
    expect(setPage).toHaveBeenCalledWith(2)
    await shell.find('button.do-size').trigger('click')
    expect(setPageSize).toHaveBeenCalledWith(20)
  })

  it('错误态由列表壳 error prop 透传显示', () => {
    state.error.value = '我的发起列表加载失败'
    const wrapper = mountPage()
    expect(wrapper.findComponent(TaskListShellStub).props('error')).toBe('我的发起列表加载失败')
  })

  // ===== U-12 启动流程 =====

  it('工具栏提供「启动流程」按钮；点击打开弹窗、重置并加载已部署流程', async () => {
    const wrapper = mountPage()
    expect(wrapper.find('.start-modal').exists()).toBe(false)

    await buttonByText(wrapper, '启动流程').trigger('click')

    expect(resetStart).toHaveBeenCalled()
    expect(loadProcessDefs).toHaveBeenCalled()
    expect(wrapper.find('.start-modal').exists()).toBe(true)
    const modal = wrapper.findComponent(StartProcModalStub)
    expect(modal.props('defaultNextUser')).toBe('ADMIN')
    expect(modal.props('processOptions')).toEqual([{ label: '测试流程demo（v1）', value: 'PROC_DEMO' }])
  })

  it('启动成功：关闭弹窗、复位、提示“流程启动成功”并重置列表回到第一页', async () => {
    startAction.mockResolvedValue(true)
    const wrapper = mountPage()
    await buttonByText(wrapper, '启动流程').trigger('click')
    await wrapper.find('button.do-start-confirm').trigger('click')
    await flush()

    expect(startAction).toHaveBeenCalledWith({
      procDefKey: 'PROC_DEMO',
      busKey: 'BX-NEW',
      variables: { nextUser: 'ADMIN' }
    })
    expect(messageSuccess).toHaveBeenCalledWith('流程启动成功')
    expect(resetStart).toHaveBeenCalled()
    expect(reset).toHaveBeenCalled()
    expect(wrapper.find('.start-modal').exists()).toBe(false)
  })

  it('启动失败：透传中文错误、弹窗保留、不刷新列表', async () => {
    startAction.mockResolvedValue(false)
    startState.startError.value = 'Unknown property used in expression: ${nextUser}'
    const wrapper = mountPage()
    await buttonByText(wrapper, '启动流程').trigger('click')
    const resetCalls = reset.mock.calls.length
    await wrapper.find('button.do-start-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      'Unknown property used in expression: ${nextUser}',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(reset).toHaveBeenCalledTimes(resetCalls)
    expect(wrapper.find('.start-modal').exists()).toBe(true)
  })

  it('取消启动弹窗触发 reset', async () => {
    const wrapper = mountPage()
    await buttonByText(wrapper, '启动流程').trigger('click')
    await wrapper.find('button.do-start-cancel').trigger('click')

    expect(resetStart).toHaveBeenCalled()
  })

  // ===== U-13 终止流程 =====

  it('操作列：运行中实例显示「撤回」「终止」按钮，已结束实例显示 -', () => {
    const wrapper = mountPage()
    expect(actionButtonsOf(wrapper, { procInstId: '27501', runStat: '1' }).map((b) => b.text)).toEqual([
      '撤回',
      '终止'
    ])
    expect(columnByTitle(wrapper, '操作').render?.({ procInstId: '25099', runStat: '0' })).toBe('-')
  })

  it('点击终止打开确认弹窗（标题“终止流程”，原因必填）', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1' }, '终止').onClick?.()
    await flush()

    expect(resetTerminate).toHaveBeenCalled()
    const modal = opinionModalByTitle(wrapper, '终止流程')
    expect(modal).not.toBeNull()
    const component = wrapper.findAllComponents(ConfirmOpinionModalStub)[0]
    expect(component.props('requireOpinion')).toBe(true)
    expect(component.props('opinionLabel')).toBe('终止原因')
    expect(component.props('confirmType')).toBe('error')
  })

  it('终止成功：关闭弹窗、复位、提示“流程已终止”并刷新列表', async () => {
    terminateAction.mockResolvedValue(true)
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1' }, '终止').onClick?.()
    await flush()
    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(terminateAction).toHaveBeenCalledWith(
      expect.objectContaining({ procInstId: '27501' }),
      '不再需要'
    )
    expect(messageSuccess).toHaveBeenCalledWith('流程已终止')
    expect(resetTerminate).toHaveBeenCalled()
    expect(load).toHaveBeenCalled()
    expect(opinionModalByTitle(wrapper, '终止流程')).toBeNull()
  })

  it('终止失败：透传中文错误、弹窗保留、不刷新列表', async () => {
    terminateAction.mockResolvedValue(false)
    terminateState.terminateError.value = '流程已结束，无法终止'
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1' }, '终止').onClick?.()
    await flush()
    const loadCalls = load.mock.calls.length
    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      '流程已结束，无法终止',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(load).toHaveBeenCalledTimes(loadCalls)
    expect(opinionModalByTitle(wrapper, '终止流程')).not.toBeNull()
  })

  it('取消终止弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1' }, '终止').onClick?.()
    await flush()
    const before = resetTerminate.mock.calls.length
    await wrapper.find('button.do-opinion-cancel').trigger('click')

    expect(resetTerminate.mock.calls.length).toBeGreaterThan(before)
  })

  // ===== U-14 撤回流程 =====

  it('点击撤回先 prepare 审批历史，成功打开“撤回流程”确认弹窗（说明非必填）', async () => {
    const wrapper = mountPage()
    const row = { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }
    const resetBefore = resetRecall.mock.calls.length
    actionButton(wrapper, row, '撤回').onClick?.()
    await flush()

    expect(resetRecall.mock.calls.length).toBeGreaterThan(resetBefore)
    expect(prepareRecallAction).toHaveBeenCalledWith(expect.objectContaining({ procInstId: '27501' }))
    expect(opinionModalByTitle(wrapper, '撤回流程')).not.toBeNull()

    const modal = wrapper
      .findAllComponents(ConfirmOpinionModalStub)
      .find((c) => c.props('title') === '撤回流程')
    expect(modal).toBeDefined()
    expect(modal?.props('tip')).toBe(
      '确认撤回该流程至发起人节点？仅下一环节未处理时可撤回，下一环节已处理时将撤回失败。'
    )
    expect(modal?.props('opinionLabel')).toBe('撤回说明')
    expect(modal?.props('requireOpinion')).toBe(false)
    expect(modal?.props('confirmText')).toBe('确认撤回')
    expect(modal?.props('confirmType')).toBe('primary')
  })

  it('prepare 失败：不打开弹窗，提示中文原因', async () => {
    prepareRecallAction.mockResolvedValue(false)
    recallState.prepareError.value = '当前没有可撤回的待办任务（下一环节可能已处理）'
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }, '撤回').onClick?.()
    await flush()

    expect(opinionModalByTitle(wrapper, '撤回流程')).toBeNull()
    expect(messageError).toHaveBeenCalledWith(
      '当前没有可撤回的待办任务（下一环节可能已处理）',
      expect.objectContaining({ keepAliveOnHover: true })
    )
  })

  it('撤回成功：调 recall、提示“撤回成功”、复位并刷新列表', async () => {
    recallAction.mockResolvedValue(true)
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }, '撤回').onClick?.()
    await flush()
    const resetBefore = resetRecall.mock.calls.length
    const loadBefore = load.mock.calls.length
    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(recallAction).toHaveBeenCalledWith(
      expect.objectContaining({ procInstId: '27501', startUser: 'ADMIN' }),
      '不再需要'
    )
    expect(messageSuccess).toHaveBeenCalledWith('撤回成功')
    expect(resetRecall.mock.calls.length).toBeGreaterThan(resetBefore)
    expect(load.mock.calls.length).toBeGreaterThan(loadBefore)
    expect(opinionModalByTitle(wrapper, '撤回流程')).toBeNull()
  })

  it('撤回失败：透传中文错误、弹窗保留、不刷新列表', async () => {
    recallAction.mockResolvedValue(false)
    recallState.recallError.value = '撤回失败：下一环节已处理，无法撤回'
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }, '撤回').onClick?.()
    await flush()
    const loadCalls = load.mock.calls.length
    await wrapper.find('button.do-opinion-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      '撤回失败：下一环节已处理，无法撤回',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(load).toHaveBeenCalledTimes(loadCalls)
    expect(opinionModalByTitle(wrapper, '撤回流程')).not.toBeNull()
  })

  it('取消撤回弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }, '撤回').onClick?.()
    await flush()
    const before = resetRecall.mock.calls.length
    await wrapper.find('button.do-opinion-cancel').trigger('click')

    expect(resetRecall.mock.calls.length).toBeGreaterThan(before)
  })
})

/** 等待几轮微任务，覆盖确认按钮内 await 链 */
async function flush(): Promise<void> {
  await Promise.resolve()
  await Promise.resolve()
  await Promise.resolve()
}
