import { ENGINE } from './engine'

/** moddle 属性描述（最小需要字段） */
export interface ModdlePropertyDescriptor {
  name: string
  type: string
  isAttr?: boolean
  isMany?: boolean
  /** 自定义 XML 元素名（如 Field 的 expression 子元素） */
  xml?: { name?: string }
}

/** moddle 类型描述 */
export interface ModdleTypeDescriptor {
  name: string
  superClass: string[]
  properties: ModdlePropertyDescriptor[]
}

/** moddle 扩展包描述 */
export interface ModdleExtensionDescriptor {
  name: string
  uri: string
  prefix: string
  xml: { tagAlias: 'lowerCase' | 'upperCase' }
  types: ModdleTypeDescriptor[]
}

const STRING = 'String'

/**
 * Flowable 扩展元素 moddle 描述。
 *
 * <p>bpmn-moddle 对未声明的扩展子元素（如 `flowable:formProperty`、
 * `flowable:taskListener`）只发出 `unparsable content` 警告并在导出时**丢弃**，
 * 因此这里必须一次性声明旧设计器/引擎会用到的全部扩展元素，保证导入导出往返不丢。
 * 未声明命名空间的普通扩展属性（assignee/formKey/dueDate 等）由 bpmn-moddle
 * 自动收进 `$attrs` 并原样导出，无需在此声明。</p>
 */
export const engineModdleDescriptor: ModdleExtensionDescriptor = {
  name: 'Flowable',
  uri: ENGINE.uri,
  prefix: ENGINE.ns,
  xml: { tagAlias: 'lowerCase' },
  types: [
    {
      name: 'CcConfig',
      superClass: ['Element'],
      properties: [
        { name: 'ccType', isAttr: true, type: STRING },
        { name: 'ccValue', isAttr: true, type: STRING }
      ]
    },
    {
      name: 'FormProperty',
      superClass: ['Element'],
      properties: [
        { name: 'id', isAttr: true, type: STRING },
        { name: 'name', isAttr: true, type: STRING },
        { name: 'type', isAttr: true, type: STRING },
        { name: 'expression', isAttr: true, type: STRING },
        { name: 'variable', isAttr: true, type: STRING },
        { name: 'readable', isAttr: true, type: STRING },
        { name: 'writable', isAttr: true, type: STRING },
        { name: 'required', isAttr: true, type: STRING },
        { name: 'default', isAttr: true, type: STRING },
        { name: 'datePattern', isAttr: true, type: STRING },
        { name: 'values', type: 'Value', isMany: true }
      ]
    },
    {
      // 说明：类型名 Value 经 lowerCase tagAlias 后对应 XML 标签 <flowable:value>
      name: 'Value',
      superClass: ['Element'],
      properties: [
        { name: 'id', isAttr: true, type: STRING },
        { name: 'name', isAttr: true, type: STRING }
      ]
    },
    {
      name: 'ExecutionListener',
      superClass: ['Element'],
      properties: [
        { name: 'event', isAttr: true, type: STRING },
        { name: 'class', isAttr: true, type: STRING },
        { name: 'expression', isAttr: true, type: STRING },
        { name: 'delegateExpression', isAttr: true, type: STRING },
        { name: 'fields', type: 'Field', isMany: true }
      ]
    },
    {
      name: 'TaskListener',
      superClass: ['Element'],
      properties: [
        { name: 'event', isAttr: true, type: STRING },
        { name: 'class', isAttr: true, type: STRING },
        { name: 'expression', isAttr: true, type: STRING },
        { name: 'delegateExpression', isAttr: true, type: STRING },
        { name: 'fields', type: 'Field', isMany: true }
      ]
    },
    {
      name: 'EventListener',
      superClass: ['Element'],
      properties: [
        { name: 'events', isAttr: true, type: STRING },
        { name: 'entityType', isAttr: true, type: STRING },
        { name: 'class', isAttr: true, type: STRING },
        { name: 'expression', isAttr: true, type: STRING },
        { name: 'delegateExpression', isAttr: true, type: STRING },
        { name: 'throwEvent', isAttr: true, type: STRING },
        { name: 'signalName', isAttr: true, type: STRING },
        { name: 'messageName', isAttr: true, type: STRING },
        { name: 'errorCode', isAttr: true, type: STRING }
      ]
    },
    {
      name: 'Field',
      superClass: ['Element'],
      properties: [
        { name: 'name', isAttr: true, type: STRING },
        { name: 'stringValue', isAttr: true, type: STRING },
        { name: 'expression', isAttr: true, type: STRING },
        { name: 'string', type: STRING },
        { name: 'expr', type: STRING, xml: { name: 'expression' } }
      ]
    },
    {
      name: 'In',
      superClass: ['Element'],
      properties: [
        { name: 'source', isAttr: true, type: STRING },
        { name: 'sourceExpression', isAttr: true, type: STRING },
        { name: 'target', isAttr: true, type: STRING }
      ]
    },
    {
      name: 'Out',
      superClass: ['Element'],
      properties: [
        { name: 'source', isAttr: true, type: STRING },
        { name: 'sourceExpression', isAttr: true, type: STRING },
        { name: 'target', isAttr: true, type: STRING }
      ]
    }
  ]
}

/** 传给 bpmn-js 的 moddleExtensions 配置 */
export const moddleExtensions = {
  [ENGINE.moduleKey]: engineModdleDescriptor
}