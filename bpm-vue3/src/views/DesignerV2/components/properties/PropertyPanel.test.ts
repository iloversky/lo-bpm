import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'

vi.mock('naive-ui', () => ({
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'disabled', 'type', 'size', 'autosize'],
    emits: ['update:value'],
    template:
      '<textarea v-if="type === \'textarea\'" class="n-input" :placeholder="placeholder" :disabled="disabled" :value="value" @input="$emit(\'update:value\', $event.target.value)" /><input v-else class="n-input" :placeholder="placeholder" :disabled="disabled" :value="value" @input="$emit(\'update:value\', $event.target.value)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'placeholder', 'size'],
    emits: ['update:value'],
    template:
      '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="opt in (options || [])" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NCheckbox: {
    name: 'NCheckbox',
    props: ['checked', 'size'],
    emits: ['update:checked'],
    template:
      '<label class="n-checkbox"><input type="checkbox" :checked="checked" @change="$emit(\'update:checked\', $event.target.checked)" /><slot /></label>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'size', 'disabled', 'text', 'secondary'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="disabled" @click="$emit(\'click\')"><slot /></button>'
  }
}))

import PropertyPanel from './PropertyPanel.vue'

const moddle: ModdleLike = {
  create(type: string, attrs?: Record<string, unknown>): ModdleElement {
    return { $type: type, ...(attrs || {}) } as ModdleElement
  }
}

function processBo(): ModdleElement {
  return { $type: 'bpmn:Process', id: 'process_1', name: '流程名称' }
}

function userTask(): ModdleElement {
  return { $type: 'bpmn:UserTask', id: 'UserTask_1', name: '审批节点', $attrs: {} }
}

function serviceTask(): ModdleElement {
  return { $type: 'bpmn:ServiceTask', id: 'ServiceTask_1', name: '服务节点', $attrs: {} }
}

function sequenceFlow(): ModdleElement {
  return { $type: 'bpmn:SequenceFlow', id: 'Flow_1', name: '' }
}

function sectionTitles(wrapper: ReturnType<typeof mount>): string[] {
  return wrapper.findAll('.prop-section__header').map((x) => x.text().replace('▸', '').trim())
}

describe('PropertyPanel 属性面板', () => {
  it('未选中节点时显示流程属性与流程级分组', () => {
    const wrapper = mount(PropertyPanel, {
      props: { bo: null, processBo: processBo(), moddle, processName: '请假流程', processDescription: '流程说明' }
    })
    expect(wrapper.find('.prop-group-title').text()).toBe('流程属性')
    const titles = sectionTitles(wrapper)
    expect(titles).toContain('通用')
    expect(titles).toContain('监听器')
    expect(titles).not.toContain('分配（办理人 / formKey）')
    // 流程属性直接展示流程名称/描述，不再出现“节点名称”占位
    expect((wrapper.find('input[placeholder="请输入流程名称"]').element as HTMLInputElement).value).toBe('请假流程')
    expect((wrapper.find('textarea[placeholder="选填，请输入流程描述"]').element as HTMLTextAreaElement).value).toBe('流程说明')
    expect(wrapper.find('input[placeholder="节点名称"]').exists()).toBe(false)
  })

  it('流程属性直接编辑流程名称/描述：emit process-meta-change，不直接改 BPMN process.name', async () => {
    const bo = processBo()
    const wrapper = mount(PropertyPanel, {
      props: { bo: null, processBo: bo, moddle, processName: '请假流程', processDescription: '原描述' }
    })
    await wrapper.find('input[placeholder="请输入流程名称"]').setValue('请假流程 V2')
    await wrapper.find('textarea[placeholder="选填，请输入流程描述"]').setValue('新描述')
    const events = wrapper.emitted('process-meta-change') || []
    expect(events[0]?.[0]).toEqual({ name: '请假流程 V2', description: '原描述' })
    expect(events[1]?.[0]).toEqual({ name: '请假流程', description: '新描述' })
    expect(bo.name).toBe('流程名称')
  })

  it('选中 UserTask 时渲染节点分组，编辑名称/设置办理人/监听器/知会 emit change 并修改业务对象', async () => {
    const bo = userTask()
    const wrapper = mount(PropertyPanel, { props: { bo, processBo: processBo(), moddle } })
    const titles = sectionTitles(wrapper)
    expect(titles).toEqual(
      expect.arrayContaining(['通用', '分配（办理人 / formKey）', '到期日期', '表单属性', '多实例', '监听器', '知会设置（待阅）'])
    )
    expect(wrapper.find('.prop-group-title').text()).toContain('UserTask')

    // 通用-名称
    const nameInput = wrapper.find('input[placeholder="节点名称"]')
    await nameInput.setValue('审批节点改名')
    expect(bo.name).toBe('审批节点改名')

    // 分配-办理人（flowable:assignee）
    const assigneeInput = wrapper.find('input[placeholder*="登录名或表达式"]')
    await assigneeInput.setValue('${nextUser}')
    await nextTick()
    expect((bo.$attrs as Record<string, unknown>)['flowable:assignee']).toBe('${nextUser}')

    // 到期日期
    const dueInput = wrapper.find('input[placeholder*="P1D"]')
    await dueInput.setValue('P1D')
    await nextTick()
    expect((bo.$attrs as Record<string, unknown>)['flowable:dueDate']).toBe('P1D')

    expect(wrapper.emitted('change')?.length).toBeGreaterThanOrEqual(3)
  })

  it('选中 ServiceTask 渲染服务任务组并写入 flowable:class + Field', async () => {
    const bo = serviceTask()
    const wrapper = mount(PropertyPanel, { props: { bo, processBo: processBo(), moddle } })
    const titles = sectionTitles(wrapper)
    expect(titles).toContain('服务任务')
    expect(titles).not.toContain('分配（办理人 / formKey）')
    expect(titles).not.toContain('知会设置（待阅）')

    await wrapper.find('input[placeholder*="com.example.MyDelegate"]').setValue('com.test.Svc')
    expect((bo.$attrs as Record<string, unknown>)['flowable:class']).toBe('com.test.Svc')

    const addFieldBtn = wrapper.findAll('button').find((b) => b.text().includes('添加字段'))
    expect(addFieldBtn).toBeTruthy()
    await addFieldBtn!.trigger('click')
    await nextTick()
    const fieldInputs = wrapper.findAll('input[placeholder="字段名"]')
    expect(fieldInputs.length).toBe(1)
    await fieldInputs[0].setValue('bizKey')
    await wrapper.find('input[placeholder="字段值"]').setValue('abc')
    await nextTick()
    const ext = bo.extensionElements as { values?: ModdleElement[] } | undefined
    const values = ext?.values || []
    expect(values.some((v) => v.$type === 'flowable:Field' && v.name === 'bizKey' && v.stringValue === 'abc')).toBe(true)
  })

  it('选中 SequenceFlow 渲染流转条件组并写入 conditionExpression', async () => {
    const bo = sequenceFlow()
    const wrapper = mount(PropertyPanel, { props: { bo, processBo: processBo(), moddle } })
    expect(wrapper.find('.prop-group-title').text()).toContain('SequenceFlow')
    expect(sectionTitles(wrapper)).toContain('流转条件')

    const flowSection = wrapper.findAll('.prop-section').find((s) => s.text().includes('流转条件'))
    expect(flowSection).toBeTruthy()
    const textarea = flowSection!.find('textarea')
    expect(textarea.exists()).toBe(true)
    await textarea.setValue('${approved == true}')
    await nextTick()
    const expr = bo.conditionExpression as ModdleElement
    expect(expr).toBeTruthy()
    expect(expr.$type).toBe('bpmn:FormalExpression')
    expect(expr.body).toBe('${approved == true}')
  })
})