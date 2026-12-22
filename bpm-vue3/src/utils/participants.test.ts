import { beforeEach, describe, expect, it, vi } from 'vitest'

const listUsers = vi.fn()

vi.mock('@/api/task', () => ({
  listUsers: (...args: unknown[]) => listUsers(...args)
}))

import { FALLBACK_USER_LIMIT, loadFallbackUsers, usersToOptions } from './participants'

describe('usersToOptions', () => {
  it('value=username、label=realname||username，忽略空用户名并按顺序去重', () => {
    expect(
      usersToOptions([
        { username: ' ADMIN ', realname: '管理员' },
        { username: 'LISI', realname: '李四' },
        { username: 'ADMIN', realname: '重复用户' },
        { username: 'WANGWU' },
        { username: '' },
        null
      ])
    ).toEqual([
      { label: '管理员', value: 'ADMIN' },
      { label: '李四', value: 'LISI' },
      { label: 'WANGWU', value: 'WANGWU' }
    ])
  })

  it('默认最多保留前 10 个用户（FALLBACK_USER_LIMIT=10）', () => {
    const many = Array.from({ length: 12 }, (_, i) => ({
      username: `U${String(i).padStart(2, '0')}`,
      realname: `用户${i}`
    }))
    const options = usersToOptions(many)
    expect(FALLBACK_USER_LIMIT).toBe(10)
    expect(options).toHaveLength(10)
    expect(options[0]).toEqual({ label: '用户0', value: 'U00' })
    expect(options[9]).toEqual({ label: '用户9', value: 'U09' })
  })

  it('空输入或非法输入返回空数组', () => {
    expect(usersToOptions([])).toEqual([])
    expect(usersToOptions(null as unknown as unknown[])).toEqual([])
    expect(usersToOptions([null, undefined, {}])).toEqual([])
  })
})

describe('loadFallbackUsers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('成功：调 listUsers（无关键字）并返回前 10 个用户选项', async () => {
    listUsers.mockResolvedValue({
      ok: true,
      data: [
        { username: 'ADMIN', realname: 'admin' },
        { username: 'LISI', realname: '李四' }
      ],
      count: 2,
      message: ''
    })

    await expect(loadFallbackUsers()).resolves.toEqual([
      { label: 'admin', value: 'ADMIN' },
      { label: '李四', value: 'LISI' }
    ])
    expect(listUsers).toHaveBeenCalledTimes(1)
  })

  it('业务失败或无数据返回空数组', async () => {
    listUsers.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '查询用户失败' })
    await expect(loadFallbackUsers()).resolves.toEqual([])

    listUsers.mockResolvedValueOnce({ ok: true, data: null, count: 0, message: '' })
    await expect(loadFallbackUsers()).resolves.toEqual([])
  })

  it('异常时返回空数组，不向上抛出', async () => {
    listUsers.mockRejectedValueOnce(new Error('网络异常'))
    await expect(loadFallbackUsers()).resolves.toEqual([])
  })
})
