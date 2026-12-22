import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

import {
  HOME_SCOPE_STORAGE_KEY,
  clearPersistedHomeScope,
  readPersistedHomeScope,
  useHomeStore,
  writePersistedHomeScope
} from './home'

describe('home store（U-21 首页全局视图偏好）', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
    setActivePinia(createPinia())
  })

  it('初始为「仅本人」', () => {
    const store = useHomeStore()
    expect(store.scope).toBe('mine')
    expect(store.isAll).toBe(false)
  })

  it('存在持久化值时初始化为该范围', () => {
    localStorage.setItem(HOME_SCOPE_STORAGE_KEY, 'all')
    setActivePinia(createPinia())
    const store = useHomeStore()
    expect(store.scope).toBe('all')
    expect(store.isAll).toBe(true)
  })

  it('持久化值非法时回退为「仅本人」', () => {
    localStorage.setItem(HOME_SCOPE_STORAGE_KEY, '乱写的值')
    setActivePinia(createPinia())
    expect(useHomeStore().scope).toBe('mine')
  })

  it('setScope 更新内存态并写入 localStorage', () => {
    const store = useHomeStore()
    store.setScope('all')
    expect(store.scope).toBe('all')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBe('all')

    store.setScope('mine')
    expect(store.scope).toBe('mine')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBe('mine')
  })

  it('clearScope 回到「仅本人」并清除持久化值', () => {
    const store = useHomeStore()
    store.setScope('all')
    store.clearScope()
    expect(store.scope).toBe('mine')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBeNull()
  })

  it('存储不可用时静默降级，不抛异常', () => {
    const spy = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('QuotaExceededError')
    })
    const store = useHomeStore()
    expect(() => store.setScope('all')).not.toThrow()
    expect(store.scope).toBe('all')
    spy.mockRestore()
  })

  it('读取引用函数在存储不可用时回退「仅本人」', () => {
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('SecurityError')
    })
    expect(readPersistedHomeScope()).toBe('mine')
    spy.mockRestore()
  })

  it('读写清除引用函数与 store 行为一致', () => {
    writePersistedHomeScope('all')
    expect(readPersistedHomeScope()).toBe('all')
    clearPersistedHomeScope()
    expect(readPersistedHomeScope()).toBe('mine')
  })
})
