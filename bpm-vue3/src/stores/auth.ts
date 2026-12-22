import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { login as loginRequest, logout as logoutRequest, probeSession } from '@/api/auth'
import { clearPersistedHomeScope, useHomeStore } from './home'
import type { LoginResult, LoginUser } from '@/api/types'

/** sessionStorage 中仅保存展示用户名（非 token/密码/凭证），供刷新后恢复展示 */
const USERNAME_STORAGE_KEY = 'activiti.username'
/** 探测到有效 Session 但无缓存展示名时的占位文案 */
const FALLBACK_USERNAME = '用户'

/** 保存展示用户名；sessionStorage 不可用时静默降级（仅影响刷新后的展示名） */
function saveUsername(name: string): void {
  try {
    sessionStorage.setItem(USERNAME_STORAGE_KEY, name)
  } catch {
    /* 隐私模式/禁用存储：忽略 */
  }
}

function readUsername(): string | null {
  try {
    return sessionStorage.getItem(USERNAME_STORAGE_KEY)
  } catch {
    return null
  }
}

function clearUsername(): void {
  try {
    sessionStorage.removeItem(USERNAME_STORAGE_KEY)
  } catch {
    /* 忽略 */
  }
}

/**
 * 登录态：只缓存用户展示信息，不缓存任何凭证。
 *
 * 登录成功后由后端 HttpSession 持有登录态，浏览器自动携带 JSESSIONID；
 * 前端不用 localStorage/sessionStorage 保存 token，也不保存密码。
 * setUser/reset 作为扩展点，供 T-07/T-08 在请求层与路由层恢复会话时使用。
 */
export const useAuthStore = defineStore('auth', () => {
  const user = ref<LoginUser | null>(null)

  const isAuthenticated = computed(() => user.value !== null)
  const username = computed(() => user.value?.username ?? '')

  /** 调用后端现有 /login；成功后仅记录展示用户名 */
  async function login(name: string, password: string): Promise<LoginResult> {
    const result = await loginRequest(name, password)
    if (result.success) {
      user.value = { username: name }
      saveUsername(name)
    }
    return result
  }

  /** 调用后端现有 /logOut；无论请求结果如何都清理本地登录态 */
  async function logout(): Promise<void> {
    try {
      await logoutRequest()
    } finally {
      reset()
    }
  }

  /**
   * 外部注入展示用户名（例如联调期手工恢复登录态）。
   * 仅设置展示信息，不代表真实 Session 有效。
   */
  function setUser(name: string): void {
    user.value = { username: name }
  }

  /** 清空本地登录态（不调用后端） */
  function reset(): void {
    user.value = null
    clearUsername()
    clearHomeScope()
  }

  /**
   * 清除首页「全局视图」偏好。
   *
   * <p>该偏好按全局视图开关存储，若不随登出清理，管理员账号打开全局视图后退出，
   * 下一个登录的账号会继承这个开关状态。持久化值先清，内存态再清
   * （Pinia 未激活时至少保证落盘值已移除）。</p>
   */
  function clearHomeScope(): void {
    clearPersistedHomeScope()
    try {
      useHomeStore().clearScope()
    } catch {
      /* Pinia 未激活：持久化值已清除，内存态随应用重启失效 */
    }
  }

  /**
   * 刷新页面后恢复登录态（T-08 路由守卫调用）。
   * 探测后端 Session：有效则恢复展示用户名内存态并返回 true；否则清理本地态返回 false。
   * 仅恢复展示信息，真实登录态始终由后端 HttpSession 持有。
   */
  async function restoreSession(): Promise<boolean> {
    const valid = await probeSession()
    if (!valid) {
      reset()
      return false
    }
    user.value = { username: readUsername() ?? FALLBACK_USERNAME }
    return true
  }

  return {
    user,
    isAuthenticated,
    username,
    login,
    logout,
    setUser,
    reset,
    restoreSession,
    $reset: reset
  }
})
