import { describe, expect, it } from 'vitest'
import {
  emptyParticipantRule,
  encodeParticipantRule,
  parseParticipantRule,
  validateParticipantRule
} from './participant'

describe('formKey 参与者规则编解码', () => {
  it('解析旧设计器常见格式并往返编码', () => {
    const role = parseParticipantRule('Role:Leader')
    expect(role.type).toBe('ROLE')
    expect(role.roleCode).toBe('Leader')
    expect(encodeParticipantRule(role)).toBe('Role:Leader')

    const roleScoped = parseParticipantRule('Role:Start:R001')
    expect(roleScoped.roleScope).toBe('Start')
    expect(roleScoped.roleCode).toBe('R001')
    expect(encodeParticipantRule(roleScoped)).toBe('Role:Start:R001')

    const dept = parseParticipantRule('Dept:Start:Casecade:30')
    expect(dept).toMatchObject({ type: 'DEPT', deptSource: 'Start', cascade: true, level: '30' })
    expect(encodeParticipantRule(dept)).toBe('Dept:Start:Casecade:30')

    const deptBpm = parseParticipantRule('Dept:Bpm:applyUser:30')
    expect(deptBpm).toMatchObject({ type: 'DEPT', deptSource: 'Bpm', deptParam: 'applyUser', level: '30' })
    expect(encodeParticipantRule(deptBpm)).toBe('Dept:Bpm:applyUser:30')

    const bpm = parseParticipantRule('BPM:nextUser')
    expect(bpm).toMatchObject({ type: 'BPM', bpmParam: 'nextUser' })
    expect(encodeParticipantRule(bpm)).toBe('BPM:nextUser')
  })

  it('解析 Node / RoleGrp / CLAZZ 与未知格式', () => {
    expect(parseParticipantRule('Node:Approve_1')).toMatchObject({ type: 'NODE', nodeId: 'Approve_1' })
    expect(parseParticipantRule('RoleGrp:GRP_01')).toMatchObject({ type: 'ROLEGRP', roleGroup: 'GRP_01' })
    expect(parseParticipantRule('CLAZZ:com.x.Y')).toMatchObject({ type: 'CLAZZ', clazz: 'CLAZZ:com.x.Y' })
    expect(parseParticipantRule('Unknown:xx')).toMatchObject({ type: 'CLAZZ', clazz: 'Unknown:xx' })
    expect(parseParticipantRule('').type).toBe('')
  })

  it('校验非法输入并拦截', () => {
    expect(validateParticipantRule(emptyParticipantRule())).toBeNull()
    const role = { ...emptyParticipantRule(), type: 'ROLE' as const, roleCode: '' }
    expect(validateParticipantRule(role)).toContain('角色编码不能为空')
    const badRole = { ...role, roleCode: 'Role 有空格' }
    expect(validateParticipantRule(badRole)).toContain('只能包含')
    const badDept = { ...emptyParticipantRule(), type: 'DEPT' as const, deptSource: 'Start' as const, level: 'abc' }
    expect(validateParticipantRule(badDept)).toContain('正整数')
    const bpm = { ...emptyParticipantRule(), type: 'BPM' as const, bpmParam: 'nextUser' }
    expect(validateParticipantRule(bpm)).toBeNull()
  })
})