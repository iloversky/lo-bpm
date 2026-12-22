import { computed, onBeforeUnmount, onMounted, ref, type Ref } from 'vue'

/**
 * 元素级全屏：优先使用浏览器 Fullscreen API；不支持或被浏览器策略拒绝时，
 * 降级为页面内 fixed 铺满（由调用方通过 fallbackFullscreen 挂类名）。
 */
export function useElementFullscreen(target: Ref<HTMLElement | null>) {
  const nativeFullscreen = ref(false)
  const fallbackFullscreen = ref(false)
  const isFullscreen = computed(() => nativeFullscreen.value || fallbackFullscreen.value)

  function syncNativeState(): void {
    nativeFullscreen.value = !!target.value && document.fullscreenElement === target.value
    if (nativeFullscreen.value) fallbackFullscreen.value = false
  }

  function onFullscreenChange(): void {
    syncNativeState()
  }

  function onKeydown(event: KeyboardEvent): void {
    // 页面内降级全屏没有浏览器原生 Esc 退出，手动补上
    if (event.key === 'Escape' && fallbackFullscreen.value) {
      fallbackFullscreen.value = false
    }
  }

  async function enterFullscreen(): Promise<void> {
    const el = target.value
    if (!el) return
    if (typeof el.requestFullscreen === 'function') {
      try {
        await el.requestFullscreen()
        nativeFullscreen.value = true
        fallbackFullscreen.value = false
        return
      } catch {
        // 无用户手势、iframe 权限受限等场景降级为页面内全屏
      }
    }
    fallbackFullscreen.value = true
  }

  async function exitFullscreen(): Promise<void> {
    if (nativeFullscreen.value) {
      try {
        await document.exitFullscreen?.()
      } catch {
        // 浏览器拒绝退出时仍清理本地状态，避免按钮卡在「退出全屏」
      }
      nativeFullscreen.value = false
    }
    fallbackFullscreen.value = false
  }

  async function toggleFullscreen(): Promise<void> {
    if (isFullscreen.value) await exitFullscreen()
    else await enterFullscreen()
  }

  onMounted(() => {
    document.addEventListener('fullscreenchange', onFullscreenChange)
    window.addEventListener('keydown', onKeydown)
  })

  onBeforeUnmount(() => {
    document.removeEventListener('fullscreenchange', onFullscreenChange)
    window.removeEventListener('keydown', onKeydown)
    if (nativeFullscreen.value && document.fullscreenElement === target.value) {
      void document.exitFullscreen?.().catch(() => {})
    }
  })

  return {
    isFullscreen,
    nativeFullscreen,
    fallbackFullscreen,
    enterFullscreen,
    exitFullscreen,
    toggleFullscreen
  }
}