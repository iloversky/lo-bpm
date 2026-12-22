import { computed, ref, watch } from 'vue'

/**
 * 全站主题偏好：跟随系统（默认）/ 亮色 / 深色。
 *
 * - 首次进入且无本地记忆时跟随系统 prefers-color-scheme；
 * - 用户手动选择后写入 localStorage['bpmwf.theme']，之后按记忆生效；
 * - 解析结果同步到 html[data-theme] 与 color-scheme，供全局 CSS 变量与 Naive UI 使用。
 */
export type ThemePreference = 'system' | 'light' | 'dark'
export type ResolvedTheme = 'light' | 'dark'

export const THEME_STORAGE_KEY = 'bpmwf.theme'
export const THEME_MEDIA_QUERY = '(prefers-color-scheme: dark)'

export interface ThemeControllerOptions {
  storageKey?: string
  /** 读取系统暗色偏好；测试/无 window 环境可注入 */
  getSystemDark?: () => boolean
  /** 订阅系统偏好变化，返回取消订阅函数 */
  subscribeSystemChange?: (listener: (isDark: boolean) => void) => () => void
  /** 将解析后的主题写入 DOM；测试可注入 */
  applyTheme?: (theme: ResolvedTheme) => void
  /** 存储实现；测试可注入 */
  storage?: Pick<Storage, 'getItem' | 'setItem'> | null
}

function normalizePreference(value: string | null | undefined): ThemePreference {
  return value === 'light' || value === 'dark' || value === 'system' ? value : 'system'
}

function defaultGetSystemDark(): boolean {
  // jsdom/测试环境无 matchMedia 时回退深色，保持既有页面默认视觉
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return true
  return window.matchMedia(THEME_MEDIA_QUERY).matches
}

function defaultSubscribeSystemChange(listener: (isDark: boolean) => void): () => void {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return () => {}
  const media = window.matchMedia(THEME_MEDIA_QUERY)
  const handler = (event: MediaQueryListEvent): void => listener(event.matches)
  if (typeof media.addEventListener === 'function') {
    media.addEventListener('change', handler)
    return () => media.removeEventListener('change', handler)
  }
  // 兼容旧版 Safari
  if (typeof media.addListener === 'function') {
    media.addListener(handler)
    return () => media.removeListener(handler)
  }
  return () => {}
}

function defaultApplyTheme(theme: ResolvedTheme): void {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  root.dataset.theme = theme
  root.style.colorScheme = theme
}

function defaultStorage(): Pick<Storage, 'getItem' | 'setItem'> | null {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null
  } catch {
    return null
  }
}

/**
 * 创建主题控制器。
 *
 * <p>App 内使用模块级单例；单元测试可注入系统偏好/存储/DOM 写入函数，避免依赖浏览器环境。</p>
 */
export function createThemeController(options: ThemeControllerOptions = {}) {
  const storageKey = options.storageKey ?? THEME_STORAGE_KEY
  const storage = options.storage === undefined ? defaultStorage() : options.storage
  const getSystemDark = options.getSystemDark ?? defaultGetSystemDark
  const subscribeSystemChange = options.subscribeSystemChange ?? defaultSubscribeSystemChange
  const applyTheme = options.applyTheme ?? defaultApplyTheme

  let stored: string | null = null
  try {
    stored = storage?.getItem(storageKey) ?? null
  } catch {
    stored = null
  }

  const preference = ref<ThemePreference>(normalizePreference(stored))
  const systemDark = ref<boolean>(getSystemDark())

  const resolvedTheme = computed<ResolvedTheme>(() =>
    preference.value === 'system' ? (systemDark.value ? 'dark' : 'light') : preference.value
  )
  const systemTheme = computed<ResolvedTheme>(() => (systemDark.value ? 'dark' : 'light'))
  const isDark = computed(() => resolvedTheme.value === 'dark')
  const isLight = computed(() => resolvedTheme.value === 'light')

  // 初始即同步 DOM，避免首屏闪烁
  applyTheme(resolvedTheme.value)
  const stopWatch = watch(resolvedTheme, (theme) => applyTheme(theme), { flush: 'sync' })
  const unsubscribe = subscribeSystemChange((isSystemDark) => {
    systemDark.value = isSystemDark
  })

  function setPreference(next: ThemePreference): void {
    const normalized = normalizePreference(next)
    preference.value = normalized
    try {
      storage?.setItem(storageKey, normalized)
    } catch {
      // 隐私模式/存储禁用：仅当前会话生效
    }
  }

  /** 在亮/暗之间立即切换（手动切换后不再跟随系统，直到重新选择跟随系统） */
  function toggleTheme(): void {
    setPreference(resolvedTheme.value === 'dark' ? 'light' : 'dark')
  }

  function dispose(): void {
    stopWatch()
    unsubscribe()
  }

  return {
    preference,
    systemTheme,
    resolvedTheme,
    isDark,
    isLight,
    setPreference,
    toggleTheme,
    dispose
  }
}

export type ThemeController = ReturnType<typeof createThemeController>

const themeController = createThemeController()

/** 全站统一主题入口：App / 布局 / 图表等共享同一份响应式状态 */
export function useTheme(): ThemeController {
  return themeController
}

/** 主题偏好显示文案（顶栏/设置项复用） */
export function themePreferenceLabel(preference: ThemePreference, systemTheme: ResolvedTheme): string {
  if (preference === 'system') return `跟随系统（${systemTheme === 'dark' ? '深色' : '亮色'}）`
  return preference === 'dark' ? '深色' : '亮色'
}