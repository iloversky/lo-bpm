import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/utils/request', () => ({
  requestRaw: vi.fn()
}))

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ username: () => 'ADMIN' })
}))

import { requestRaw } from '@/utils/request'
import { HOME_ENDPOINTS, getHomeSummary } from './home'

const mockedRaw = vi.mocked(requestRaw)

describe('首页聚合接口（U-18）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('默认以 mine 范围请求并归一化成功响应', async () => {
    const data = { counts: { todo: 1 }, timeoutTodos: [] }
    mockedRaw.mockResolvedValueOnce({ data: { code: 0, data, message: 'ok' } } as never)

    const result = await getHomeSummary()

    expect(result.ok).toBe(true)
    expect(result.data).toBe(data)
    const config = mockedRaw.mock.calls[0][0]
    expect(config.method).toBe('GET')
    expect(config.url).toBe(HOME_ENDPOINTS.SUMMARY)
    expect(config.params).toEqual({ scope: 'mine' })
  })

  it('显式 all 范围透传 scope', async () => {
    mockedRaw.mockResolvedValueOnce({ data: { code: 0, data: { counts: {} }, message: 'ok' } } as never)
    await getHomeSummary('all')
    expect(mockedRaw.mock.calls[0][0].params).toEqual({ scope: 'all' })
  })

  it('业务失败码归一化为 ok:false 并透传中文消息', async () => {
    mockedRaw.mockResolvedValueOnce({ data: { code: 2001, data: null, message: '无权查看全局超时待办' } } as never)
    const result = await getHomeSummary('all')
    expect(result.ok).toBe(false)
    expect(result.message).toBe('无权查看全局超时待办')
    expect(result.data).toBeNull()
  })

  it('网络异常继续抛出，由 composable 兜底', async () => {
    mockedRaw.mockRejectedValueOnce(new Error('网络异常'))
    await expect(getHomeSummary()).rejects.toThrow('网络异常')
  })
})
