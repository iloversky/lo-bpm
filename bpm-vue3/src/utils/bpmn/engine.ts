/**
 * 引擎适配层（三期 §4.4 BpmnNsAdapter，四期 Q-17 切换 Flowable 7.2）。
 *
 * <p>所有 Flowable 命名空间前缀、扩展属性名集中在本模块；
 * 属性面板、XML 工具与校验一律通过本模块取前缀，禁止在业务组件里硬编码 `flowable:`。
 * 引擎切换时只需调整这里。</p>
 */

/** 当前引擎命名空间配置（Flowable 7.2） */
export const ENGINE = {
  /** XML 命名空间前缀（moddle 描述 prefix 同源） */
  ns: 'flowable',
  /** 引擎扩展命名空间 URI */
  uri: 'http://flowable.org/bpmn',
  /** moddleExtensions 注入键名 */
  moduleKey: 'flowable'
} as const

/** 生成带引擎前缀的属性名，如 `flowable:assignee` */
export function engineAttrName(name: string): string {
  return `${ENGINE.ns}:${name}`
}

/** 生成带引擎前缀的 moddle 类型名，如 `flowable:CcConfig` */
export function engineTypeName(localName: string): string {
  return `${ENGINE.ns}:${localName}`
}

/** BPMN 标准类型名（不随引擎变化） */
export const BPMN_TYPE = {
  PROCESS: 'bpmn:Process',
  START_EVENT: 'bpmn:StartEvent',
  END_EVENT: 'bpmn:EndEvent',
  USER_TASK: 'bpmn:UserTask',
  SERVICE_TASK: 'bpmn:ServiceTask',
  SEQUENCE_FLOW: 'bpmn:SequenceFlow',
  EXTENSION_ELEMENTS: 'bpmn:ExtensionElements'
} as const