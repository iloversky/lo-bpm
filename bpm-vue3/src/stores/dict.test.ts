import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { SystemItem } from '@/api/types'

// mock api 层，专注测试 store 的缓存/去重/重试逻辑
vi.mock('@/api/system', () => ({
  listSystems: vi.fn()
}))

import { listSystems } from '@/api/system'
import { useDictStore } from './dict'

const mockedListSystems = vi.mocked(listSystems)

/** 构造可控延迟的 Promise */
function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

const DATA: SystemItem[] = [
  { id: '1', sysName: 'OA系统', sysCode: 'oa' },
  { id: '2', sysName: '财务系统', sysCode: 'fin' }
]

describe('dict store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.resetAllMocks()
  })

  it('ensureLoaded 首次加载数据并设置 loaded/loading 状态', async () => {
    const d = deferred<SystemItem[]>()
    mockedListSystems.mockReturnValueOnce(d.promise)
    const store = useDictStore()

    const pending = store.ensureLoaded()
    expect(store.loading).toBe(true)
    expect(store.loaded).toBe(false)

    d.resolve(DATA)
    const result = await pending

    expect(result).toEqual(DATA)
    expect(store.systems).toEqual(DATA)
    expect(store.loaded).toBe(true)
    expect(store.loading).toBe(false)
    expect(store.error).toBeNull()
    expect(mockedListSystems).toHaveBeenCalledTimes(1)
  })

  it('ensureLoaded 已加载时不重复请求（缓存命中）', async () => {
    mockedListSystems.mockResolvedValueOnce(DATA)
    const store = useDictStore()

    await store.ensureLoaded()
    const second = await store.ensureLoaded()

    expect(second).toEqual(DATA)
    expect(mockedListSystems).toHaveBeenCalledTimes(1)
  })

  it('并发调用 ensureLoaded 复用同一在途请求（并发去重）', async () => {
    const d = deferred<SystemItem[]>()
    mockedListSystems.mockReturnValueOnce(d.promise)
    const store = useDictStore()

    const first = store.ensureLoaded()
    const second = store.ensureLoaded()
    const third = store.ensureLoaded()

    expect(mockedListSystems).toHaveBeenCalledTimes(1)

    d.resolve(DATA)
    const [a, b, c] = await Promise.all([first, second, third])

    expect(a).toEqual(DATA)
    expect(b).toEqual(DATA)
    expect(c).toEqual(DATA)
    expect(store.loaded).toBe(true)
  })

  it('加载失败时记录 error、loaded 保持 false，且不抛给组件', async () => {
    mockedListSystems.mockRejectedValueOnce(new Error('服务不可用'))
    const store = useDictStore()

    const result = await store.ensureLoaded()

    expect(result).toEqual([])
    expect(store.systems).toEqual([])
    expect(store.loaded).toBe(false)
    expect(store.loading).toBe(false)
    expect(store.error).toBe('服务不可用')
  })

  it('失败后再次 ensureLoaded 可重试并成功', async () => {
    mockedListSystems
      .mockRejectedValueOnce(new Error('临时故障'))
      .mockResolvedValueOnce(DATA)
    const store = useDictStore()

    await store.ensureLoaded()
    expect(store.loaded).toBe(false)
    expect(store.error).toBe('临时故障')

    const result = await store.ensureLoaded()
    expect(result).toEqual(DATA)
    expect(store.loaded).toBe(true)
    expect(store.error).toBeNull()
    expect(mockedListSystems).toHaveBeenCalledTimes(2)
  })

  it('非 Error 异常使用兜底提示文案', async () => {
    mockedListSystems.mockRejectedValueOnce('字符串异常')
    const store = useDictStore()

    await store.ensureLoaded()

    expect(store.error).toBe('系统别字典加载失败')
  })

  it('refresh 强制重新请求，即使已加载', async () => {
    mockedListSystems.mockResolvedValueOnce(DATA).mockResolvedValueOnce([])
    const store = useDictStore()

    await store.ensureLoaded()
    expect(store.systems).toEqual(DATA)

    const refreshed = await store.refresh()
    expect(refreshed).toEqual([])
    expect(store.systems).toEqual([])
    expect(store.loaded).toBe(true)
    expect(mockedListSystems).toHaveBeenCalledTimes(2)
  })

  it('refresh 复用在途请求，不产生并发重复调用', async () => {
    const d = deferred<SystemItem[]>()
    mockedListSystems.mockReturnValueOnce(d.promise)
    const store = useDictStore()

    const first = store.ensureLoaded()
    const refreshed = store.refresh()
    expect(mockedListSystems).toHaveBeenCalledTimes(1)

    d.resolve(DATA)
    await Promise.all([first, refreshed])
    expect(store.loaded).toBe(true)
  })

  it('后端返回非数组时归一化为数组，loaded 仍为 true', async () => {
    mockedListSystems.mockResolvedValueOnce(null as unknown as SystemItem[])
    const store = useDictStore()

    await store.ensureLoaded()

    expect(store.systems).toEqual([])
    expect(store.loaded).toBe(true)
  })

  it('options 将字典映射为 NSelect 的 label/value 结构', async () => {
    mockedListSystems.mockResolvedValueOnce(DATA)
    const store = useDictStore()

    await store.ensureLoaded()

    expect(store.options).toEqual([
      { label: 'OA系统', value: '1' },
      { label: '财务系统', value: '2' }
    ])
  })

  it('options 初始为空数组', () => {
    const store = useDictStore()
    expect(store.options).toEqual([])
  })
})
