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
    props: ['value', 'placeholder', 'clearable'],
    emits: ['update:value', 'keyup'],
    template:
      '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" @keyup="$emit(\'keyup\', $event)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'placeholder', 'loading', 'filterable', 'clearable'],
    emits: ['update:value'],
    template:
      '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in options" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'loading', 'size', 'secondary', 'quaternary', 'tiny'],
    emits: ['click'],
    template: '<button class="n-button" @click="$emit(\'click\')"><slot /></button>'
  },
  NSpace: {
    name: 'NSpace',
    props: ['justify', 'vertical', 'size'],
    template: '<div class="n-space"><slot /></div>'
  }
}))

import StartProcModal from './StartProcModal.vue'

const processOptions: SelectOption[] = [
  { label: '测试流程demo（v1）', value: 'PROC_DEMO' },
  { label: '请假流程（v3）', value: 'PROC_LEAVE' }
]

function buttonByText(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('.n-button').find((b) => b.text() === text)
  if (!button) throw new Error(`未找到按钮：${text}`)
  return button
}

interface ConfirmPayload {
  procDefKey: string
  busKey: string
  variables: Record<string, string>
}

function confirmPayload(wrapper: ReturnType<typeof mount>): ConfirmPayload[] {
  return (wrapper.emitted('confirm') ?? []).map((args) => args[0] as ConfirmPayload)
}

describe('StartProcModal 启动流程弹窗（U-12）', () => {
  it('show=false 不渲染；打开时重置表单并预填 nextUser=默认登录人', async () => {
    const wrapper = mount(StartProcModal, {
      props: { show: false, processOptions, defaultNextUser: 'ADMIN' }
    })
    expect(wrapper.find('.n-modal').exists()).toBe(false)

    await wrapper.setProps({ show: true })
    expect(wrapper.find('.n-modal').exists()).toBe(true)
    expect((wrapper.find('input.bus-input').element as HTMLInputElement).value).toBe('')
    expect(wrapper.find('input.var-key').element).toHaveProperty('value', 'nextUser')
    expect(wrapper.find('input.var-value').element).toHaveProperty('value', 'ADMIN')

    // 修改后关闭再打开应重置
    await wrapper.find('input.bus-input').setValue('BX-1')
    await wrapper.setProps({ show: false })
    await wrapper.setProps({ show: true })
    expect((wrapper.find('input.bus-input').element as HTMLInputElement).value).toBe('')
    wrapper.unmount()
  })

  it('流程选项加载失败时展示错误提示', () => {
    const wrapper = mount(StartProcModal, {
      props: { show: true, processOptions: [], processesError: '暂无可发起的已部署流程' }
    })
    expect(wrapper.find('.n-alert').text()).toBe('暂无可发起的已部署流程')
    wrapper.unmount()
  })

  it('未选流程时本地提示“请选择流程”，不 emit confirm', async () => {
    const wrapper = mount(StartProcModal, { props: { show: true, processOptions } })
    await buttonByText(wrapper, '启动').trigger('click')

    expect(wrapper.find('[role="alert"]').text()).toBe('请选择流程')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('未填业务单号时本地提示“请填写业务单号”，不 emit confirm', async () => {
    const wrapper = mount(StartProcModal, { props: { show: true, processOptions } })
    await wrapper.find('select.n-select').setValue('PROC_DEMO')
    await buttonByText(wrapper, '启动').trigger('click')

    expect(wrapper.find('[role="alert"]').text()).toBe('请填写业务单号')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('变量行校验：有值无变量名提示“流程变量名不能为空”，重复变量名被拦截', async () => {
    const wrapper = mount(StartProcModal, {
      props: { show: true, processOptions, defaultNextUser: 'ADMIN' }
    })
    await wrapper.find('select.n-select').setValue('PROC_DEMO')
    await wrapper.find('input.bus-input').setValue('BX-001')

    await wrapper.find('input.var-key').setValue('  ')
    await buttonByText(wrapper, '启动').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toBe('流程变量名不能为空')
    expect(wrapper.emitted('confirm')).toBeUndefined()

    await wrapper.find('input.var-key').setValue('nextUser')
    await buttonByText(wrapper, '+ 添加变量').trigger('click')
    const keys = wrapper.findAll('input.var-key')
    await keys[1].setValue('nextUser')
    await buttonByText(wrapper, '启动').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toBe('流程变量 nextUser 重复')
    expect(wrapper.emitted('confirm')).toBeUndefined()
    wrapper.unmount()
  })

  it('可增删变量行，确认时 emit 流程 key、去空格 busKey 与变量对象（空行跳过）', async () => {
    const wrapper = mount(StartProcModal, {
      props: { show: true, processOptions, defaultNextUser: 'ADMIN' }
    })
    await wrapper.find('select.n-select').setValue('PROC_DEMO')
    await wrapper.find('input.bus-input').setValue('  BX-001  ')

    await buttonByText(wrapper, '+ 添加变量').trigger('click')
    await buttonByText(wrapper, '+ 添加变量').trigger('click')
    await buttonByText(wrapper, '+ 添加变量').trigger('click')
    expect(wrapper.findAll('input.var-key')).toHaveLength(4)

    // 第 2 行：dept=研发部；第 3 行整行留空跳过；第 4 行删除
    await wrapper.findAll('input.var-key')[1].setValue(' dept ')
    await wrapper.findAll('input.var-value')[1].setValue(' 研发部 ')
    await wrapper.findAll('.var-remove')[3].trigger('click')
    expect(wrapper.findAll('input.var-key')).toHaveLength(3)

    await buttonByText(wrapper, '启动').trigger('click')

    expect(confirmPayload(wrapper)).toEqual([
      { procDefKey: 'PROC_DEMO', busKey: 'BX-001', variables: { nextUser: 'ADMIN', dept: '研发部' } }
    ])
    wrapper.unmount()
  })

  it('删除默认 nextUser 行后变量对象为空', async () => {
    const wrapper = mount(StartProcModal, {
      props: { show: true, processOptions, defaultNextUser: 'ADMIN' }
    })
    await wrapper.find('select.n-select').setValue('PROC_LEAVE')
    await wrapper.find('input.bus-input').setValue('BX-002')
    await wrapper.find('.var-remove').trigger('click')
    await buttonByText(wrapper, '启动').trigger('click')

    expect(confirmPayload(wrapper)).toEqual([
      { procDefKey: 'PROC_LEAVE', busKey: 'BX-002', variables: {} }
    ])
    wrapper.unmount()
  })

  it('取消 emit cancel 且关闭', async () => {
    const wrapper = mount(StartProcModal, { props: { show: true, processOptions } })
    await buttonByText(wrapper, '取消').trigger('click')

    expect(wrapper.emitted('cancel')).toHaveLength(1)
    expect(wrapper.emitted('update:show')).toEqual([[false]])
    wrapper.unmount()
  })
})
