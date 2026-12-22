import { describe, expect, it } from 'vitest'
import { canonicalizeBpmn, compareBpmnCanonical } from './canonicalize'

/** 经典版设计器风格 XML（前缀 bpmn、带 DI 坐标、xsi:type、扩展元素顺序与新版不同） */
const oldXml = `<?xml version="1.0" encoding="UTF-8"?>
<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
  xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI"
  xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC"
  xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI"
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="http://www.activiti.org/processdef">
  <bpmn:process id="leave" name="请假流程" isExecutable="true">
    <bpmn:startEvent id="Start" name="开始" />
    <bpmn:userTask id="Approve" name="经理审批" flowable:assignee="ADMIN" flowable:formKey="Role:Leader" flowable:dueDate="P1D">
      <bpmn:extensionElements>
        <flowable:formProperty id="amount" name="金额" type="string" required="true" />
        <flowable:ccConfig ccType="USER" ccValue="LISI" />
        <flowable:taskListener event="create" class="com.test.L">
          <flowable:field name="f1" stringValue="v1" />
        </flowable:taskListener>
      </bpmn:extensionElements>
    </bpmn:userTask>
    <bpmn:exclusiveGateway id="Gw" name="金额判断" />
    <bpmn:sequenceFlow id="F1" sourceRef="Start" targetRef="Approve" />
    <bpmn:sequenceFlow id="F2" name="同意" sourceRef="Approve" targetRef="Gw">
      <bpmn:conditionExpression xsi:type="bpmn:tFormalExpression">\${approved == true}</bpmn:conditionExpression>
    </bpmn:sequenceFlow>
  </bpmn:process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_1">
    <bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="leave">
      <bpmndi:BPMNShape id="Start_di" bpmnElement="Start"><omgdc:Bounds x="100" y="100" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge id="F1_di" bpmnElement="F1"><omgdi:waypoint x="136" y="118" /><omgdi:waypoint x="220" y="118" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</bpmn:definitions>`

/** 新版设计器风格 XML（默认命名空间、DI 坐标不同、扩展元素顺序交换、xsi:type 省略） */
const newXml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
  xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI"
  xmlns:dc="http://www.omg.org/spec/DD/20100524/DC"
  xmlns:di="http://www.omg.org/spec/DD/20100524/DI"
  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="http://www.activiti.org/processdef">
  <process id="leave" name="请假流程" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Approve" name="经理审批" flowable:assignee="ADMIN" flowable:formKey="Role:Leader" flowable:dueDate="P1D">
      <extensionElements>
        <flowable:taskListener class="com.test.L" event="create">
          <flowable:field name="f1" stringValue="v1" />
        </flowable:taskListener>
        <flowable:ccConfig ccType="USER" ccValue="LISI" />
        <flowable:formProperty id="amount" name="金额" type="string" required="true" />
      </extensionElements>
    </userTask>
    <exclusiveGateway id="Gw" name="金额判断" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Approve" />
    <sequenceFlow id="F2" name="同意" sourceRef="Approve" targetRef="Gw">
      <conditionExpression>\${approved == true}</conditionExpression>
    </sequenceFlow>
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_leave">
    <bpmndi:BPMNPlane id="BPMNPlane_leave" bpmnElement="leave">
      <bpmndi:BPMNShape id="Shape_Start" bpmnElement="Start"><dc:Bounds x="400" y="260" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge id="Edge_F1" bpmnElement="F1"><di:waypoint x="436" y="278" /><di:waypoint x="520" y="278" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`

describe('BPMN XML 对照规范化（D-23）', () => {
  it('忽略 DI 坐标、命名空间前缀、属性/子元素顺序与 xsi:type 后结构等价', () => {
    const result = compareBpmnCanonical(oldXml, newXml)
    expect(result.equal).toBe(true)
    expect(result.canonicalOld).toBe(result.canonicalNew)
    expect(result.canonicalOld).not.toContain('BPMNDiagram')
    expect(result.canonicalOld).not.toContain('bpmndi:')
  })

  it('实质差异（如办理人/知会对象不同）可被检出并给出差异片段', () => {
    const changed = newXml.replace('flowable:assignee="ADMIN"', 'flowable:assignee="LISI"')
    const diffAssignee = compareBpmnCanonical(oldXml, changed)
    expect(diffAssignee.equal).toBe(false)
    expect(diffAssignee.diffSnippet).toContain('差异位置')

    const changedCc = newXml.replace('ccValue="LISI"', 'ccValue="WANGWU"')
    expect(compareBpmnCanonical(oldXml, changedCc).equal).toBe(false)
  })

  it('文本内容（条件表达式/名称）参与比较，空白缩进被忽略', () => {
    expect(canonicalizeBpmn(newXml)).toContain('>${approved == true}</conditionExpression>')
    const changed = newXml.replace('${approved == true}', '${approved == false}')
    expect(compareBpmnCanonical(oldXml, changed).equal).toBe(false)
  })

  it('非法 XML 抛出中文错误', () => {
    expect(() => canonicalizeBpmn('<definitions><process></definitions>')).toThrow('BPMN XML 解析失败')
  })
})