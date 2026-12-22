import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { h, isVNode } from 'vue'
import type { PageResult, ProcInstDetail, ProcInstItem } from '@/api/types'

const ensureLoaded = vi.fn()
const messageSuccess = vi.fn()
const messageError = vi.fn()
const messageWarning = vi.fn()
const push = vi.fn()

vi.mock('vue-router', () => ({
  useRouter: () => ({ push })
}))

const list: ProcInstItem[] = [
  {
    procInstId: '5032',
    systemName: '演示',
    procName: '测试流程demo',
    startUser: 'admin',
    busKey: '20261127001',
    submitUser: 'admin',
    startTime: '2026-11-27 20:27:43.295',
    endTime: null,
    curNode: '审批',
    runStat: '1',
    modelId: '2503'
  },
  {
    procInstId: '5017',
    systemName: '演示',
    procName: '测试流程demo',
    startUser: 'zhangsan',
    busKey: '20261127002',
    submitUser: 'zhangsan',
    startTime: '2026-11-27 20:27:08',
    endTime: '2026-11-29 10:01:32',
    curNode: '已结束',
    runStat: '0',
    modelId: null
  }
]

const page: PageResult<ProcInstItem> = { list, total: 2, pageNum: 1, pageSize: 10 }

const detail: ProcInstDetail = {
  procInstId: '5032',
  startUser: 'admin',
  busKey: '20261127001',
  submitUser: 'admin',
  startTime: '2026-11-27 20:27:43',
  endTime: '2026-11-29 10:01:22',
  curNode: '已结束',
  curNodeId: 'End',
  procDefId: 'PROC_DEMO:1:5004'
}

vi.mock('@/api/procInst', () => ({
  listProcInsts: vi.fn(),
  getProcInstInfo: vi.fn()
}))

vi.mock('@/api/procOps', () => ({
  listProcOpsDefinitions: vi.fn(),
  listProcOpsUserTasks: vi.fn(),
  listProcOpsInstanceUserTasks: vi.fn(),
  listProcOpsActiveTasks: vi.fn(),
  terminateProcInst: vi.fn(),
  reassignProcTask: vi.fn(),
  jumpProcInst: vi.fn(),
  startProcAt: vi.fn(),
  listProcOpsAudit: vi.fn()
}))

vi.mock('@/stores/dict', () => ({
  useDictStore: () => ({
    options: [{ label: '演示', value: '4' }],
    ensureLoaded
  })
}))

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError, warning: messageWarning }),
  NCard: {
    name: 'NCard',
    template: '<div class="n-card"><slot /></div>',
    props: ['title']
  },
  NCheckbox: {
    name: 'NCheckbox',
    template:
      '<input class="n-checkbox" type="checkbox" :checked="checked" @change="$emit(\'update:checked\', $event.target.checked)" />',
    props: ['checked'],
    emits: ['update:checked']
  },
  NModal: {
    name: 'NModal',
    template:
      '<div class="n-modal" v-if="show"><div class="n-modal-title">{{ title }}</div><slot /><slot name="footer" /></div>',
    props: ['show', 'preset', 'title', 'maskClosable']
  },
  NSpace: {
    template: '<div class="n-space"><slot /></div>',
    props: ['align', 'justify', 'size', 'vertical']
  },
  NSelect: {
    name: 'NSelect',
    template:
      '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="o in options" :key="o.value" :value="o.value">{{ o.label }}</option></select>',
    props: ['value', 'options', 'placeholder', 'clearable'],
    emits: ['update:value']
  },
  NInput: {
    name: 'NInput',
    template:
      '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" />',
    props: ['value', 'placeholder', 'clearable', 'disabled', 'type', 'autosize'],
    emits: ['update:value']
  },
  NButton: {
    name: 'NButton',
    template: '<button class="n-button" :disabled="disabled || loading"><slot /></button>',
    props: ['type', 'loading', 'disabled']
  },
  NDataTable: {
    name: 'NDataTable',
    props: ['columns', 'data', 'loading', 'bordered', 'singleLine', 'rowKey'],
    setup(props: {
      columns: Array<{ key: string; title: string; render?: (row: ProcInstItem) => unknown }>
      data: ProcInstItem[]
    }) {
      // 用渲染函数才能把列里的 NCheckbox VNode 真正挂载出来
      const cell = (
        column: { key: string; render?: (row: ProcInstItem) => unknown },
        row: ProcInstItem
      ): unknown => {
        const value = column.render ? column.render(row) : row[column.key as keyof ProcInstItem]
        if (isVNode(value)) return value
        const vn = value as { children?: { default?: () => unknown } } | null
        if (vn && typeof vn.children?.default === 'function') {
          return vn.children.default()
        }
        return value
      }
      return () =>
        h('table', { class: 'n-data-table' }, [
          h('thead', [h('tr', props.columns.map((c) => h('th', c.title)))]),
          h(
            'tbody',
            props.data.map((row) =>
              h('tr', props.columns.map((c) => h('td', [cell(c, row) as never])))
            )
          )
        ])
    }
  },
  NPagination: {
    name: 'NPagination',
    template: '<div class="n-pagination">{{ itemCount }}</div>',
    props: ['page', 'pageSize', 'itemCount', 'pageSizes', 'showSizePicker']
  },
  NDescriptions: {
    name: 'NDescriptions',
    template: '<div class="n-descriptions"><slot /></div>',
    props: ['column', 'bordered', 'size', 'labelPlacement']
  },
  NDescriptionsItem: {
    name: 'NDescriptionsItem',
    template:
      '<div class="n-description-item"><span class="desc-label">{{ label }}</span><span class="desc-value"><slot /></span></div>',
    props: ['label']
  }
}))

import { listProcInsts, getProcInstInfo } from '@/api/procInst'
import { listProcOpsActiveTasks, terminateProcInst } from '@/api/procOps'
import ProcInstManageView from './index.vue'

const mockedListProcInsts = vi.mocked(listProcInsts)
const mockedGetProcInstInfo = vi.mocked(getProcInstInfo)
const mockedTerminateProcInst = vi.mocked(terminateProcInst)
const mockedListProcOpsActiveTasks = vi.mocked(listProcOpsActiveTasks)

function flush(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

describe('ProcInstManageView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    push.mockResolvedValue(undefined)
    mockedListProcInsts.mockResolvedValue(page)
    mockedGetProcInstInfo.mockResolvedValue(detail)
  })

  it('挂载时加载实例列表并确保字典已加载', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()
    expect(mockedListProcInsts).toHaveBeenCalledTimes(1)
    expect(ensureLoaded).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('渲染十列并展示实例数据，时间截断到秒', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()
    const headers = wrapper.findAll('.n-data-table th').map((h) => h.text())
    expect(headers).toEqual([
      '选择',
      '流程实例号',
      '系统别',
      '流程名称',
      '流程开启人',
      '业务单据号',
      '提交人',
      '开始时间',
      '结束时间',
      '当前节点'
    ])

    const cells = wrapper.findAll('.n-data-table td').map((td) => td.text())
    expect(cells).toContain('5032')
    expect(cells).toContain('20261127001')
    expect(cells).toContain('2026-11-27 20:27:43')
    expect(cells).toContain('2026-11-29 10:01:32')
    expect(cells).toContain('审批')
    wrapper.unmount()
  })

  it('系统别与运行状态下拉选项齐全', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()
    const selects = wrapper.findAll('.n-select')
    expect(selects[0].findAll('option').map((o) => o.text())).toEqual(['全部', '演示'])
    expect(selects[1].findAll('option').map((o) => o.text())).toEqual(['全部', '运行中', '已结束'])
    wrapper.unmount()
  })

  it('输入筛选条件后点击查询，参数透传并回到第一页', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-input')[0].setValue('测试')
    await wrapper.findAll('.n-input')[1].setValue('20261127')
    await wrapper.findAll('.n-input')[2].setValue('admin')
    await wrapper.findAll('.n-select')[1].setValue('1')
    await wrapper.findAll('.n-button')[0].trigger('click')
    await flush()

    expect(mockedListProcInsts).toHaveBeenLastCalledWith({
      procName: '测试',
      busKey: '20261127',
      submitter: 'admin',
      status: '1',
      pageNum: 1,
      pageSize: 10
    })
    wrapper.unmount()
  })

  it('点击重置清空筛选并重新加载', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-input')[0].setValue('测试')
    await wrapper.findAll('.n-button')[1].trigger('click')
    await flush()

    expect(mockedListProcInsts).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10 })
    wrapper.unmount()
  })

  it('未选择记录时查看详情与查看流程轨迹按钮禁用', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()
    const buttons = wrapper.findAll('.n-button')
    expect(buttons[2].text()).toBe('查看详情')
    expect(buttons[2].attributes('disabled')).toBeDefined()
    expect(buttons[3].text()).toBe('查看流程轨迹')
    expect(buttons[3].attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选一条记录后点击查看详情，调用详情接口并合并展示关键字段', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    expect(wrapper.findAll('.n-button')[2].attributes('disabled')).toBeUndefined()
    await wrapper.findAll('.n-button')[2].trigger('click')
    await flush()

    expect(mockedGetProcInstInfo).toHaveBeenCalledWith('5032')
    const modal = wrapper.find('.n-modal')
    expect(modal.exists()).toBe(true)
    expect(modal.find('.n-modal-title').text()).toBe('流程实例详情')
    const text = modal.text()
    expect(text).toContain('5032')
    expect(text).toContain('测试流程demo')
    expect(text).toContain('20261127001')
    expect(text).toContain('已结束')
    expect(text).toContain('admin')
    expect(text).toContain('2026-11-27 20:27:43')
    expect(text).toContain('2026-11-29 10:01:22')
    wrapper.unmount()
  })

  it('详情接口失败时提示错误', async () => {
    mockedGetProcInstInfo.mockRejectedValueOnce(new Error('Process Instance 999 Not Exist'))
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await wrapper.findAll('.n-button')[2].trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith('Process Instance 999 Not Exist', expect.objectContaining({ keepAliveOnHover: true }))
    wrapper.unmount()
  })

  it('勾选一条记录后点击查看流程轨迹，跳转设计器追踪态', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await wrapper.findAll('.n-button')[3].trigger('click')

    expect(push).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith({
      name: 'designer',
      query: { mode: 'trace', modelId: '2503', procInstId: '5032' }
    })
    wrapper.unmount()
  })

  it('选中缺少模型 ID 的实例点击轨迹，提示错误且不跳转', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[1].setValue(true)
    await wrapper.findAll('.n-button')[3].trigger('click')

    expect(messageError).toHaveBeenCalledWith('流程实例缺少模型信息，无法查看流程轨迹', expect.objectContaining({ keepAliveOnHover: true }))
    expect(push).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('勾选多条记录时查看详情与轨迹按钮均禁用', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)

    const buttons = wrapper.findAll('.n-button')
    expect(buttons[2].attributes('disabled')).toBeDefined()
    expect(buttons[3].attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('渲染管理员运维区：未选中实例时终止/任务/跳转禁用，按节点启动与审计可用', async () => {
    const wrapper = mount(ProcInstManageView)
    await flush()
    const button = (text: string) => wrapper.findAll('.n-button').find((b) => b.text() === text)!
    expect(button('终止实例').attributes('disabled')).toBeDefined()
    expect(button('活动任务 / 改派').attributes('disabled')).toBeDefined()
    expect(button('节点跳转').attributes('disabled')).toBeDefined()
    expect(button('按节点启动').attributes('disabled')).toBeUndefined()
    expect(button('运维审计').attributes('disabled')).toBeUndefined()
    wrapper.unmount()
  })

  it('选中运行实例可打开终止弹窗，填写原因并二次确认后调用终止接口', async () => {
    mockedTerminateProcInst.mockResolvedValueOnce({ ended: true })
    const wrapper = mount(ProcInstManageView)
    await flush()
    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    const terminateBtn = wrapper.findAll('.n-button').find((b) => b.text() === '终止实例')!
    await terminateBtn.trigger('click')

    const modal = wrapper.findAll('.n-modal').find((m) => m.text().includes('终止流程实例'))!
    expect(modal).toBeTruthy()
    await modal.find('.n-input').setValue('重复发起')
    await modal.find('.n-checkbox').setValue(true)
    const confirmBtn = modal.findAll('.n-button').find((b) => b.text() === '确认终止')!
    await confirmBtn.trigger('click')
    await flush()

    expect(mockedTerminateProcInst).toHaveBeenCalledWith('5032', '重复发起')
    expect(messageSuccess).toHaveBeenCalledWith('流程实例已终止')
    wrapper.unmount()
  })

  it('点击活动任务/改派加载该实例活动任务并展示任务 ID 与改派入口', async () => {
    mockedListProcOpsActiveTasks.mockResolvedValueOnce({
      instance: {
        id: '5032',
        processDefinitionId: 'def:1',
        processDefinitionKey: 'demo',
        businessKey: 'BIZ-1',
        name: '测试流程',
        ended: false,
        suspended: false
      },
      tasks: [
        {
          id: 'task-1',
          name: '审批',
          taskDefinitionKey: 'approve',
          processInstanceId: '5032',
          processDefinitionId: 'def:1',
          assignee: 'ZHANGSAN',
          owner: null,
          candidateUsers: [],
          candidateGroups: ['managers']
        }
      ]
    })
    const wrapper = mount(ProcInstManageView)
    await flush()
    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    const tasksBtn = wrapper.findAll('.n-button').find((b) => b.text() === '活动任务 / 改派')!
    await tasksBtn.trigger('click')
    await flush()

    expect(mockedListProcOpsActiveTasks).toHaveBeenCalledWith('5032')
    const modal = wrapper.findAll('.n-modal').find((m) => m.text().includes('活动任务与改派'))!
    expect(modal.text()).toContain('task-1')
    expect(modal.text()).toContain('ZHANGSAN')
    expect(modal.text()).toContain('managers')
    expect(modal.findAll('.n-button').some((b) => b.text() === '改派')).toBe(true)
    wrapper.unmount()
  })
})

