import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('@/api/auth', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  probeSession: vi.fn()
}))

import { login as loginRequest, logout as logoutRequest, probeSession } from '@/api/auth'
import { useAuthStore } from './auth'
import { HOME_SCOPE_STORAGE_KEY, useHomeStore } from './home'

const mockedLogin = vi.mocked(loginRequest)
const mockedLogout = vi.mocked(logoutRequest)
const mockedProbe = vi.mocked(probeSession)

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    sessionStorage.clear()
    localStorage.clear()
  })

  it('初始为未登录且用户名为空', () => {
    const store = useAuthStore()
    expect(store.isAuthenticated).toBe(false)
    expect(store.username).toBe('')
    expect(store.user).toBeNull()
  })

  it('登录成功仅缓存展示用户名，不缓存密码', async () => {
    mockedLogin.mockResolvedValue({ success: true, message: '' })
    const store = useAuthStore()

    const result = await store.login('admin', 'secret')

    expect(result.success).toBe(true)
    expect(store.isAuthenticated).toBe(true)
    expect(store.user).toEqual({ username: 'admin' })
    expect(store.user).not.toHaveProperty('password')
  })

  it('登录失败不写入登录态', async () => {
    mockedLogin.mockResolvedValue({ success: false, message: '用户名或密码错误!' })
    const store = useAuthStore()

    const result = await store.login('admin', 'wrong')

    expect(result.success).toBe(false)
    expect(store.isAuthenticated).toBe(false)
    expect(store.user).toBeNull()
  })

  it('登出调用后端并在请求失败时也清空本地登录态', async () => {
    mockedLogin.mockResolvedValue({ success: true, message: '' })
    const store = useAuthStore()
    await store.login('admin', 'secret')

    mockedLogout.mockRejectedValueOnce(new Error('offline'))
    await expect(store.logout()).rejects.toThrow('offline')

    expect(mockedLogout).toHaveBeenCalledTimes(1)
    expect(store.isAuthenticated).toBe(false)
    expect(store.user).toBeNull()
  })

  it('setUser / reset 作为会话恢复扩展点只操作展示信息', () => {
    const store = useAuthStore()

    store.setUser('restored-user')
    expect(store.username).toBe('restored-user')
    expect(store.user).toEqual({ username: 'restored-user' })

    store.reset()
    expect(store.isAuthenticated).toBe(false)
    expect(store.user).toBeNull()
  })

  it('登录成功后仅展示用户名写入 sessionStorage，不含任何凭证', async () => {
    mockedLogin.mockResolvedValue({ success: true, message: '' })
    const store = useAuthStore()
    await store.login('admin', 'secret')

    expect(sessionStorage.getItem('activiti.username')).toBe('admin')
    expect(sessionStorage.getItem('activiti.username')).not.toContain('secret')
  })

  it('restoreSession 探测有效时用缓存展示名恢复登录态', async () => {
    mockedProbe.mockResolvedValue(true)
    const store = useAuthStore()
    store.setUser('cached-user')

    const valid = await store.restoreSession()

    expect(valid).toBe(true)
    expect(store.isAuthenticated).toBe(true)
    // setUser 不写缓存，故回退到占位名；验证恢复不依赖内存态
    expect(store.username).toBe('用户')
  })

  it('restoreSession 探测有效时读取 sessionStorage 展示名', async () => {
    mockedProbe.mockResolvedValue(true)
    sessionStorage.setItem('activiti.username', 'admin')
    const store = useAuthStore()

    const valid = await store.restoreSession()

    expect(valid).toBe(true)
    expect(store.username).toBe('admin')
  })

  it('restoreSession 探测失效时清空本地态与缓存', async () => {
    mockedProbe.mockResolvedValue(false)
    sessionStorage.setItem('activiti.username', 'admin')
    const store = useAuthStore()
    store.setUser('admin')

    const valid = await store.restoreSession()

    expect(valid).toBe(false)
    expect(store.isAuthenticated).toBe(false)
    expect(store.user).toBeNull()
    expect(sessionStorage.getItem('activiti.username')).toBeNull()
  })

  it('reset 同时清理 sessionStorage 展示名', async () => {
    mockedLogin.mockResolvedValue({ success: true, message: '' })
    const store = useAuthStore()
    await store.login('admin', 'secret')
    expect(sessionStorage.getItem('activiti.username')).toBe('admin')

    store.reset()
    expect(sessionStorage.getItem('activiti.username')).toBeNull()
  })

  it('reset 同时清除首页全局视图偏好，避免换账号后串味', () => {
    const store = useAuthStore()
    const homeStore = useHomeStore()
    homeStore.setScope('all')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBe('all')

    store.reset()

    expect(homeStore.scope).toBe('mine')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBeNull()
  })
})
