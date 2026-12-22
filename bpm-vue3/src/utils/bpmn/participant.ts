/**
 * 任务参与者 formKey 结构化编解码（D-12，兼容存量 ParticipantResolver DSL）。
 *
 * 支持格式（大小写不敏感解析，编码保持旧设计器常见写法）：
 * - `BPM:参数名`
 * - `Dept:Start|Submit:层级`、`Dept:Start|Submit:Casecade:层级`、`Dept:Bpm:参数名[:Casecade]:层级`
 * - `Role[:Start|Submit]:角色编码`
 * - `Node:节点ID`
 * - `RoleGrp:角色组编码`
 * - `CLAZZ:...`（原样透传的扩展点）
 */

export type ParticipantRuleType = '' | 'BPM' | 'DEPT' | 'ROLE' | 'NODE' | 'ROLEGRP' | 'CLAZZ'

export type DeptSource = 'Start' | 'Submit' | 'Bpm'

export type RoleScope = '' | 'Start' | 'Submit'

export interface ParticipantRuleConfig {
  type: ParticipantRuleType
  /** BPM：参数名 */
  bpmParam: string
  /** DEPT：取人来源 */
  deptSource: DeptSource
  /** DEPT：来源为 Bpm 时的参数名 */
  deptParam: string
  /** DEPT：是否级联 */
  cascade: boolean
  /** DEPT：层级（旧数据为数字权重，如 30） */
  level: string
  /** ROLE：可选作用域 Start/Submit */
  roleScope: RoleScope
  /** ROLE：角色编码 */
  roleCode: string
  /** NODE：节点 id */
  nodeId: string
  /** ROLEGRP：角色组编码 */
  roleGroup: string
  /** CLAZZ：原样透传内容 */
  clazz: string
}

export const PARTICIPANT_TYPE_OPTIONS: ReadonlyArray<{ value: ParticipantRuleType; label: string }> = [
  { value: '', label: '未配置（不限制参与者规则）' },
  { value: 'BPM', label: '流程变量（BPM）' },
  { value: 'DEPT', label: '部门/组织领导（Dept）' },
  { value: 'ROLE', label: '角色（Role）' },
  { value: 'NODE', label: '指定节点审批人（Node）' },
  { value: 'ROLEGRP', label: '角色组（RoleGrp）' },
  { value: 'CLAZZ', label: '自定义类扩展点（CLAZZ）' }
]

export const DEPT_SOURCE_OPTIONS: ReadonlyArray<{ value: DeptSource; label: string }> = [
  { value: 'Start', label: '流程发起人' },
  { value: 'Submit', label: '提交人' },
  { value: 'Bpm', label: '流程变量指定人' }
]

export const ROLE_SCOPE_OPTIONS: ReadonlyArray<{ value: RoleScope; label: string }> = [
  { value: '', label: '不限定' },
  { value: 'Start', label: '发起人组织角色' },
  { value: 'Submit', label: '提交人组织角色' }
]

export function emptyParticipantRule(): ParticipantRuleConfig {
  return {
    type: '',
    bpmParam: '',
    deptSource: 'Start',
    deptParam: '',
    cascade: false,
    level: '30',
    roleScope: '',
    roleCode: '',
    nodeId: '',
    roleGroup: '',
    clazz: ''
  }
}

function matchDeptSource(raw: string | undefined): DeptSource {
  if (raw && raw.toLowerCase() === 'submit') return 'Submit'
  if (raw && raw.toLowerCase() === 'bpm') return 'Bpm'
  return 'Start'
}

function matchRoleScope(raw: string | undefined): RoleScope {
  if (raw && raw.toLowerCase() === 'start') return 'Start'
  if (raw && raw.toLowerCase() === 'submit') return 'Submit'
  return ''
}

/** 解析 flowable:formKey 为结构化配置；空值返回未配置 */
export function parseParticipantRule(raw: string | null | undefined): ParticipantRuleConfig {
  const cfg = emptyParticipantRule()
  const text = (raw ?? '').trim()
  if (!text) return cfg
  const parts = text.split(':')
  const head = (parts[0] || '').toUpperCase()
  if (head === 'BPM') {
    cfg.type = 'BPM'
    cfg.bpmParam = parts.slice(1).join(':') || ''
    return cfg
  }
  if (head === 'DEPT') {
    cfg.type = 'DEPT'
    cfg.deptSource = matchDeptSource(parts[1])
    let cursor = 2
    if (cfg.deptSource === 'Bpm') {
      cfg.deptParam = parts[2] || ''
      cursor = 3
    }
    const tail = parts.slice(cursor).filter((p) => p !== '')
    if (tail.length > 0 && tail[tail.length - 1].toLowerCase() !== 'casecade') {
      cfg.level = tail[tail.length - 1]
    }
    if (tail.length > 0 && tail.some((p) => p.toLowerCase() === 'casecade')) {
      cfg.cascade = true
    }
    if (tail.length >= 2 && tail[tail.length - 2].toLowerCase() === 'casecade') {
      cfg.cascade = true
    }
    return cfg
  }
  if (head === 'ROLE') {
    cfg.type = 'ROLE'
    if (parts.length >= 3) {
      cfg.roleScope = matchRoleScope(parts[1])
      cfg.roleCode = parts[parts.length - 1] || ''
    } else {
      cfg.roleScope = ''
      cfg.roleCode = parts[1] || ''
    }
    return cfg
  }
  if (head === 'NODE') {
    cfg.type = 'NODE'
    cfg.nodeId = parts[parts.length - 1] || ''
    return cfg
  }
  if (head === 'ROLEGRP') {
    cfg.type = 'ROLEGRP'
    cfg.roleGroup = parts[parts.length - 1] || ''
    return cfg
  }
  if (head === 'CLAZZ') {
    cfg.type = 'CLAZZ'
    cfg.clazz = text
    return cfg
  }
  // 未知格式：保留在 CLAZZ 原样透传，避免打开即丢
  cfg.type = 'CLAZZ'
  cfg.clazz = text
  return cfg
}

/** 将结构化配置编码为 flowable:formKey（type 为空返回空串） */
export function encodeParticipantRule(cfg: ParticipantRuleConfig): string {
  switch (cfg.type) {
    case 'BPM':
      return `BPM:${cfg.bpmParam.trim()}`
    case 'DEPT': {
      const source = cfg.deptSource
      const parts = ['Dept', source]
      if (source === 'Bpm') {
        parts.push(cfg.deptParam.trim())
      }
      if (cfg.cascade) {
        parts.push('Casecade')
      }
      parts.push(cfg.level.trim())
      return parts.join(':')
    }
    case 'ROLE': {
      const parts = ['Role']
      if (cfg.roleScope) {
        parts.push(cfg.roleScope)
      }
      parts.push(cfg.roleCode.trim())
      return parts.join(':')
    }
    case 'NODE':
      return `Node:${cfg.nodeId.trim()}`
    case 'ROLEGRP':
      return `RoleGrp:${cfg.roleGroup.trim()}`
    case 'CLAZZ':
      return cfg.clazz.trim()
    default:
      return ''
  }
}

const SAFE_CODE = /^[A-Za-z0-9_.-]+$/

/** 校验结构化参与者规则，返回错误文案；合法返回 null */
export function validateParticipantRule(cfg: ParticipantRuleConfig): string | null {
  switch (cfg.type) {
    case '':
      return null
    case 'BPM': {
      const value = cfg.bpmParam.trim()
      if (!value) return '流程变量名不能为空'
      if (!SAFE_CODE.test(value)) return '流程变量名只能包含字母、数字、下划线、点和短横线'
      return null
    }
    case 'DEPT': {
      if (cfg.deptSource === 'Bpm') {
        const param = cfg.deptParam.trim()
        if (!param) return '流程变量指定人来源需要填写变量名'
        if (!SAFE_CODE.test(param)) return '变量名只能包含字母、数字、下划线、点和短横线'
      }
      const level = cfg.level.trim()
      if (!level) return '组织层级不能为空'
      if (!/^[1-9]\d*$/.test(level)) return '组织层级必须为正整数（如 30）'
      return null
    }
    case 'ROLE': {
      const code = cfg.roleCode.trim()
      if (!code) return '角色编码不能为空'
      if (!SAFE_CODE.test(code)) return '角色编码只能包含字母、数字、下划线、点和短横线'
      return null
    }
    case 'NODE': {
      const nodeId = cfg.nodeId.trim()
      if (!nodeId) return '节点 ID 不能为空'
      if (!SAFE_CODE.test(nodeId)) return '节点 ID 只能包含字母、数字、下划线、点和短横线'
      return null
    }
    case 'ROLEGRP': {
      const group = cfg.roleGroup.trim()
      if (!group) return '角色组编码不能为空'
      if (!SAFE_CODE.test(group)) return '角色组编码只能包含字母、数字、下划线、点和短横线'
      return null
    }
    case 'CLAZZ': {
      if (!cfg.clazz.trim()) return '自定义类扩展内容不能为空'
      return null
    }
    default:
      return '不支持的参与者类型'
  }
}