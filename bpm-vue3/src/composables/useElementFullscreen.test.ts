import { describe, expect, it, vi } from 'vitest'
import { defineComponent, h, nextTick, ref } from 'vue'
import { mount } from '@vue/test-utils'
import { useElementFullscreen } from './useElementFullscreen'

type FullscreenApi = ReturnType<typeof useElementFullscreen>

function mountHost() {
  const target = ref<HTMLElement | null>(null)
  let api!: FullscreenApi
  const Host = defineComponent({
    setup() {
      api = useElementFullscreen(target)
      return () => h('div', { ref: target, class: 'fullscreen-target' })
    }
  })
  const wrapper = mount(Host, { attachTo: document.body })
  return { wrapper, target, getApi: () => api }
}

describe('useElementFullscreen', () => {
  it('浏览器不支持 Fullscreen API 时降级为页面内全屏，Esc 可退出', async () => {
    const { wrapper, getApi } = mountHost()
    await nextTick()
    const api = getApi()
    expect(api.isFullscreen.value).toBe(false)

    await api.toggleFullscreen()
    expect(api.isFullscreen.value).toBe(true)
    expect(api.nativeFullscreen.value).toBe(false)
    expect(api.fallbackFullscreen.value).toBe(true)

    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    expect(api.isFullscreen.value).toBe(false)
    expect(api.fallbackFullscreen.value).toBe(false)
    wrapper.unmount()
  })

  it('支持 Fullscreen API 时走浏览器全屏并监听退出事件', async () => {
    const { wrapper, target, getApi } = mountHost()
    await nextTick()
    const el = target.value as HTMLElement & { requestFullscreen?: () => Promise<void> }
    let active: Element | null = null
    Object.defineProperty(document, 'fullscreenElement', {
      configurable: true,
      get: () => active
    })
    const requestFullscreen = vi.fn(async () => {
      active = el
      document.dispatchEvent(new Event('fullscreenchange'))
    })
    el.requestFullscreen = requestFullscreen
    const exitFullscreen = vi.fn(async () => {
      active = null
      document.dispatchEvent(new Event('fullscreenchange'))
    })
    Object.defineProperty(document, 'exitFullscreen', {
      configurable: true,
      value: exitFullscreen
    })

    const api = getApi()
    await api.toggleFullscreen()
    expect(requestFullscreen).toHaveBeenCalledTimes(1)
    expect(api.isFullscreen.value).toBe(true)
    expect(api.nativeFullscreen.value).toBe(true)
    expect(api.fallbackFullscreen.value).toBe(false)

    await api.toggleFullscreen()
    expect(exitFullscreen).toHaveBeenCalledTimes(1)
    expect(api.isFullscreen.value).toBe(false)

    // 模拟浏览器 Esc 退出（外部触发 fullscreenchange）
    await api.toggleFullscreen()
    active = null
    document.dispatchEvent(new Event('fullscreenchange'))
    expect(api.isFullscreen.value).toBe(false)

    wrapper.unmount()
    delete (document as { fullscreenElement?: unknown }).fullscreenElement
    delete (document as { exitFullscreen?: unknown }).exitFullscreen
  })

  it('requestFullscreen 被拒绝时降级为页面内全屏', async () => {
    const { wrapper, target, getApi } = mountHost()
    await nextTick()
    const el = target.value as HTMLElement & { requestFullscreen?: () => Promise<void> }
    el.requestFullscreen = vi.fn(async () => {
      throw new Error('permission denied')
    })
    const api = getApi()
    await api.toggleFullscreen()
    expect(api.isFullscreen.value).toBe(true)
    expect(api.fallbackFullscreen.value).toBe(true)

    await api.toggleFullscreen()
    expect(api.isFullscreen.value).toBe(false)
    wrapper.unmount()
  })
})