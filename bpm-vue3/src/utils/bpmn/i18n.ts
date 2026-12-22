/**
 * bpmn-js / diagram-js 内置界面文案中文化（P1）。
 *
 * <p>通过 additionalModules 覆盖 diagram-js 的 translate 服务：
 * `{ translate: ['value', bpmnTranslate] }`；所有 bpmn-js 内置的
 * 上下文菜单、替换菜单、提示文案都会经过这里翻译，未命中词条时回落原文。</p>
 */

const ZH: Record<string, string> = {
  // 工具
  'Activate hand tool': '抓手工具（拖动画布）',
  'Activate lasso tool': '套索选择',
  'Activate create/remove space tool': '调整画布空间',
  'Activate global connect tool': '全局连线工具',
  // 调色板（默认调色板已隐藏，保留词条以防内置模块调用）
  'Create start event': '开始事件',
  'Create intermediate/boundary event': '中间/边界事件',
  'Create end event': '结束事件',
  'Create gateway': '网关',
  'Create task': '任务',
  'Create data object reference': '数据对象',
  'Create data store reference': '数据存储',
  'Create expanded sub-process': '展开子流程',
  'Create pool/participant': '泳道/参与者',
  'Create group': '分组',
  'Create user task': '用户任务',
  // 上下文菜单
  Delete: '删除',
  'Add lane above': '在上方添加泳道',
  'Add lane below': '在下方添加泳道',
  'Divide into two lanes': '拆分为两条泳道',
  'Divide into three lanes': '拆分为三条泳道',
  'Add text annotation': '添加文本注释',
  'Change element': '更改元素',
  'Connect to other element': '连接到其他元素',
  'Connect using association': '使用关联连接',
  'Connect using data input association': '使用数据输入关联连接',
  'Append {type}': '追加{type}',
  'Append end event': '追加结束事件',
  'Append gateway': '追加网关',
  'Append task': '追加任务',
  'Append intermediate/boundary event': '追加中间/边界事件',
  'Append receive task': '追加接收任务',
  'Append message intermediate catch event': '追加消息中间捕获事件',
  'Append timer intermediate catch event': '追加定时器中间捕获事件',
  'Append conditional intermediate catch event': '追加条件中间捕获事件',
  'Append signal intermediate catch event': '追加信号中间捕获事件',
  'Append compensation activity': '追加补偿活动',
  'Open {element}': '打开{element}',
  // 对齐/分布/多实例等
  'Align elements': '对齐元素',
  'Distribute elements horizontally': '水平分布',
  'Distribute elements vertically': '垂直分布',
  'Sequential multi-instance': '顺序多实例',
  'Parallel multi-instance': '并行多实例',
  'Toggle non-interrupting': '切换非中断',
  'Participant multiplicity': '参与者数量',
  // 替换菜单（元素类型）
  'Sequence flow': '顺序流',
  'Default flow': '默认流',
  'Conditional flow': '条件流',
  'Sub-process': '子流程',
  'Sub-process (collapsed)': '子流程（折叠）',
  'Sub-process (expanded)': '子流程（展开）',
  'Ad-hoc sub-process': '临时子流程',
  'Event sub-process': '事件子流程',
  'Start event': '开始事件',
  'End event': '结束事件',
  'Intermediate event': '中间事件',
  'Boundary event': '边界事件',
  'Message start event': '消息开始事件',
  'Timer start event': '定时开始事件',
  'Conditional start event': '条件开始事件',
  'Signal start event': '信号开始事件',
  'Message end event': '消息结束事件',
  'Timer end event': '定时结束事件',
  'Error end event': '错误结束事件',
  'Terminate end event': '终止结束事件',
  'Cancel end event': '取消结束事件',
  'Compensation end event': '补偿结束事件',
  'Signal end event': '信号结束事件',
  'Escalation end event': '升级结束事件',
  'Message boundary event': '消息边界事件',
  'Timer boundary event': '定时边界事件',
  'Conditional boundary event': '条件边界事件',
  'Signal boundary event': '信号边界事件',
  'Error boundary event': '错误边界事件',
  'Cancel boundary event': '取消边界事件',
  'Compensation boundary event': '补偿边界事件',
  'Escalation boundary event': '升级边界事件',
  'Message intermediate catch event': '消息中间捕获事件',
  'Timer intermediate catch event': '定时中间捕获事件',
  'Conditional intermediate catch event': '条件中间捕获事件',
  'Signal intermediate catch event': '信号中间捕获事件',
  'Link intermediate catch event': '链接中间捕获事件',
  'Message intermediate throw event': '消息中间抛出事件',
  'Signal intermediate throw event': '信号中间抛出事件',
  'Escalation intermediate throw event': '升级中间抛出事件',
  'Link intermediate throw event': '链接中间抛出事件',
  'Compensation intermediate throw event': '补偿中间抛出事件',
  Task: '通用任务',
  'User task': '用户任务',
  'Service task': '服务任务',
  'Send task': '发送任务',
  'Receive task': '接收任务',
  'Manual task': '手动任务',
  'Business rule task': '业务规则任务',
  'Script task': '脚本任务',
  'Call activity': '调用活动',
  'Exclusive gateway': '排他网关',
  'Parallel gateway': '并行网关',
  'Inclusive gateway': '包容网关',
  'Event-based gateway': '事件网关',
  'Complex gateway': '复杂网关',
  'Data object': '数据对象',
  'Data store': '数据存储',
  'Text annotation': '文本注释',
  Group: '分组',
  Participant: '参与者',
  Lane: '泳道',
  // 直接编辑/其他
  'Edit {element}': '编辑{element}',
  'Remove': '删除'
}

/** 类型名小写映射（用于 `Append {type}` / `Open {element}` 中的占位符翻译） */
const TYPE_ZH_LOWER: Record<string, string> = {
  'start event': '开始事件',
  'end event': '结束事件',
  'intermediate event': '中间事件',
  'boundary event': '边界事件',
  task: '通用任务',
  'user task': '用户任务',
  'service task': '服务任务',
  'send task': '发送任务',
  'receive task': '接收任务',
  'manual task': '手动任务',
  'business rule task': '业务规则任务',
  'script task': '脚本任务',
  'call activity': '调用活动',
  'sub-process': '子流程',
  'exclusive gateway': '排他网关',
  'parallel gateway': '并行网关',
  'inclusive gateway': '包容网关',
  'event-based gateway': '事件网关',
  'complex gateway': '复杂网关',
  'data object': '数据对象',
  'data store': '数据存储',
  'text annotation': '文本注释',
  group: '分组',
  participant: '参与者',
  lane: '泳道',
  'process': '流程'
}

/** 翻译占位符值（如 Append User Task 中的 User Task） */
function translateReplacement(value: string): string {
  const lower = value.trim().toLowerCase()
  return TYPE_ZH_LOWER[lower] ?? value
}

/**
 * 中文翻译函数，签名与 diagram-js translate 服务一致。
 *
 * @param template     待翻译模板（含 `{key}` 占位符）
 * @param replacements 占位符替换值（其值也会尝试翻译为中文类型名）
 */
export function bpmnTranslate(template: string, replacements?: Record<string, string>): string {
  const translated = ZH[template] ?? template
  return translated.replace(/{([^}]+)}/g, (match, key: string) => {
    const value = replacements ? replacements[key] : undefined
    if (value === undefined || value === null) {
      return match
    }
    return translateReplacement(String(value))
  })
}

/** 注入 bpmn-js 的翻译模块（覆盖 diagram-js 默认 translate 服务） */
export const bpmnTranslateModule = {
  translate: ['value', bpmnTranslate]
}