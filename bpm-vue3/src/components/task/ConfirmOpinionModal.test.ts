import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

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
    emits: ['update:value'],
    template:
      '<textarea class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)"></textarea>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'loading'],
    emits: ['click'],
    template: '<button class="n-button" @click="$emit(\'click\')"><slot /></button>'
  },
  NSpace: {
    name: 'NSpace',
    props: ['justify', 'vertical', 'size'],
    template: '<div class="n-space"><slot /></div>'
  }
}))

import ConfirmOpinionModal from './ConfirmOpinionModal.vue'

function buttonByText(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('.n-button').find((b) => b.text() === text)
  if (!button) throw new Error(`未找到按钮：${text}`)
  return button
}

describe('ConfirmOpinionModal 确认与原因弹窗（U-13/U-14）', () => {
  it('show=false 不渲染；打开时重置输入与错误', async () => {
    const wrapper = mount(ConfirmOpinionModal, { props: { show: false, title: '终止流程' } })
    expect(wrapper.find('.n-modal').exists()).toBe(false)

    await wrapper.setProps({ show: true })
    expect(wrapper.find('.n-modal').exists()).toBe(true)
    expect((wrapper.find('textarea.n-input').element as HTMLTextAreaElement).value).toBe('')

    await wrapper.find('textarea.n-input').setValue('原因')
    await wrapper.setProps({ show: false })
    await wrapper.setProps({ show: true })
    expect((wrapper.find('textarea.n-input').element as HTMLTextAreaElement).value).toBe('')
    wrapper.unmount()
  })

  it('展示顶部说明与原因标签；原因必填时空白提交只给出本地提示', async () => {
    const wrapper = mount(ConfirmOpinionModal, {
      props: {
        show: true,
        title: '终止流程',
        tip: '确认终止该流程？',
        opinionLabel: '终止原因',
        requireOpinion: true,
        confirmText: '确认终止'
      }
    })
    expect(wrapper.find('.n-alert').text()).toBe('确认终止该流程？')
    expect(wrapper.find('.field-label').text()).toContain('终止原因')

    await wrapper.find('textarea.n-input').setValue('   ')
    await buttonByText(wrapper, '确认终止').trigger('click')

    expect(wrapper.find('[role="alert"]').text()).toBe('请填写终止原因')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('填写后确认：emit 去空格后的原因', async () => {
    const wrapper = mount(ConfirmOpinionModal, {
      props: { show: true, title: '终止流程', requireOpinion: true, opinionLabel: '终止原因' }
    })
    await wrapper.find('textarea.n-input').setValue('  不再需要  ')
    await buttonByText(wrapper, '确定').trigger('click')

    expect(wrapper.emitted('confirm')).toEqual([['不再需要']])
    wrapper.unmount()
  })

  it('原因非必填时空白可直接确认，emit 空串；填了内容则 trim', async () => {
    const wrapper = mount(ConfirmOpinionModal, {
      props: { show: true, title: '撤回流程', confirmText: '确认撤回' }
    })
    await buttonByText(wrapper, '确认撤回').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([['']])

    await wrapper.find('textarea.n-input').setValue(' 发起人撤回 ')
    await buttonByText(wrapper, '确认撤回').trigger('click')
    expect(wrapper.emitted('confirm')).toEqual([[''], ['发起人撤回']])
    wrapper.unmount()
  })

  it('输入后清除校验错误；取消 emit cancel 且关闭', async () => {
    const wrapper = mount(ConfirmOpinionModal, {
      props: { show: true, title: '终止流程', requireOpinion: true, opinionLabel: '终止原因' }
    })
    await buttonByText(wrapper, '确定').trigger('click')
    expect(wrapper.find('[role="alert"]').exists()).toBe(true)

    await wrapper.find('textarea.n-input').setValue('原因')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    await buttonByText(wrapper, '取消').trigger('click')
    expect(wrapper.emitted('cancel')).toHaveLength(1)
    expect(wrapper.emitted('update:show')).toEqual([[false]])
    wrapper.unmount()
  })
})
