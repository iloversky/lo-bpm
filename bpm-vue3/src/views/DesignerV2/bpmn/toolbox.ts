/**
 * 新版设计器组件工具箱配置（分组折叠，避免一次展示过多图元）。
 *
 * <p>P1 先提供常用流程设计图元；P2 D-10 在此基础上补全全部常用图元与属性联动。
 * 默认展开「事件 / 任务 / 网关」三组，「子流程与泳道」「数据与批注」默认折叠。</p>
 */

/** 工具箱条目动作类型 */
export type ToolboxAction = 'shape' | 'subprocess' | 'eventSubprocess' | 'participant'

/** 单个可拖放图元 */
export interface ToolboxItem {
  id: string
  /** 中文展示名 */
  label: string
  /** bpmn-font 图标类名 */
  className: string
  action: ToolboxAction
  /** action=shape 时的 BPMN 元素类型 */
  bpmnType?: string
  /** 带事件定义的事件图元（如 bpmn:CompensateEventDefinition / bpmn:MessageEventDefinition） */
  eventDefinitionType?: string
}

/** 工具箱分组 */
export interface ToolboxGroup {
  id: string
  label: string
  /** 默认是否展开 */
  defaultOpen: boolean
  items: ToolboxItem[]
}

/** 工具箱分组配置 */
export const TOOLBOX_GROUPS: readonly ToolboxGroup[] = [
  {
    id: 'event',
    label: '事件',
    defaultOpen: true,
    items: [
      {
        id: 'start-event',
        label: '开始事件',
        className: 'bpmn-icon-start-event-none',
        action: 'shape',
        bpmnType: 'bpmn:StartEvent'
      },
      {
        id: 'intermediate-event',
        label: '中间/边界事件',
        className: 'bpmn-icon-intermediate-event-none',
        action: 'shape',
        bpmnType: 'bpmn:IntermediateThrowEvent'
      },
      {
        id: 'end-event',
        label: '结束事件',
        className: 'bpmn-icon-end-event-none',
        action: 'shape',
        bpmnType: 'bpmn:EndEvent'
      }
    ]
  },
  {
    id: 'extended-event',
    label: '扩展事件（冷门）',
    defaultOpen: false,
    items: [
      {
        id: 'message-start-event',
        label: '消息开始事件',
        className: 'bpmn-icon-start-event-message',
        action: 'shape',
        bpmnType: 'bpmn:StartEvent',
        eventDefinitionType: 'bpmn:MessageEventDefinition'
      },
      {
        id: 'signal-start-event',
        label: '信号开始事件',
        className: 'bpmn-icon-start-event-signal',
        action: 'shape',
        bpmnType: 'bpmn:StartEvent',
        eventDefinitionType: 'bpmn:SignalEventDefinition'
      },
      {
        id: 'compensation-intermediate-event',
        label: '补偿中间抛出事件',
        className: 'bpmn-icon-intermediate-event-throw-compensation',
        action: 'shape',
        bpmnType: 'bpmn:IntermediateThrowEvent',
        eventDefinitionType: 'bpmn:CompensateEventDefinition'
      }
    ]
  },
  {
    id: 'task',
    label: '任务',
    defaultOpen: true,
    items: [
      {
        id: 'user-task',
        label: '用户任务',
        className: 'bpmn-icon-user-task',
        action: 'shape',
        bpmnType: 'bpmn:UserTask'
      },
      {
        id: 'service-task',
        label: '服务任务',
        className: 'bpmn-icon-service-task',
        action: 'shape',
        bpmnType: 'bpmn:ServiceTask'
      },
      {
        id: 'task',
        label: '通用任务',
        className: 'bpmn-icon-task',
        action: 'shape',
        bpmnType: 'bpmn:Task'
      },
      {
        id: 'script-task',
        label: '脚本任务',
        className: 'bpmn-icon-script-task',
        action: 'shape',
        bpmnType: 'bpmn:ScriptTask'
      },
      {
        id: 'business-rule-task',
        label: '业务规则任务',
        className: 'bpmn-icon-business-rule-task',
        action: 'shape',
        bpmnType: 'bpmn:BusinessRuleTask'
      },
      {
        id: 'manual-task',
        label: '手工任务',
        className: 'bpmn-icon-manual-task',
        action: 'shape',
        bpmnType: 'bpmn:ManualTask'
      },
      {
        id: 'receive-task',
        label: '接收任务',
        className: 'bpmn-icon-receive-task',
        action: 'shape',
        bpmnType: 'bpmn:ReceiveTask'
      },
      {
        id: 'send-task',
        label: '发送任务',
        className: 'bpmn-icon-send-task',
        action: 'shape',
        bpmnType: 'bpmn:SendTask'
      },
      {
        id: 'call-activity',
        label: '调用活动',
        className: 'bpmn-icon-call-activity',
        action: 'shape',
        bpmnType: 'bpmn:CallActivity'
      }
    ]
  },
  {
    id: 'gateway',
    label: '网关',
    defaultOpen: false,
    items: [
      {
        id: 'exclusive-gateway',
        label: '排他网关',
        className: 'bpmn-icon-gateway-xor',
        action: 'shape',
        bpmnType: 'bpmn:ExclusiveGateway'
      },
      {
        id: 'parallel-gateway',
        label: '并行网关',
        className: 'bpmn-icon-gateway-parallel',
        action: 'shape',
        bpmnType: 'bpmn:ParallelGateway'
      },
      {
        id: 'inclusive-gateway',
        label: '包容网关',
        className: 'bpmn-icon-gateway-or',
        action: 'shape',
        bpmnType: 'bpmn:InclusiveGateway'
      },
      {
        id: 'event-gateway',
        label: '事件网关',
        className: 'bpmn-icon-gateway-eventbased',
        action: 'shape',
        bpmnType: 'bpmn:EventBasedGateway'
      },
      {
        id: 'complex-gateway',
        label: '复杂网关',
        className: 'bpmn-icon-gateway-complex',
        action: 'shape',
        bpmnType: 'bpmn:ComplexGateway'
      }
    ]
  },
  {
    id: 'collaboration',
    label: '子流程与泳道',
    defaultOpen: false,
    items: [
      {
        id: 'subprocess',
        label: '子流程（展开）',
        className: 'bpmn-icon-subprocess-expanded',
        action: 'subprocess'
      },
      {
        id: 'event-subprocess',
        label: '事件子流程',
        className: 'bpmn-icon-event-subprocess-expanded',
        action: 'eventSubprocess'
      },
      {
        id: 'participant',
        label: '泳道/参与者',
        className: 'bpmn-icon-participant',
        action: 'participant'
      }
    ]
  },
  {
    id: 'data',
    label: '数据与批注',
    defaultOpen: false,
    items: [
      {
        id: 'data-object',
        label: '数据对象',
        className: 'bpmn-icon-data-object',
        action: 'shape',
        bpmnType: 'bpmn:DataObjectReference'
      },
      {
        id: 'data-store',
        label: '数据存储',
        className: 'bpmn-icon-data-store',
        action: 'shape',
        bpmnType: 'bpmn:DataStoreReference'
      },
      {
        id: 'group',
        label: '分组',
        className: 'bpmn-icon-group',
        action: 'shape',
        bpmnType: 'bpmn:Group'
      },
      {
        id: 'text-annotation',
        label: '文本注释',
        className: 'bpmn-icon-text-annotation',
        action: 'shape',
        bpmnType: 'bpmn:TextAnnotation'
      }
    ]
  }
]