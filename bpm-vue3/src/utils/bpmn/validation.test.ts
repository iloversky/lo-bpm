import { describe, expect, it } from 'vitest'
import { validateDueDate } from './validation'

describe('validateDueDate 到期日期校验', () => {
  it('允许空值、ISO 时长、表达式与日期字面量', () => {
    expect(validateDueDate('')).toBeNull()
    expect(validateDueDate('P1D')).toBeNull()
    expect(validateDueDate('PT2H30M')).toBeNull()
    expect(validateDueDate('${dueDate}')).toBeNull()
    expect(validateDueDate('2026-12-31')).toBeNull()
    expect(validateDueDate('2026-12-31 18:00:00')).toBeNull()
  })

  it('拒绝非法格式与超长内容', () => {
    expect(validateDueDate('明天')).toContain('格式不支持')
    expect(validateDueDate('P')).toContain('格式不支持')
    expect(validateDueDate('x'.repeat(256))).toContain('255')
  })
})