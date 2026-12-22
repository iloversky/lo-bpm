import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

vi.mock('naive-ui', () => ({
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'size'],
    emits: ['update:value'],
    template: '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" />'
  },
  NInputNumber: {
    name: 'NInputNumber',
    props: ['value', 'min', 'max', 'step', 'size'],
    emits: ['update:value'],
    template: '<input class="n-input-number" type="number" :value="value" @input="$emit(\'update:value\', Number($event.target.value))" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'size'],
    emits: ['update:value'],
    template: '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in (options || [])" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NCheckbox: {
    name: 'NCheckbox',
    props: ['checked', 'size'],
    emits: ['update:checked'],
    template: '<label class="n-checkbox"><input type="checkbox" :checked="checked" @change="$emit(\'update:checked\', $event.target.checked)" /><slot /></label>'
  }
}))

import ApprovalSemanticsProps from './ApprovalSemanticsProps.vue'
import type { ModdleElement } from '@/utils/bpmn/extension'

function makeBo(attrs: Record<string, string> = {}): ModdleElement {
  return { $type: 'bpmn:UserTask', id: 'Task_1', $attrs: { ...attrs } } as ModdleElement
}

function makeMultiBo(attrs: Record<string, string> = {}): ModdleElement {
  return {
    $type: 'bpmn:UserTask',
    id: 'Task_Multi',
    $attrs: { ...attrs },
    loopCharacteristics: { $type: 'bpmn:MultiInstanceLoopCharacteristics', isSequential: false }
  } as unknown as ModdleElement
}

describe('签批语义属性（B-03，完成条件统一以 BPMN 标准为准）', () => {
  it('不显示多实例完成条件并清理历史 approvalCompletionCondition', async () => {
    const bo = makeBo({ 'flowable:approvalCompletionCondition': 'ratio:0.6' })
    const wrapper = mount(ApprovalSemanticsProps, { props: { bo } })
    expect(wrapper.text()).not.toContain('多实例完成条件')
    expect(wrapper.findAll('select').length).toBe(2)
    await wrapper.find('select').setValue('skip')
    expect(bo.$attrs?.['flowable:approvalAdjacentPolicy']).toBe('skip')
    expect(bo.$attrs?.['flowable:approvalCompletionCondition']).toBeUndefined()
    expect(bo.$attrs?.['flowable:approvalRejectPolicy']).toBe('none')
    expect(bo.$attrs?.['flowable:approvalDedupe']).toBe('true')
    expect(bo.$attrs?.['flowable:approvalAutoPassEnabled']).toBe('false')
    expect(wrapper.emitted('change')?.length).toBeGreaterThan(0)
  })

  it('多实例节点同样不显示签批语义的完成条件，且不改写 BPMN 标准完成条件', async () => {
    const bo = makeMultiBo()
    const completionCondition = { $type: 'bpmn:FormalExpression', body: '${nrOfCompletedInstances >= 2}' }
    ;(bo as unknown as { loopCharacteristics: Record<string, unknown> }).loopCharacteristics.completionCondition = completionCondition
    const wrapper = mount(ApprovalSemanticsProps, { props: { bo } })
    expect(wrapper.text()).not.toContain('多实例完成条件')
    expect(wrapper.findAll('select').length).toBe(2)
    await wrapper.find('select').setValue('skip')
    expect(bo.$attrs?.['flowable:approvalCompletionCondition']).toBeUndefined()
    expect((bo as unknown as { loopCharacteristics: Record<string, unknown> }).loopCharacteristics.completionCondition).toBe(completionCondition)
  })

  it('回显已有配置并切换驳回条件 count/ratio', async () => {
    const bo = makeBo({
      'flowable:approvalAdjacentPolicy': 'merge',
      'flowable:approvalRejectPolicy': 'count:2',
      'flowable:approvalAutoPassEnabled': 'true'
    })
    const wrapper = mount(ApprovalSemanticsProps, { props: { bo } })
    expect((wrapper.find('select').element as HTMLSelectElement).value).toBe('merge')
    const selects = wrapper.findAll('select')
    await selects[1].setValue('count')
    await wrapper.find('.n-input-number').setValue('3')
    expect(bo.$attrs?.['flowable:approvalRejectPolicy']).toBe('count:3')
    await wrapper.find('.n-checkbox input[type="checkbox"]').setValue(false)
    expect(bo.$attrs?.['flowable:approvalDedupe']).toBe('false')
  })

  it('非法驳回票数不写入并显示错误', async () => {
    const bo = makeBo()
    const wrapper = mount(ApprovalSemanticsProps, { props: { bo } })
    const selects = wrapper.findAll('select')
    await selects[1].setValue('count')
    const num = wrapper.find('.n-input-number')
    await num.setValue('0')
    expect(bo.$attrs?.['flowable:approvalRejectPolicy']).toBe('count:1')
    expect(wrapper.text()).toContain('驳回票数必须为正整数')
  })
})