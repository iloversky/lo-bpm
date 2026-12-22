import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'

vi.mock('naive-ui', () => ({
  NInput: {
    name: 'NInput',
    props: ['value', 'placeholder', 'disabled', 'type', 'size', 'autosize'],
    emits: ['update:value'],
    template: '<input class="n-input" :placeholder="placeholder" :disabled="disabled" :value="value" @input="$emit(\'update:value\', $event.target.value)" />'
  },
  NSelect: {
    name: 'NSelect',
    props: ['value', 'options', 'placeholder', 'size', 'clearable'],
    emits: ['update:value'],
    template: '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option value="">请选择</option><option v-for="opt in (options || [])" :key="opt.value" :value="opt.value">{{ opt.label }}</option></select>'
  },
  NCheckbox: {
    name: 'NCheckbox',
    props: ['checked', 'size'],
    emits: ['update:checked'],
    template: '<label class="n-checkbox"><input type="checkbox" :checked="checked" @change="$emit(\'update:checked\', $event.target.checked)" /><slot /></label>'
  },
  NButton: {
    name: 'NButton',
    props: ['type', 'size', 'disabled', 'text'],
    emits: ['click'],
    template: '<button class="n-button" :disabled="disabled" @click="$emit(\'click\')"><slot /></button>'
  }
}))

import EventProps from './EventProps.vue'
import DataProps from './DataProps.vue'
import ProcessDefinitionsProps from './ProcessDefinitionsProps.vue'
import PropertyPanel from './PropertyPanel.vue'

const moddle: ModdleLike = {
  create(type: string, attrs?: Record<string, unknown>): ModdleElement {
    return { $type: type, ...(attrs || {}) } as ModdleElement
  }
}

function sectionTitles(wrapper: ReturnType<typeof mount>): string[] {
  return wrapper.findAll('.prop-section__header').map((x) => x.text().replace('▸', '').trim())
}

function rootsOf(defs: ModdleElement): ModdleElement[] {
  return (defs.rootElements || []) as ModdleElement[]
}

function makeScope(extraRoots: ModdleElement[] = []) {
  const defs: ModdleElement = { $type: 'bpmn:Definitions', id: 'Defs_1', rootElements: [] }
  const proc: ModdleElement = { $type: 'bpmn:Process', id: 'proc_1', name: '流程', flowElements: [] }
  proc.$parent = defs
  defs.rootElements = [proc, ...extraRoots]
  return { defs, proc }
}

describe('冷门图元属性（D-27）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('EventProps 消息事件：选择 messageRef 绑定流程级 Message 定义并 emit change', async () => {
    const { defs, proc } = makeScope([{ $type: 'bpmn:Message', id: 'Message_1', name: '订单消息' }])
    const eventDef: ModdleElement = { $type: 'bpmn:MessageEventDefinition' }
    const bo: ModdleElement = { $type: 'bpmn:StartEvent', id: 'Start', eventDefinitions: [eventDef], $parent: proc }
    const wrapper = mount(EventProps, { props: { bo, moddle } })
    expect(rootsOf(defs).length).toBe(2)
    expect(wrapper.text()).toContain('消息事件定义')
    await wrapper.find('select').setValue('Message_1')
    expect((eventDef.messageRef as ModdleElement).id).toBe('Message_1')
    expect(wrapper.emitted('change')?.length).toBe(1)
  })

  it('EventProps 定时事件：编辑 timeDuration 写入 FormalExpression', async () => {
    const { proc } = makeScope()
    const eventDef: ModdleElement = { $type: 'bpmn:TimerEventDefinition' }
    const bo: ModdleElement = { $type: 'bpmn:IntermediateCatchEvent', id: 'Timer_1', eventDefinitions: [eventDef], $parent: proc }
    const wrapper = mount(EventProps, { props: { bo, moddle } })
    const durationInput = wrapper.find('input[placeholder*="P1D"]')
    await durationInput.setValue('PT30M')
    await nextTick()
    expect((eventDef.timeDuration as ModdleElement).$type).toBe('bpmn:FormalExpression')
    expect((eventDef.timeDuration as ModdleElement).body).toBe('PT30M')
  })

  it('EventProps 补偿事件：waitForCompletion 与 activityRef 可编辑', async () => {
    const { proc } = makeScope()
    const task: ModdleElement = { $type: 'bpmn:UserTask', id: 'Task_1', name: '任务' }
    ;(proc.flowElements as ModdleElement[]).push(task)
    const eventDef: ModdleElement = { $type: 'bpmn:CompensateEventDefinition', waitForCompletion: true }
    const bo: ModdleElement = { $type: 'bpmn:IntermediateThrowEvent', id: 'Comp_1', eventDefinitions: [eventDef], $parent: proc }
    const wrapper = mount(EventProps, { props: { bo, moddle } })
    await wrapper.find('input[placeholder*="Activity_1"]').setValue('Task_1')
    expect((eventDef.activityRef as ModdleElement).id).toBe('Task_1')
    await wrapper.find('input[type="checkbox"]').setValue(false)
    expect(eventDef.waitForCompletion).toBe(false)
  })

  it('DataProps 数据存储引用：无定义时可一键新建 DataStore 并引用（写入 Definitions.rootElements）', async () => {
    const { defs, proc } = makeScope()
    const bo: ModdleElement = { $type: 'bpmn:DataStoreReference', id: 'DSRef_1', $parent: proc }
    const wrapper = mount(DataProps, { props: { bo, moddle } })
    const addBtn = wrapper.findAll('button').find((b) => b.text().includes('新建数据存储定义并引用'))
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    const store = (bo.dataStoreRef as ModdleElement) || null
    expect(store).toBeTruthy()
    expect(store!.$type).toBe('bpmn:DataStore')
    expect(rootsOf(defs).some((el) => el.$type === 'bpmn:DataStore')).toBe(true)
    expect(wrapper.emitted('change')?.length).toBeGreaterThanOrEqual(1)
  })

  it('ProcessDefinitionsProps：消息/信号/数据存储/错误定义增删改并保留 Process 根元素', async () => {
    const { defs } = makeScope()
    const wrapper = mount(ProcessDefinitionsProps, { props: { bo: defs, moddle } })
    const addMessageBtn = wrapper.findAll('button').find((b) => b.text().includes('添加'))
    expect(addMessageBtn).toBeTruthy()
    await addMessageBtn!.trigger('click')
    const message = (defs.rootElements as ModdleElement[]).find((el) => el.$type === 'bpmn:Message')!
    expect(message).toBeTruthy()
    expect(message.id).toBe('Message_1')
    expect((defs.rootElements as ModdleElement[]).some((el) => el.$type === 'bpmn:Process')).toBe(true)

    const nameInputs = wrapper.findAll('input[placeholder="名称"]')
    await nameInputs[0].setValue('订单消息')
    expect(message.name).toBe('订单消息')

    const delBtn = wrapper.findAll('button').find((b) => b.text().includes('删除'))
    await delBtn!.trigger('click')
    expect((defs.rootElements as ModdleElement[]).some((el) => el.$type === 'bpmn:Message')).toBe(false)
    expect(rootsOf(defs).length).toBe(1)
  })

  it('PropertyPanel：事件/数据引用/事件子流程/根定义分组按元素类型渲染', () => {
    const { defs, proc } = makeScope()
    const event = mount(PropertyPanel, {
      props: {
        bo: { $type: 'bpmn:StartEvent', id: 'Start', eventDefinitions: [{ $type: 'bpmn:MessageEventDefinition' }], $parent: proc },
        processBo: proc,
        moddle
      }
    })
    expect(sectionTitles(event)).toEqual(
      expect.arrayContaining(['通用', '事件定义', '监听器'])
    )
    event.unmount()

    const dataRef = mount(PropertyPanel, {
      props: { bo: { $type: 'bpmn:DataStoreReference', id: 'DSRef_1', $parent: proc }, processBo: proc, moddle }
    })
    expect(sectionTitles(dataRef)).toEqual(
      expect.arrayContaining(['通用', '数据引用', '监听器'])
    )
    dataRef.unmount()

    const sub = mount(PropertyPanel, {
      props: { bo: { $type: 'bpmn:SubProcess', id: 'Sub_1', triggeredByEvent: true, $parent: proc }, processBo: proc, moddle }
    })
    expect(sub.text()).toContain('事件子流程（triggeredByEvent）')
    sub.unmount()

    const processPanel = mount(PropertyPanel, { props: { bo: null, processBo: proc, moddle } })
    expect(sectionTitles(processPanel)).toEqual(
      expect.arrayContaining(['消息 / 信号 / 数据存储定义'])
    )
    expect(rootsOf(defs).length).toBe(1)
    processPanel.unmount()
  })
})