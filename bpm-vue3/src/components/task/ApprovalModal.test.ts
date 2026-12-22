import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { SelectOption } from 'naive-ui'
import type { NextNodePreview } from '@/composables/useTaskSubmit'

const listUsers = vi.fn()
vi.mock('@/api/task', () => ({
  listUsers: (...args: unknown[]) => listUsers(...args)
}))

vi.mock('naive-ui', () => ({
  NModal: {
    name: 'NModal',
    props: ['show', 'title', 'preset', 'maskClosable'],
    template: '<div v-if="show" class="n-modal"><h3>{{ title }}</h3><slot /><slot name="footer" /></div>'
  },
  NAlert: {
    name: 'NAlert',
    props: ['type', 'bordered'],
    template: '<div class="n-alert"><slot /></div>'
  },
  NInput: {
    name: 'NInput',
    props: ['value', 'type', 'rows', 'placeholder'],
    template: '<textarea class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: {
      value: [String, Array],
      options: Array,
      placeholder: String,
      clearable: Boolean,
      multiple: Boolean,
      filterable: Boolean,
      remote: Boolean,
      loading: Boolean
    },
    emits: ['update:value', 'search'],
    template: '<select class="n-select" :multiple="multiple" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in options" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'loading'],
    emits: ['click'],
    template: '<button class="n-button" @click="$emit(\'click\')"><slot /></button>'
  },
  NSpace: { name: 'NSpace', template: '<div class="n-space"><slot /></div>' },
  NTag: {
    name: 'NTag',
    props: ['size', 'type', 'bordered'],
    template: '<span class="n-tag"><slot /></span>'
  }
}))

import ApprovalModal from './ApprovalModal.vue'

function buttonByText(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('.n-button').find((b) => b.text() === text)
  if (!button) throw new Error(`未找到按钮：${text}`)
  return button
}

const nextUsers: SelectOption[] = [
  { label: '张三', value: 'ZHANGSAN' },
  { label: '李四', value: 'LISI' }
]
const targetNodes: SelectOption[] = [{ label: '部门审批', value: 'sid-dept' }]

describe('ApprovalModal 审批弹窗', () => {
  it('show=false 时不渲染；打开时清空上次残留', async () => {
    const wrapper = mount(ApprovalModal, { props: { show: false, title: '提交审批' } })
    expect(wrapper.find('.n-modal').exists()).toBe(false)
    await wrapper.setProps({ show: true })
    expect(wrapper.find('.n-modal').exists()).toBe(true)
    expect((wrapper.find('.n-input').element as HTMLTextAreaElement).value).toBe('')
    wrapper.unmount()
  })

  it('渲染操作说明 hint', () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '加签', hint: '当前为分办，不含多人并行会签' }
    })
    expect(wrapper.find('.n-alert').text()).toContain('当前为分办')
    wrapper.unmount()
  })

  it('意见必填：为空时点击确定只给本地提示，不进入确认步骤', async () => {
    const wrapper = mount(ApprovalModal, { props: { show: true, title: '提交审批' } })
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toContain('请填写审批意见')
    expect(wrapper.find('.n-input').exists()).toBe(true)
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it(' opinion 非必填时可直接进入二次确认', async () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '终止流程', requireOpinion: false }
    })
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('.confirm-hint').text()).toContain('确认执行该操作')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('填写意见 + 选择处理人/节点后，二次确认 emit confirm 携带完整载荷', async () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '提交审批', nextUsers, targetNodes }
    })

    await wrapper.find('.n-input').setValue('同意报销')
    await wrapper.findAll('.n-select')[0].setValue('sid-dept')
    await wrapper.findAll('.n-select')[1].setValue('ZHANGSAN')
    await buttonByText(wrapper, '确定').trigger('click')

    expect(wrapper.find('.confirm-hint').exists()).toBe(true)
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '同意报销', targetNodeId: 'sid-dept', nextUser: 'ZHANGSAN' }]
    ])
    wrapper.unmount()
  })

  it('确认步骤可返回修改；取消 emit cancel 且关闭', async () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '提交审批', requireOpinion: false }
    })
    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '返回修改').trigger('click')
    expect(wrapper.find('.n-input').exists()).toBe(true)

    await buttonByText(wrapper, '取消').trigger('click')
    expect(wrapper.emitted('cancel')).toHaveLength(1)
    expect(wrapper.emitted('update:show')).toEqual([[false]])
    wrapper.unmount()
  })
})

describe('ApprovalModal 目标节点（提交场景 targetNodeRequired）', () => {
  const nodes: SelectOption[] = [
    { label: '部门领导审批', value: 'Dept_Leader' },
    { label: '总经理审批', value: 'Boss' }
  ]

  it('单节点默认选中：打开即选中该节点，确认直接携带', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [nodes[0]],
        targetNodeRequired: true
      }
    })
    const select = wrapper.findComponent({ name: 'NSelect' })
    expect(select.props('value')).toBe('Dept_Leader')
    expect(select.props('clearable')).toBe(false)
    expect(
      wrapper.findAll('.field-label').some((label) => label.text().includes('目标节点 *'))
    ).toBe(true)

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '', targetNodeId: 'Dept_Leader' }]])
    wrapper.unmount()
  })

  it('多节点默认选第一个，用户可切换为其它节点后提交', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: nodes,
        targetNodeRequired: true
      }
    })
    expect(wrapper.findComponent({ name: 'NSelect' }).props('value')).toBe('Dept_Leader')

    await wrapper.find('.n-select').setValue('Boss')
    expect(wrapper.findComponent({ name: 'NSelect' }).props('value')).toBe('Boss')
    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '', targetNodeId: 'Boss' }]])
    wrapper.unmount()
  })

  it('候选节点异步到达：打开时为空，到达后自动默认选中第一个', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [],
        targetNodeRequired: true
      }
    })
    expect(wrapper.find('.n-select').exists()).toBe(false)

    await wrapper.setProps({ targetNodes: nodes })
    expect(wrapper.findComponent({ name: 'NSelect' }).props('value')).toBe('Dept_Leader')
    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '', targetNodeId: 'Dept_Leader' }]])
    wrapper.unmount()
  })

  it('非必选（回退场景）：不默认选中、可清空，需手动选择节点', async () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '退回任务', requireOpinion: false, targetNodes: nodes }
    })
    expect(wrapper.findComponent({ name: 'NSelect' }).props('clearable')).toBe(true)

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '' }]])
    wrapper.unmount()
  })
})

describe('ApprovalModal 目标节点参与人联动（提交/退回）', () => {
  const fallback: SelectOption[] = [
    { label: 'admin', value: 'ADMIN' },
    { label: '李四', value: 'LISI' }
  ]
  const targetNodes: SelectOption[] = [
    { label: '部门领导审批', value: 'Dept_Leader' },
    { label: '总经理审批', value: 'Boss' }
  ]
  const nodeParticipants: Record<string, SelectOption[]> = {
    Dept_Leader: [
      { label: '张三', value: 'ZHANGSAN' },
      { label: '李四', value: 'LISI' }
    ],
    Boss: [{ label: '王五', value: 'WANGWU' }]
  }

  it('提交：按所选目标节点联动参与人并默认选中第一个；切换节点后重置为该节点首个参与人', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes,
        nodeParticipants,
        fallbackParticipants: fallback,
        targetNodeRequired: true
      }
    })
    let selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[0].props('value')).toBe('Dept_Leader')
    expect(selects[1].props('options')).toEqual(nodeParticipants.Dept_Leader)
    expect(selects[1].props('value')).toBe('ZHANGSAN')

    await wrapper.findAll('.n-select')[0].setValue('Boss')
    selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects[1].props('options')).toEqual(nodeParticipants.Boss)
    expect(selects[1].props('value')).toBe('WANGWU')

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '', targetNodeId: 'Boss', nextUser: 'WANGWU' }]
    ])
    wrapper.unmount()
  })

  it('提交：所选目标节点无参与人时展示系统前 10 用户兜底并默认选中第一个', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [{ label: '部门领导审批', value: 'Dept_Leader' }],
        nodeParticipants: { Dept_Leader: [] },
        fallbackParticipants: fallback,
        targetNodeRequired: true
      }
    })
    const selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects[1].props('options')).toEqual(fallback)
    expect(selects[1].props('value')).toBe('ADMIN')

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '', targetNodeId: 'Dept_Leader', nextUser: 'ADMIN' }]
    ])
    wrapper.unmount()
  })

  it('提交：未选目标节点不展示处理人；候选/参与人异步到达后自动选中首个节点与首个参与人', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [],
        nodeParticipants: {},
        fallbackParticipants: [],
        targetNodeRequired: true
      }
    })
    expect(wrapper.findAllComponents({ name: 'NSelect' })).toHaveLength(0)

    await wrapper.setProps({
      targetNodes: [{ label: '部门领导审批', value: 'Dept_Leader' }],
      nodeParticipants: { Dept_Leader: [] },
      fallbackParticipants: fallback
    })
    const selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[0].props('value')).toBe('Dept_Leader')
    expect(selects[1].props('options')).toEqual(fallback)
    expect(selects[1].props('value')).toBe('ADMIN')
    wrapper.unmount()
  })

  it('退回：未选目标节点时不显示处理人；选择后显示该节点最新处理人并默认选中', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '退回任务',
        requireOpinion: false,
        targetNodes,
        nodeParticipants,
        fallbackParticipants: fallback
      }
    })
    expect(wrapper.findAllComponents({ name: 'NSelect' })).toHaveLength(1)

    await wrapper.findAll('.n-select')[0].setValue('Dept_Leader')
    let selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[1].props('options')).toEqual(nodeParticipants.Dept_Leader)
    expect(selects[1].props('value')).toBe('ZHANGSAN')

    await wrapper.findAll('.n-select')[0].setValue('Boss')
    selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects[1].props('options')).toEqual(nodeParticipants.Boss)
    expect(selects[1].props('value')).toBe('WANGWU')

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '', targetNodeId: 'Boss', nextUser: 'WANGWU' }]
    ])
    wrapper.unmount()
  })

  it('退回：所选被退回节点取不到最新处理人时用系统前 10 用户兜底', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '退回任务',
        requireOpinion: false,
        targetNodes,
        nodeParticipants: { Dept_Leader: [], Boss: [] },
        fallbackParticipants: fallback
      }
    })
    await wrapper.findAll('.n-select')[0].setValue('Dept_Leader')
    const selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects[1].props('options')).toEqual(fallback)
    expect(selects[1].props('value')).toBe('ADMIN')

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '', targetNodeId: 'Dept_Leader', nextUser: 'ADMIN' }]
    ])
    wrapper.unmount()
  })

  it('处理人下拉清空后确认不携带 nextUser', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [{ label: '部门领导审批', value: 'Dept_Leader' }],
        nodeParticipants,
        targetNodeRequired: true
      }
    })
    await wrapper.findAll('.n-select')[1].setValue('')
    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [{ opinion: '', targetNodeId: 'Dept_Leader' }]
    ])
    wrapper.unmount()
  })
})

describe('ApprovalModal 目标节点为结束（流程结束）无需处理人', () => {
  const fallback: SelectOption[] = [
    { label: 'admin', value: 'ADMIN' },
    { label: '李四', value: 'LISI' }
  ]
  const endNode: SelectOption = { label: '流程结束', value: 'End' }

  it('仅有结束节点：只显示目标节点下拉、不显示处理人，确认不携带 nextUser', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [endNode],
        endNodeIds: ['End'],
        nodeParticipants: { End: [] },
        fallbackParticipants: fallback,
        targetNodeRequired: true
      }
    })
    const selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(1)
    expect(selects[0].props('value')).toBe('End')

    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '', targetNodeId: 'End' }]])
    wrapper.unmount()
  })

  it('普通节点与结束节点切换：选结束隐藏处理人，切回普通节点恢复并默认选中首个参与人', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        targetNodes: [{ label: '部门领导审批', value: 'Dept_Leader' }, endNode],
        endNodeIds: ['End'],
        nodeParticipants: {
          Dept_Leader: [{ label: '张三', value: 'ZHANGSAN' }],
          End: []
        },
        fallbackParticipants: fallback,
        targetNodeRequired: true
      }
    })
    let selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[1].props('value')).toBe('ZHANGSAN')

    await wrapper.findAll('.n-select')[0].setValue('End')
    expect(wrapper.findAllComponents({ name: 'NSelect' })).toHaveLength(1)

    await wrapper.findAll('.n-select')[0].setValue('Dept_Leader')
    selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[1].props('value')).toBe('ZHANGSAN')

    await wrapper.findAll('.n-select')[0].setValue('End')
    await buttonByText(wrapper, '确定').trigger('click')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[{ opinion: '', targetNodeId: 'End' }]])
    wrapper.unmount()
  })
})

describe('ApprovalModal 提交场景下一节点与多实例选人', () => {
  const previews: NextNodePreview[] = [
    {
      nodeId: 'ParallelReview',
      label: '并行会审',
      multi: true,
      multiInstanceType: 'parallel',
      collectionVariable: 'reviewers',
      elementVariable: 'reviewer',
      cardinality: '${reviewers}',
      parallel: true,
      isEnd: false,
      participants: [
        { label: '李四', value: 'LISI' },
        { label: '张三', value: 'ZHANGSAN' }
      ]
    },
    {
      nodeId: 'Archive',
      label: '行政备案',
      multi: false,
      multiInstanceType: null,
      parallel: true,
      isEnd: false,
      participants: [{ label: '王五', value: 'WANGWU' }]
    }
  ]

  it('并行分支逐节点展示，多实例多选默认全选候选、普通节点单选默认首个；确认提交按节点带 nextAssignments', async () => {
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '提交审批', requireOpinion: false, nodePreviews: previews }
    })
    expect(wrapper.text()).toContain('并行会审')
    expect(wrapper.text()).toContain('并行分支')
    expect(wrapper.text()).toContain('并行多实例')
    expect(wrapper.text()).toContain('行政备案')
    const selects = wrapper.findAllComponents({ name: 'NSelect' })
    expect(selects).toHaveLength(2)
    expect(selects[0].props('multiple')).toBeTruthy()
    expect(selects[0].props('value')).toEqual(['LISI', 'ZHANGSAN'])
    expect(selects[1].props('multiple')).toBeFalsy()
    expect(selects[1].props('value')).toBe('WANGWU')

    await selects[0].vm.$emit('update:value', ['LISI'])
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('.confirm-assignments').text()).toContain('并行会审：李四')
    expect(wrapper.find('.confirm-assignments').text()).toContain('行政备案：王五')
    await buttonByText(wrapper, '确认执行').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([
      [
        {
          opinion: '',
          nextAssignments: [
            { nodeId: 'ParallelReview', users: ['LISI'] },
            { nodeId: 'Archive', users: ['WANGWU'] }
          ]
        }
      ]
    ])
    wrapper.unmount()
  })

  it('多实例节点无默认候选且未选择时本地拦截', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        nodePreviews: [{ ...previews[0], participants: [] }]
      }
    })
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toContain('请为节点「并行会审」至少选择一名处理人')
    expect(wrapper.find('.confirm-hint').exists()).toBe(false)
    wrapper.unmount()
  })

  it('固定数字基数多实例校验所选人数', async () => {
    const wrapper = mount(ApprovalModal, {
      props: {
        show: true,
        title: '提交审批',
        requireOpinion: false,
        nodePreviews: [{ ...previews[0], cardinality: '3' }]
      }
    })
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toContain('节点「并行会审」需要选择 3 名处理人')
    wrapper.unmount()
  })

  it('支持搜索全量系统用户：远程搜索结果加入下拉选项', async () => {
    vi.useFakeTimers()
    listUsers.mockResolvedValue({
      ok: true,
      data: [{ username: 'ZHAOLIU', realname: '赵六' }],
      count: 1,
      message: ''
    })
    const wrapper = mount(ApprovalModal, {
      props: { show: true, title: '提交审批', requireOpinion: false, nodePreviews: previews }
    })
    const select = wrapper.findAllComponents({ name: 'NSelect' })[1]
    select.vm.$emit('search', '赵')
    await vi.advanceTimersByTimeAsync(300)
    await flushPromises()
    expect(listUsers).toHaveBeenCalledWith('赵')
    expect(select.props('options')).toEqual(
      expect.arrayContaining([{ label: '赵六', value: 'ZHAOLIU' }])
    )
    wrapper.unmount()
    vi.useRealTimers()
  })
})
