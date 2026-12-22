import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'
import { mount } from '@vue/test-utils'
import type { TodoItem } from '@/api/types'

// useMessage：验证成功/失败提示
const messageSuccess = vi.fn()
const messageError = vi.fn()

// mock naive-ui 控件本页直接用到的部分；TaskListShell 单独测，这里用桩捕获其 props/插槽
vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError }),
  NButton: {
    name: 'NButton',
    props: ['size', 'type', 'loading', 'clearable', 'secondary', 'disabled', 'quaternary'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="disabled" @click="$emit(\'click\')"><slot /></button>'
  },
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'clearable', 'size'],
    emits: ['update:value', 'keyup'],
    template: '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" @keyup="$emit(\'keyup\', $event)" />'
  }
}))

// useTaskTodo 的返回值桩：验证页面把状态/回调正确接到列表壳
const load = vi.fn()
const search = vi.fn()
const reset = vi.fn()
const setPage = vi.fn()
const setPageSize = vi.fn()
const state = {
  query: { busKey: '', pageNo: 1, pageSize: 10 },
  list: [] as TodoItem[],
  total: 0,
  loading: false,
  error: null as string | null,
  load,
  search,
  reset,
  setPage,
  setPageSize
}

vi.mock('@/composables/useTaskTodo', () => ({
  useTaskTodo: () => state,
  formatAssignee: (v: string | null | undefined) => {
    const text = (v ?? '').trim()
    if (!text) return '-'
    const parts = text.split(',').map((p) => p.trim()).filter(Boolean)
    return parts.length < 2 ? text : `${parts[0]}（代理→${parts.slice(1).join('、')}）`
  },
  formatTodoTime: (v: string | null | undefined) => {
    const text = (v ?? '').trim()
    return text ? text.slice(0, 19) : '-'
  }
}))

// useTaskSubmit 桩：验证提交编排被正确触发，submit 结果可切换
const prepare = vi.fn()
const submit = vi.fn()
const resetSubmit = vi.fn()
const submitState = {
  submitting: ref(false),
  preparing: ref(false),
  prepareError: ref<string | null>(null),
  submitError: ref<string | null>(null),
  context: ref<unknown>(null),
  prepare,
  submit,
  reset: resetSubmit
}

vi.mock('@/composables/useTaskSubmit', () => ({
  useTaskSubmit: () => submitState
}))

// useTaskBack 桩（U-06）
const backPrepare = vi.fn()
const backAction = vi.fn()
const resetBack = vi.fn()
const backState = {
  preparing: ref(false),
  backing: ref(false),
  prepareError: ref<string | null>(null),
  backError: ref<string | null>(null),
  preNodes: ref<unknown[]>([]),
  targetNodes: ref([{ label: '提交工单', value: 'First' }]),
  nodeParticipants: ref<Record<string, unknown>>({}),
  fallbackUsers: ref<unknown[]>([]),
  prepare: backPrepare,
  back: backAction,
  reset: resetBack
}

vi.mock('@/composables/useTaskBack', () => ({
  useTaskBack: () => backState,
  NO_PRE_NODE_ERROR: '当前节点没有可退回的历史节点'
}))

// useTaskReassign 桩（U-07）
const loadUsers = vi.fn()
const reassignAction = vi.fn()
const resetReassign = vi.fn()
const reassignState = {
  reassigning: ref(false),
  reassignError: ref<string | null>(null),
  usersLoading: ref(false),
  usersError: ref<string | null>(null),
  userOptions: ref([{ label: '张三（ZHANGSAN）', value: 'ZHANGSAN' }]),
  loadUsers,
  reassign: reassignAction,
  reset: resetReassign
}

vi.mock('@/composables/useTaskReassign', () => ({
  useTaskReassign: () => reassignState,
  REASSIGN_MODE_LABELS: { assign: '分办', consult: '委派', taskAssign: '转办' }
}))

vi.mock('@/stores/auth', () => ({ useAuthStore: () => ({ username: 'DELEGATEE' }) }))

const resolveDelegation = vi.fn().mockResolvedValue(true)
const resetDelegation = vi.fn()
vi.mock('@/composables/useTaskConsultResolve', () => ({
  canResolveDelegation: (item: { delegationState?: string | null; owner?: string | null }, current?: string) =>
    (item.delegationState ?? '').toUpperCase() === 'PENDING' && !!item.owner && item.owner !== current,
  useTaskConsultResolve: () => ({
    resolving: ref(false),
    resolveError: ref<string | null>(null),
    resolve: resolveDelegation,
    reset: resetDelegation
  })
}))
// useTaskDetail 桩（U-08）
const openTaskDetail = vi.fn()
const closeTaskDetail = vi.fn()
const goTrace = vi.fn()
const detailState = {
  visible: ref(false),
  loading: ref(false),
  historyLoading: ref(false),
  history: ref<unknown[]>([]),
  fields: ref<unknown[]>([]),
  error: ref<string | null>(null),
  historyError: ref<string | null>(null),
  traceDisabled: ref(true),
  traceTip: ref('流程实例缺少模型信息，无法查看流程轨迹'),
  open: openTaskDetail,
  close: closeTaskDetail,
  goTrace
}

vi.mock('@/composables/useTaskDetail', () => ({
  useTaskDetail: () => detailState
}))

// ApprovalModal 桩：暴露 confirm/cancel，便于触发提交/回退回调
const ApprovalModalStub = {
  name: 'ApprovalModal',
  props: [
    'show',
    'title',
    'loading',
    'hint',
    'nextUsers',
    'nodeParticipants',
    'fallbackParticipants',
    'targetNodes',
    'previewNodes',
    'endNodeIds',
    'targetNodeRequired',
    'confirmText',
    'opinionLabel'
  ],
  emits: ['update:show', 'confirm', 'cancel'],
  template: `
    <section class="approval-modal" v-if="show">
      <span class="modal-title">{{ title }}</span>
      <span class="modal-hint">{{ hint }}</span>
      <button class="do-confirm" @click="$emit('confirm', { opinion: '同意' })">confirm</button>
      <button class="do-back-confirm" @click="$emit('confirm', { opinion: '退回修改', targetNodeId: 'First' })">back-confirm</button>
      <button class="do-cancel" @click="$emit('cancel')">cancel</button>
    </section>
  `
}

// ReassignModal 桩（U-07）
const ReassignModalStub = {
  name: 'ReassignModal',
  props: ['show', 'title', 'loading', 'userOptions', 'usersLoading', 'usersError', 'confirmText'],
  emits: ['update:show', 'confirm', 'cancel'],
  template: `
    <section class="reassign-modal" v-if="show">
      <span class="reassign-title">{{ title }}</span>
      <button class="do-reassign-confirm" @click="$emit('confirm', { mode: 'assign', nextUser: 'ZHANGSAN', opinion: '请办理' })">confirm</button>
      <button class="do-reassign-cancel" @click="$emit('cancel')">cancel</button>
    </section>
  `
}

// TaskDetailDrawer 桩（U-08）
const TaskDetailDrawerStub = {
  name: 'TaskDetailDrawer',
  props: ['show', 'title', 'fields', 'history', 'historyLoading', 'traceDisabled', 'traceTip'],
  emits: ['update:show', 'trace'],
  template: `
    <section class="detail-drawer" v-if="show">
      <button class="do-detail-close" @click="$emit('update:show', false)">close</button>
      <button class="do-detail-trace" @click="$emit('trace')">trace</button>
    </section>
  `
}

// TaskListShell 桩：渲染标题、列标题、插槽，并暴露触发按钮
const TaskListShellStub = {
  name: 'TaskListShell',
  props: ['title', 'columns', 'data', 'loading', 'error', 'total', 'page', 'pageSize', 'rowKey', 'emptyText'],
  emits: ['refresh', 'update:page', 'update:pageSize'],
  template: `
    <section class="shell">
      <h3 class="shell-title">{{ title }}</h3>
      <div class="col-titles"><span v-for="c in columns" :key="c.key">{{ c.title }}</span></div>
      <div class="shell-filters"><slot name="filters" /></div>
      <button class="do-refresh" @click="$emit('refresh')">refresh</button>
      <button class="do-page" @click="$emit('update:page', 2)">page2</button>
      <button class="do-size" @click="$emit('update:pageSize', 20)">size20</button>
    </section>
  `
}

import Todo from './Todo.vue'

interface ActionButton {
  text: string
  onClick?: () => void
}

/** 取操作列渲染出的按钮（原生 vnode，不走 DOM） */
function actionButtons(wrapper: ReturnType<typeof mount>): ActionButton[] {
  const columns = wrapper.findComponent(TaskListShellStub).props('columns') as Array<{
    render?: (row: Record<string, unknown>) => unknown
  }>
  const vnode = columns[6].render?.({ taskId: 'T1', nodeId: 'node1', procInstId: 'PI-1' }) as {
    children?: Array<{ props?: { onClick?: () => void }; children?: { default?: () => string } }>
  }
  return (vnode.children ?? []).map((child) => ({
    text: child.children?.default?.() ?? '',
    onClick: child.props?.onClick
  }))
}

function actionButton(
  wrapper: ReturnType<typeof mount>,
  label: string
): { text: string; onClick?: () => void } {
  const button = actionButtons(wrapper).find((item) => item.text === label)
  if (!button) throw new Error(`未找到操作按钮：${label}`)
  return button
}

function mountPage() {
  return mount(Todo, {
    global: {
      stubs: {
        TaskListShell: TaskListShellStub,
        ApprovalModal: ApprovalModalStub,
        ReassignModal: ReassignModalStub,
        TaskDetailDrawer: TaskDetailDrawerStub
      }
    }
  })
}

/** 按标题找当前已渲染的 ApprovalModal（提交/回退共用组件） */
function modalByTitle(wrapper: ReturnType<typeof mount>, title: string) {
  const found = wrapper.findAll('.approval-modal').find((m) => m.find('.modal-title').text() === title)
  return found ?? null
}

describe('Todo.vue 待办列表页（U-04）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.query.busKey = ''
    state.query.pageNo = 1
    state.query.pageSize = 10
    state.list = []
    state.total = 0
    state.error = null
    submitState.context.value = null
    submitState.submitError.value = null
    submitState.prepareError.value = null
    submitState.submitting.value = false
    submitState.preparing.value = false
    backState.preparing.value = false
    backState.backing.value = false
    backState.prepareError.value = null
    backState.backError.value = null
    backState.nodeParticipants.value = {}
    backState.fallbackUsers.value = []
    reassignState.reassigning.value = false
    reassignState.reassignError.value = null
    reassignState.usersError.value = null
    detailState.visible.value = false
    detailState.error.value = null
    detailState.historyError.value = null
    submit.mockResolvedValue(true)
    prepare.mockResolvedValue(undefined)
    backPrepare.mockResolvedValue(true)
    backAction.mockResolvedValue(true)
    reassignAction.mockResolvedValue(true)
    openTaskDetail.mockResolvedValue(undefined)
    goTrace.mockReturnValue(true)
  })

  it('首屏挂载触发一次加载', () => {
    mountPage()
    expect(load).toHaveBeenCalledTimes(1)
  })

  it('把状态透传给列表壳：标题/总数/分页/空态文案', () => {
    state.total = 8
    state.loading = true
    const wrapper = mountPage()
    const shell = wrapper.findComponent(TaskListShellStub)
    expect(shell.props('title')).toBe('我的待办')
    expect(shell.props('total')).toBe(8)
    expect(shell.props('page')).toBe(1)
    expect(shell.props('pageSize')).toBe(10)
    expect(shell.props('loading')).toBe(true)
    expect(shell.props('emptyText')).toBe('暂无待办任务')
  })

  it('列定义覆盖流程名称/业务单号/当前节点/提交人/接收时间/处理人/操作', () => {
    const wrapper = mountPage()
    const columns = wrapper.findComponent(TaskListShellStub).props('columns') as Array<{ title: string; key: string; render?: (row: Record<string, unknown>) => unknown }>
    expect(columns.map((c) => c.title)).toEqual([
      '流程名称', '业务单号', '当前节点', '提交人/发起人', '接收时间', '处理人', '操作'
    ])
    // 代理标记列渲染为中文可读文案
    expect(String(columns[5].render?.({ assignee: 'ADMIN,zhangsan' }))).toContain('代理')
  })

  it('操作列提供 提交/回退/加签/详情 四个按钮', () => {
    const wrapper = mountPage()
    expect(actionButtons(wrapper).map((b) => b.text)).toEqual(['提交', '回退', '加签', '详情'])
  })

  it('业务单号输入绑定查询，回车触发 search', async () => {
    const wrapper = mountPage()
    const input = wrapper.find('input.n-input')
    await input.setValue('BX001')
    expect(state.query.busKey).toBe('BX001')
    await input.trigger('keyup.enter')
    expect(search).toHaveBeenCalled()
  })

  it('查询/重置按钮分别触发 search/reset', async () => {
    const wrapper = mountPage()
    const buttons = wrapper.findAll('button.n-button')
    expect(buttons.length).toBe(2) // 查询 / 重置（刷新按钮在 TaskListShell 内部，已被桩替换）
    await buttons[0].trigger('click')
    expect(search).toHaveBeenCalled()
    await buttons[1].trigger('click')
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
    state.error = '查询失败：无权限'
    const wrapper = mountPage()
    expect(wrapper.findComponent(TaskListShellStub).props('error')).toBe('查询失败：无权限')
  })

  // ===== U-05 提交 =====

  it('点击提交先 prepare 并打开弹窗', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, '提交').onClick?.()
    await flush()
    expect(prepare).toHaveBeenCalledTimes(1)
    expect(prepare).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }))
    expect(modalByTitle(wrapper, '提交审批')).not.toBeNull()
  })

  it('D-01：提交弹窗仅只读预览下一节点，不再要求选择目标节点/处理人', async () => {
    submitState.context.value = {
      actDefId: 'nodeLeader',
      nextNodes: [
        { label: '部门领导审批', value: 'Dept_Leader' },
        { label: '流程结束', value: 'End' }
      ],
      endNodeIds: ['End'],
      nodeParticipants: {
        Dept_Leader: [{ label: '张三', value: 'ZHANGSAN' }]
      },
      fallbackUsers: [{ label: 'admin', value: 'ADMIN' }]
    }
    const wrapper = mountPage()
    actionButton(wrapper, '提交').onClick?.()
    await flush()

    const modal = wrapper
      .findAllComponents(ApprovalModalStub)
      .find((c) => c.props('title') === '提交审批')
    expect(modal?.props('previewNodes')).toEqual([
      { label: '部门领导审批', value: 'Dept_Leader' },
      { label: '流程结束', value: 'End' }
    ])
    expect(modal?.props('targetNodes')).toBeUndefined()
    expect(modal?.props('targetNodeRequired')).toBeUndefined()
    expect(modal?.props('nodeParticipants')).toBeUndefined()
  })

  it('提交成功：关闭弹窗、提示成功、刷新列表', async () => {
    submit.mockResolvedValue(true)
    submitState.context.value = { actDefId: 'node1', nextUsers: [] }
    const wrapper = mountPage()
    actionButton(wrapper, '提交').onClick?.()
    await flush()

    const modal = modalByTitle(wrapper, '提交审批')!
    await modal.find('button.do-confirm').trigger('click')
    await flush()

    expect(submit).toHaveBeenCalledTimes(1)
    expect(submit).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 'T1' }),
      { opinion: '同意' },
      submitState.context.value
    )
    expect(messageSuccess).toHaveBeenCalledWith('提交成功')
    expect(resetSubmit).toHaveBeenCalled()
    expect(load).toHaveBeenCalled()
    expect(modalByTitle(wrapper, '提交审批')).toBeNull()
  })

  it('提交失败：透传中文错误、不关闭弹窗、不刷新', async () => {
    submit.mockResolvedValue(false)
    submitState.context.value = { actDefId: 'node1', nextUsers: [] }
    submitState.submitError.value = '流程已结束，无法提交'
    const wrapper = mountPage()
    const loadCalls = load.mock.calls.length // 挂载首屏加载后计数
    actionButton(wrapper, '提交').onClick?.()
    await flush()

    await modalByTitle(wrapper, '提交审批')!.find('button.do-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith('流程已结束，无法提交', expect.objectContaining({ keepAliveOnHover: true }))
    expect(load).toHaveBeenCalledTimes(loadCalls)
    expect(modalByTitle(wrapper, '提交审批')).not.toBeNull()
  })

  it('取消提交弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, '提交').onClick?.()
    await flush()
    await modalByTitle(wrapper, '提交审批')!.find('button.do-cancel').trigger('click')
    await flush()
    expect(resetSubmit).toHaveBeenCalled()
  })

  // ===== U-06 回退 =====

  it('点击回退先取可退回节点，成功才打开回退弹窗', async () => {
    backState.nodeParticipants.value = {
      First: [{ label: 'ADMIN', value: 'ADMIN' }]
    }
    backState.fallbackUsers.value = [{ label: 'admin', value: 'ADMIN' }]
    const wrapper = mountPage()
    actionButton(wrapper, '回退').onClick?.()
    await flush()

    expect(backPrepare).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }))
    const modal = modalByTitle(wrapper, '退回任务')!
    expect(modal.exists()).toBe(true)
    expect(modal.find('.modal-title').text()).toBe('退回任务')
    const component = wrapper
      .findAllComponents(ApprovalModalStub)
      .find((c) => c.props('title') === '退回任务')
    expect(component?.props('nodeParticipants')).toEqual({
      First: [{ label: 'ADMIN', value: 'ADMIN' }]
    })
    expect(component?.props('fallbackParticipants')).toEqual([{ label: 'admin', value: 'ADMIN' }])
  })

  it('无可退回节点时提示中文错误且不打开弹窗', async () => {
    backPrepare.mockResolvedValue(false)
    backState.prepareError.value = '当前节点没有可退回的历史节点'
    const wrapper = mountPage()
    actionButton(wrapper, '回退').onClick?.()
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      '当前节点没有可退回的历史节点',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(modalByTitle(wrapper, '退回任务')).toBeNull()
    expect(resetBack).toHaveBeenCalled()
  })

  it('回退成功：关闭弹窗、复位、提示并刷新列表', async () => {
    backAction.mockResolvedValue(true)
    const wrapper = mountPage()
    actionButton(wrapper, '回退').onClick?.()
    await flush()

    await modalByTitle(wrapper, '退回任务')!.find('button.do-back-confirm').trigger('click')
    await flush()

    expect(backAction).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 'T1' }),
      { opinion: '退回修改', targetNodeId: 'First' }
    )
    expect(messageSuccess).toHaveBeenCalledWith('回退成功')
    expect(resetBack).toHaveBeenCalled()
    expect(load).toHaveBeenCalled()
    expect(modalByTitle(wrapper, '退回任务')).toBeNull()
  })

  it('回退失败：透传中文错误、弹窗保留、不刷新', async () => {
    backAction.mockResolvedValue(false)
    backState.backError.value = '退回失败：目标节点不存在'
    const wrapper = mountPage()
    const loadCalls = load.mock.calls.length
    actionButton(wrapper, '回退').onClick?.()
    await flush()

    await modalByTitle(wrapper, '退回任务')!.find('button.do-back-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      '退回失败：目标节点不存在',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(load).toHaveBeenCalledTimes(loadCalls)
    expect(modalByTitle(wrapper, '退回任务')).not.toBeNull()
  })

  it('取消回退弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, '回退').onClick?.()
    await flush()
    await modalByTitle(wrapper, '退回任务')!.find('button.do-cancel').trigger('click')
    await flush()
    expect(resetBack).toHaveBeenCalled()
  })

  // ===== U-07 加签 =====

  it('点击加签打开弹窗并加载处理人候选', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, '加签').onClick?.()
    await flush()

    expect(loadUsers).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.reassign-modal').exists()).toBe(true)
    expect(wrapper.findComponent(ReassignModalStub).props('userOptions')).toEqual(reassignState.userOptions.value)
  })

  it('加签成功：关闭弹窗、提示分办成功、刷新列表', async () => {
    reassignAction.mockResolvedValue(true)
    const wrapper = mountPage()
    actionButton(wrapper, '加签').onClick?.()
    await flush()

    await wrapper.findComponent(ReassignModalStub).find('button.do-reassign-confirm').trigger('click')
    await flush()

    expect(reassignAction).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 'T1' }),
      { mode: 'assign', nextUser: 'ZHANGSAN', opinion: '请办理' }
    )
    expect(messageSuccess).toHaveBeenCalledWith('分办成功')
    expect(resetReassign).toHaveBeenCalled()
    expect(load).toHaveBeenCalled()
    expect(wrapper.find('.reassign-modal').exists()).toBe(false)
  })

  it('加签失败：透传中文错误、弹窗保留、不刷新', async () => {
    reassignAction.mockResolvedValue(false)
    reassignState.reassignError.value = '无权操作该任务'
    const wrapper = mountPage()
    const loadCalls = load.mock.calls.length
    actionButton(wrapper, '加签').onClick?.()
    await flush()

    await wrapper.findComponent(ReassignModalStub).find('button.do-reassign-confirm').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith(
      '无权操作该任务',
      expect.objectContaining({ keepAliveOnHover: true })
    )
    expect(load).toHaveBeenCalledTimes(loadCalls)
    expect(wrapper.find('.reassign-modal').exists()).toBe(true)
  })

  it('取消加签弹窗触发 reset', async () => {
    const wrapper = mountPage()
    actionButton(wrapper, '加签').onClick?.()
    await flush()
    await wrapper.findComponent(ReassignModalStub).find('button.do-reassign-cancel').trigger('click')
    await flush()
    expect(resetReassign).toHaveBeenCalled()
  })

  // ===== U-08 详情 =====

  it('点击详情打开抽屉，并透传字段/历史/轨迹状态', async () => {
    detailState.visible.value = true
    detailState.fields.value = [{ label: '流程实例号', key: 'procInstId', value: 'PI-1' }]
    detailState.history.value = [{ nodeName: '提交工单' }]
    detailState.traceDisabled.value = true
    const wrapper = mountPage()

    actionButton(wrapper, '详情').onClick?.()
    await flush()

    expect(openTaskDetail).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }))
    const drawer = wrapper.findComponent(TaskDetailDrawerStub)
    expect(drawer.exists()).toBe(true)
    expect(drawer.props('fields')).toEqual(detailState.fields.value)
    expect(drawer.props('history')).toEqual(detailState.history.value)
    expect(drawer.props('traceDisabled')).toBe(true)
    expect(drawer.props('traceTip')).toBe('流程实例缺少模型信息，无法查看流程轨迹')
  })

  it('详情加载失败或历史失败分别提示', async () => {
    detailState.error.value = '无权查看该任务'
    detailState.historyError.value = '加载审批历史失败'
    const wrapper = mountPage()
    actionButton(wrapper, '详情').onClick?.()
    await flush()

    expect(messageError).toHaveBeenCalledWith('无权查看该任务', expect.objectContaining({ keepAliveOnHover: true }))
    expect(messageError).toHaveBeenCalledWith('加载审批历史失败', expect.objectContaining({ keepAliveOnHover: true }))
  })

  it('关闭抽屉调用 close', async () => {
    detailState.visible.value = true
    const wrapper = mountPage()
    actionButton(wrapper, '详情').onClick?.()
    await flush()

    await wrapper.findComponent(TaskDetailDrawerStub).find('button.do-detail-close').trigger('click')
    expect(closeTaskDetail).toHaveBeenCalledTimes(1)
  })

  it('查看轨迹：跳转失败时提示中文错误', async () => {
    detailState.visible.value = true
    goTrace.mockReturnValue(false)
    detailState.error.value = '流程实例缺少模型信息，无法查看流程轨迹'
    const wrapper = mountPage()
    actionButton(wrapper, '详情').onClick?.()
    await flush()
    // open 后 error 已提示一次，清空计数再验 trace
    messageError.mockClear()

    await wrapper.findComponent(TaskDetailDrawerStub).find('button.do-detail-trace').trigger('click')
    expect(goTrace).toHaveBeenCalledTimes(1)
    expect(messageError).toHaveBeenCalledWith(
      '流程实例缺少模型信息，无法查看流程轨迹',
      expect.objectContaining({ keepAliveOnHover: true })
    )
  })
})

  it('被委派任务显示「委派完成」并打开弹窗，确认后调用完成接口并刷新', async () => {
    const wrapper = mountPage()
    const columns = wrapper.findComponent(TaskListShellStub).props('columns') as Array<{
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      render?: (row: Record<string, unknown>) => { children?: Array<any> }
    }>
    const vnode = columns[6].render?.({
      taskId: 'T1', nodeId: 'node1', procInstId: 'PI-1', delegationState: 'PENDING', owner: 'OWNER', assignee: 'DELEGATEE'
    })
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const btn = (vnode?.children ?? []).find((c: any) => c?.children?.default?.() === '委派完成')
    expect(btn).toBeTruthy()
    btn.props.onClick()
    await flush()
    expect(wrapper.find('.approval-modal').exists()).toBe(true)
    await wrapper.find('.do-confirm').trigger('click')
    await flush()
    await flush()
    expect(resolveDelegation).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }), '同意')
    expect(load).toHaveBeenCalled()
  })

  it('非委派任务不显示「委派完成」', () => {
    const wrapper = mountPage()
    const columns = wrapper.findComponent(TaskListShellStub).props('columns') as Array<{
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      render?: (row: Record<string, unknown>) => { children?: Array<any> }
    }>
    const vnode = columns[6].render?.({ taskId: 'T1', nodeId: 'node1', procInstId: 'PI-1' })
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const btn = (vnode?.children ?? []).find((c: any) => c?.children?.default?.() === '委派完成')
    expect(btn).toBeFalsy()
  })
function flush(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}


