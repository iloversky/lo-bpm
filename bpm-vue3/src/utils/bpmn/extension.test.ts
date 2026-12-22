import { describe, expect, it } from 'vitest'
import { BpmnModdle } from 'bpmn-moddle'
import { ENGINE } from './engine'
import { engineModdleDescriptor } from './moddle'
import {
  getEngineAttr,
  getExtensionElements,
  setEngineAttr,
  type ModdleElement
} from './extension'
import { readCcConfig, writeCcConfig } from './ccConfig'

function createModdle(): BpmnModdle {
  return new BpmnModdle({ [ENGINE.moduleKey]: engineModdleDescriptor })
}

function findProcess(root: ModdleElement): ModdleElement {
  const rootElements = root.rootElements as ModdleElement[]
  const proc = rootElements.find((el) => el.$type === 'bpmn:Process')
  if (!proc) throw new Error('process not found')
  return proc
}

function findFlowElement(proc: ModdleElement, id: string): ModdleElement {
  const list = proc.flowElements as ModdleElement[]
  const found = list.find((el) => String(el.id) === id)
  if (!found) throw new Error(`flow element not found: ${id}`)
  return found
}

const SAMPLE_XML = `<?xml version="1.0" encoding="UTF-8"?>
<bpmn2:definitions xmlns:bpmn2="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:flowable="http://flowable.org/bpmn" id="diag" targetNamespace="http://bpmn.io/schema/bpmn">
  <bpmn2:process id="proc_1" name="测试流程" isExecutable="true">
    <bpmn2:startEvent id="Start" />
    <bpmn2:userTask id="Task_1" name="审批" flowable:assignee="\${nextUser}" flowable:formKey="Role:Leader" flowable:candidateUsers="a,b" flowable:dueDate="P1D">
      <bpmn2:extensionElements>
        <flowable:ccConfig ccType="USER" ccValue="LISI" />
        <flowable:ccConfig ccType="STARTER" ccValue="" />
        <flowable:formProperty id="f1" name="金额" type="string" required="true">
          <flowable:value id="v1" name="选项1" />
        </flowable:formProperty>
        <flowable:taskListener event="create" class="com.x.L" />
        <flowable:executionListener event="end" expression="\${x}">
          <flowable:field name="f"><flowable:string>v</flowable:string></flowable:field>
        </flowable:executionListener>
      </bpmn2:extensionElements>
    </bpmn2:userTask>
    <bpmn2:serviceTask id="Svc" flowable:class="com.x.D">
      <bpmn2:extensionElements>
        <flowable:field name="a" stringValue="b" />
        <flowable:field name="c" expression="\${y}" />
      </bpmn2:extensionElements>
    </bpmn2:serviceTask>
    <bpmn2:callActivity id="Call" calledElement="x">
      <bpmn2:extensionElements>
        <flowable:in source="a" target="b" />
        <flowable:out sourceExpression="\${c}" target="d" />
      </bpmn2:extensionElements>
    </bpmn2:callActivity>
    <bpmn2:endEvent id="End" />
  </bpmn2:process>
</bpmn2:definitions>`

describe('engine moddle 扩展描述与往返', () => {
  it('解析 activiti 扩展属性与扩展元素，并在导出时完整保留', async () => {
    const moddle = createModdle()
    const { rootElement } = await moddle.fromXML(SAMPLE_XML)
    const proc = findProcess(rootElement as ModdleElement)
    const task = findFlowElement(proc, 'Task_1')

    expect(getEngineAttr(task, 'assignee')).toBe('${nextUser}')
    expect(getEngineAttr(task, 'formKey')).toBe('Role:Leader')
    expect(getEngineAttr(task, 'dueDate')).toBe('P1D')
    expect(readCcConfig(task)).toEqual([
      { ccType: 'USER', ccValue: 'LISI' },
      { ccType: 'STARTER', ccValue: '' }
    ])

    const formProperty = getExtensionElements(task, 'FormProperty')[0] as ModdleElement & {
      values?: Array<{ id: string; name: string }>
    }
    expect(formProperty).toBeTruthy()
    expect(formProperty.values).toHaveLength(1)
    expect(formProperty.values?.[0]).toMatchObject({ id: 'v1', name: '选项1' })
    expect(getExtensionElements(task, 'TaskListener')).toHaveLength(1)
    expect(getExtensionElements(task, 'ExecutionListener')).toHaveLength(1)

    const serviceTask = findFlowElement(proc, 'Svc')
    expect(getExtensionElements(serviceTask, 'Field')).toHaveLength(2)
    const callActivity = findFlowElement(proc, 'Call')
    expect(getExtensionElements(callActivity, 'In')).toHaveLength(1)
    expect(getExtensionElements(callActivity, 'Out')).toHaveLength(1)

    const { xml } = await moddle.toXML(rootElement, { format: true })
    expect(xml).toContain('flowable:assignee="${nextUser}"')
    expect(xml).toContain('flowable:formKey="Role:Leader"')
    expect(xml).toContain('ccConfig ccType="USER" ccValue="LISI"')
    expect(xml).toContain('ccConfig ccType="STARTER" ccValue=""')
    expect(xml).toContain('<flowable:value id="v1" name="选项1" />')
    expect(xml).toContain('<flowable:taskListener event="create" class="com.x.L" />')
    expect(xml).toContain('<flowable:string>v</flowable:string>')
    expect(xml).toContain('<flowable:field name="c" expression="${y}" />')
    expect(xml).toContain('<flowable:in source="a" target="b" />')
    expect(xml).toContain('<flowable:out sourceExpression="${c}" target="d" />')
  })

  it('setEngineAttr 新增/删除扩展属性并同步到导出 XML', async () => {
    const moddle = createModdle()
    const { rootElement } = await moddle.fromXML(SAMPLE_XML)
    const task = findFlowElement(findProcess(rootElement as ModdleElement), 'Task_1')

    setEngineAttr(task, 'priority', '50')
    setEngineAttr(task, 'candidateUsers', '')
    setEngineAttr(task, 'assignee', '')

    expect(getEngineAttr(task, 'priority')).toBe('50')
    expect(getEngineAttr(task, 'candidateUsers')).toBe('')
    expect(getEngineAttr(task, 'assignee')).toBe('')

    const { xml } = await moddle.toXML(rootElement, { format: true })
    expect(xml).toContain('flowable:priority="50"')
    expect(xml).not.toContain('candidateUsers')
    expect(xml).not.toContain('flowable:assignee')
    expect(xml).toContain('flowable:formKey="Role:Leader"')
  })

  it('writeCcConfig 覆盖 ccConfig 且保留其他扩展元素', async () => {
    const moddle = createModdle()
    const { rootElement } = await moddle.fromXML(SAMPLE_XML)
    const task = findFlowElement(findProcess(rootElement as ModdleElement), 'Task_1')

    writeCcConfig(task, moddle as unknown as Parameters<typeof writeCcConfig>[1], [
      { ccType: 'ROLE', ccValue: 'Leader' },
      { ccType: 'SUBMITTER', ccValue: '' }
    ])

    expect(readCcConfig(task)).toEqual([
      { ccType: 'ROLE', ccValue: 'Leader' },
      { ccType: 'SUBMITTER', ccValue: '' }
    ])
    expect(getExtensionElements(task, 'TaskListener')).toHaveLength(1)
    expect(getExtensionElements(task, 'FormProperty')).toHaveLength(1)

    const { xml } = await moddle.toXML(rootElement, { format: true })
    expect(xml).toContain('ccConfig ccType="ROLE" ccValue="Leader"')
    expect(xml).toContain('ccConfig ccType="SUBMITTER" ccValue=""')
    expect(xml).not.toContain('ccValue="LISI"')
    expect(xml).toContain('taskListener')
  })

  it('清空 ccConfig 后若节点无其他扩展元素则移除 extensionElements', async () => {
    const moddle = createModdle()
    const xml = `<?xml version="1.0" encoding="UTF-8"?>
<bpmn2:definitions xmlns:bpmn2="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:flowable="http://flowable.org/bpmn" id="diag" targetNamespace="http://bpmn.io/schema/bpmn">
  <bpmn2:process id="proc_1" isExecutable="true">
    <bpmn2:userTask id="Task_1" name="审批">
      <bpmn2:extensionElements>
        <flowable:ccConfig ccType="USER" ccValue="LISI" />
      </bpmn2:extensionElements>
    </bpmn2:userTask>
  </bpmn2:process>
</bpmn2:definitions>`
    const { rootElement } = await moddle.fromXML(xml)
    const task = findFlowElement(findProcess(rootElement as ModdleElement), 'Task_1')
    expect(readCcConfig(task)).toHaveLength(1)

    writeCcConfig(task, moddle as unknown as Parameters<typeof writeCcConfig>[1], [])
    expect(readCcConfig(task)).toEqual([])
    expect(task.extensionElements).toBeUndefined()

    const { xml: out } = await moddle.toXML(rootElement, { format: true })
    expect(out).not.toContain('extensionElements')
    expect(out).not.toContain('ccConfig')
  })
})