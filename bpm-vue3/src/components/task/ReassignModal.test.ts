import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import type { SelectOption } from 'naive-ui'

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
    props: ['value', 'options', 'placeholder', 'clearable', 'filterable', 'loading'],
    template: '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in options" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'loading'],
    emits: ['click'],
    template: '<button class="n-button" @click="$emit(\'click\')"><slot /></button>'
  },
  NSpace: { name: 'NSpace', template: '<div class="n-space"><slot /></div>' }
}))

import ReassignModal from './ReassignModal.vue'

const userOptions: SelectOption[] = [
  { label: '张三（ZHANGSAN）', value: 'ZHANGSAN' },
  { label: '李四（LISI）', value: 'LISI' }
]

function buttonByText(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('.n-button').find((b) => b.text() === text)
  if (!button) throw new Error(`未找到按钮：${text}`)
  return button
}

describe('ReassignModal 加签弹窗（U-07）', () => {
  it('show=false 时不渲染；打开时重置表单', async () => {
    const wrapper = mount(ReassignModal, { props: { show: false, userOptions } })
    expect(wrapper.find('.n-modal').exists()).toBe(false)

    await wrapper.setProps({ show: true })
    expect(wrapper.find('.n-modal').exists()).toBe(true)
    expect((wrapper.find('.n-input').element as HTMLTextAreaElement).value).toBe('')
    expect((wrapper.findAll('.n-select')[1].element as HTMLSelectElement).value).toBe('')
    wrapper.unmount()
  })

  it('默认展示分办口径说明，切换方式后提示同步变化，均写明不含多人并行会签', async () => {
    const wrapper = mount(ReassignModal, { props: { show: true, userOptions } })
    expect(wrapper.find('.n-alert').text()).toContain('当前为分办')
    expect(wrapper.find('.n-alert').text()).toContain('不含多人并行会签')

    const selects = wrapper.findAll('.n-select')
    await selects[0].setValue('consult')
    expect(wrapper.find('.n-alert').text()).toContain('当前为委派')

    await selects[0].setValue('taskAssign')
    expect(wrapper.find('.n-alert').text()).toContain('当前为转办')
    expect(wrapper.find('.n-alert').text()).toContain('不含多人并行会签')
    wrapper.unmount()
  })

  it('未选处理人时给出本地提示，不 emit confirm', async () => {
    const wrapper = mount(ReassignModal, { props: { show: true, userOptions } })
    await buttonByText(wrapper, '确定').trigger('click')

    expect(wrapper.find('[role="alert"]').text()).toBe('请选择处理人')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('选择方式 + 处理人 + 意见后 emit 完整载荷', async () => {
    const wrapper = mount(ReassignModal, { props: { show: true, userOptions } })
    const selects = wrapper.findAll('.n-select')
    await selects[0].setValue('consult')
    await selects[1].setValue('LISI')
    await wrapper.find('.n-input').setValue('请协助审批')
    await buttonByText(wrapper, '确定').trigger('click')

    expect(wrapper.emitted('confirm')).toEqual([
      [{ mode: 'consult', nextUser: 'LISI', opinion: '请协助审批' }]
    ])
    wrapper.unmount()
  })

  it('选项加载失败时展示错误提示', () => {
    const wrapper = mount(ReassignModal, {
      props: { show: true, userOptions: [], usersError: '加载处理人列表失败' }
    })
    expect(wrapper.find('.field-tip--error').text()).toBe('加载处理人列表失败')
    wrapper.unmount()
  })

  it('取消 emit cancel 且关闭', async () => {
    const wrapper = mount(ReassignModal, { props: { show: true, userOptions } })
    await buttonByText(wrapper, '取消').trigger('click')

    expect(wrapper.emitted('cancel')).toHaveLength(1)
    expect(wrapper.emitted('update:show')).toEqual([[false]])
    wrapper.unmount()
  })
})
