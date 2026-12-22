import { describe, expect, it, vi } from 'vitest'
import { ERROR_MESSAGE_DURATION, ERROR_MESSAGE_OPTIONS, showError } from './feedback'

describe('feedback 统一错误提示', () => {
  it('showError 使用延长时长与悬停保持选项', () => {
    const error = vi.fn()
    showError({ error }, '提交失败')

    expect(error).toHaveBeenCalledWith('提交失败', ERROR_MESSAGE_OPTIONS)
    expect(ERROR_MESSAGE_OPTIONS.keepAliveOnHover).toBe(true)
    expect(ERROR_MESSAGE_OPTIONS.duration).toBe(ERROR_MESSAGE_DURATION)
    expect(ERROR_MESSAGE_DURATION).toBeGreaterThan(3000)
  })
})
