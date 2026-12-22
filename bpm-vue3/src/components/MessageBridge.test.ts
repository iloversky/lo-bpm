import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

// vi.mock 工厂会被提升到文件顶部，共享的 mock 函数必须用 vi.hoisted 定义
const { messageError, setErrorNotifier, clearErrorNotifier } = vi.hoisted(() => ({
  messageError: vi.fn(),
  setErrorNotifier: vi.fn(),
  clearErrorNotifier: vi.fn()
}))

vi.mock('naive-ui', () => ({
  useMessage: () => ({ error: messageError })
}))

vi.mock('@/utils/errorNotifier', () => ({
  setErrorNotifier,
  clearErrorNotifier
}))

import MessageBridge from './MessageBridge.vue'

describe('MessageBridge 错误提示桥接', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    vi.clearAllMocks()
  })

  it('挂载时注入提示函数，该函数调用 NMessage.error 展示 message', () => {
    mount(MessageBridge)

    expect(setErrorNotifier).toHaveBeenCalledTimes(1)
    const notifier = setErrorNotifier.mock.calls[0][0]

    notifier({ code: 7, message: '名称重复' })

    expect(messageError).toHaveBeenCalledWith('名称重复', expect.objectContaining({ keepAliveOnHover: true }))
  })

  it('卸载时清理注入，避免泄漏', () => {
    const wrapper = mount(MessageBridge)
    expect(clearErrorNotifier).not.toHaveBeenCalled()

    wrapper.unmount()

    expect(clearErrorNotifier).toHaveBeenCalledTimes(1)
  })

  it('不渲染可见内容（纯桥接组件）', () => {
    const wrapper = mount(MessageBridge)
    expect(wrapper.find('span').attributes('style')).toContain('display: none')
    wrapper.unmount()
  })
})
