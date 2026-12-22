import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  SESSION_TIMEOUT_ERROR_CODE,
  clearErrorNotifier,
  notifyError,
  setErrorNotifier
} from './errorNotifier'

describe('errorNotifier 错误提示分发', () => {
  afterEach(() => {
    clearErrorNotifier()
  })

  it('注入提示函数后，业务错误被透传（code + message）', () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)

    notifyError({ code: 7, message: '名称重复' })

    expect(notifier).toHaveBeenCalledTimes(1)
    expect(notifier).toHaveBeenCalledWith({ code: 7, message: '名称重复' })
  })

  it('网络错误（code=-1）同样被透传', () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)

    notifyError({ code: -1, message: '网络异常，请稍后重试' })

    expect(notifier).toHaveBeenCalledWith({ code: -1, message: '网络异常，请稍后重试' })
  })

  it('会话过期（401）跳过提示——已由请求层跳登录，避免重复打扰', () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)

    notifyError({ code: SESSION_TIMEOUT_ERROR_CODE, message: '登录已过期，请重新登录' })

    expect(notifier).not.toHaveBeenCalled()
  })

  it('code=0（成功）若误调用也会透传，由调用方保证只在错误路径调用', () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)

    notifyError({ code: 0, message: '' })

    expect(notifier).toHaveBeenCalledWith({ code: 0, message: '' })
  })

  it('未注入提示函数时静默，不抛异常（纯逻辑单测/SSR 场景）', () => {
    expect(() => notifyError({ code: 1, message: '错误' })).not.toThrow()
  })

  it('clearErrorNotifier 后不再提示', () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    clearErrorNotifier()

    notifyError({ code: 1, message: '错误' })

    expect(notifier).not.toHaveBeenCalled()
  })

  it('重复注入时以最后一次为准', () => {
    const first = vi.fn()
    const second = vi.fn()
    setErrorNotifier(first)
    setErrorNotifier(second)

    notifyError({ code: 1, message: '错误' })

    expect(first).not.toHaveBeenCalled()
    expect(second).toHaveBeenCalledTimes(1)
  })
})
