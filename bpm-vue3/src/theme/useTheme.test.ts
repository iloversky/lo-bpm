import { describe, expect, it, vi } from 'vitest'
import {
  THEME_STORAGE_KEY,
  createThemeController,
  themePreferenceLabel,
  type ThemeControllerOptions
} from './useTheme'

function createMemoryStorage(initial: Record<string, string> = {}) {
  const data = new Map<string, string>(Object.entries(initial))
  return {
    data,
    storage: {
      getItem: (key: string) => data.get(key) ?? null,
      setItem: (key: string, value: string) => {
        data.set(key, value)
      }
    }
  }
}

function setup(overrides: Partial<ThemeControllerOptions> = {}) {
  const applied: string[] = []
  let systemListener: ((isDark: boolean) => void) | null = null
  const memory = createMemoryStorage()
  const controller = createThemeController({
    storage: memory.storage,
    getSystemDark: () => false,
    subscribeSystemChange: (listener) => {
      systemListener = listener
      return () => {
        systemListener = null
      }
    },
    applyTheme: (theme) => applied.push(theme),
    ...overrides
  })
  return {
    controller,
    memory,
    applied,
    emitSystemChange: (isDark: boolean) => systemListener?.(isDark)
  }
}

describe('useTheme 主题控制器', () => {
  it('无本地记忆时默认跟随系统，并立即应用解析结果', () => {
    const { controller, applied } = setup({ getSystemDark: () => true })
    expect(controller.preference.value).toBe('system')
    expect(controller.systemTheme.value).toBe('dark')
    expect(controller.resolvedTheme.value).toBe('dark')
    expect(controller.isDark.value).toBe(true)
    expect(controller.isLight.value).toBe(false)
    expect(applied).toEqual(['dark'])
  })

  it('系统偏好变化时，跟随系统模式自动切换亮/深', () => {
    const { controller, applied, emitSystemChange } = setup({ getSystemDark: () => false })
    expect(controller.resolvedTheme.value).toBe('light')

    emitSystemChange(true)
    expect(controller.resolvedTheme.value).toBe('dark')
    expect(controller.isDark.value).toBe(true)

    emitSystemChange(false)
    expect(controller.resolvedTheme.value).toBe('light')
    expect(applied).toEqual(['light', 'dark', 'light'])
  })

  it('本地记忆为 light 时优先使用手动偏好', () => {
    const memory = createMemoryStorage({ [THEME_STORAGE_KEY]: 'light' })
    const applied: string[] = []
    const controller = createThemeController({
      storage: memory.storage,
      getSystemDark: () => true,
      subscribeSystemChange: () => () => {},
      applyTheme: (theme) => applied.push(theme)
    })
    expect(controller.preference.value).toBe('light')
    expect(controller.resolvedTheme.value).toBe('light')
    expect(applied).toEqual(['light'])
  })

  it('未知存储值回退为跟随系统', () => {
    const memory = createMemoryStorage({ [THEME_STORAGE_KEY]: 'sepia' })
    const controller = createThemeController({
      storage: memory.storage,
      getSystemDark: () => true,
      subscribeSystemChange: () => () => {},
      applyTheme: () => {}
    })
    expect(controller.preference.value).toBe('system')
    expect(controller.resolvedTheme.value).toBe('dark')
  })

  it('手动选择后写入本地并停止跟随系统变化', () => {
    const { controller, memory, applied, emitSystemChange } = setup({ getSystemDark: () => true })
    controller.setPreference('light')

    expect(controller.preference.value).toBe('light')
    expect(controller.resolvedTheme.value).toBe('light')
    expect(memory.data.get(THEME_STORAGE_KEY)).toBe('light')
    expect(applied).toEqual(['dark', 'light'])

    emitSystemChange(false)
    emitSystemChange(true)
    expect(controller.resolvedTheme.value).toBe('light')
    expect(applied).toEqual(['dark', 'light'])

    controller.setPreference('system')
    expect(controller.resolvedTheme.value).toBe('dark')
  })

  it('toggleTheme 在亮/暗之间切换并记住手动偏好', () => {
    const { controller, memory } = setup({ getSystemDark: () => true })
    controller.toggleTheme()
    expect(controller.resolvedTheme.value).toBe('light')
    expect(memory.data.get(THEME_STORAGE_KEY)).toBe('light')

    controller.toggleTheme()
    expect(controller.resolvedTheme.value).toBe('dark')
    expect(memory.data.get(THEME_STORAGE_KEY)).toBe('dark')
  })

  it('dispose 后取消系统监听与副作用', () => {
    const stopSpy = vi.fn()
    let listener: ((isDark: boolean) => void) | null = null
    const controller = createThemeController({
      storage: null,
      getSystemDark: () => false,
      subscribeSystemChange: (fn) => {
        listener = fn
        return stopSpy
      },
      applyTheme: () => {}
    })
    expect(listener).toBeTypeOf('function')
    controller.dispose()
    expect(stopSpy).toHaveBeenCalledTimes(1)
  })

  it('themePreferenceLabel 生成顶栏展示文案', () => {
    expect(themePreferenceLabel('system', 'dark')).toBe('跟随系统（深色）')
    expect(themePreferenceLabel('system', 'light')).toBe('跟随系统（亮色）')
    expect(themePreferenceLabel('light', 'dark')).toBe('亮色')
    expect(themePreferenceLabel('dark', 'light')).toBe('深色')
  })
})