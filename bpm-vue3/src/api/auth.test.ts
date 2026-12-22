import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  HOME_PATH,
  LOGIN_ENDPOINT,
  LOGIN_FAILURE_MESSAGE,
  LOGIN_NETWORK_ERROR_MESSAGE,
  LOGIN_PATH,
  LOGIN_SERVICE_ERROR_MESSAGE,
  LOGOUT_ENDPOINT,
  SESSION_PROBE_ENDPOINT,
  SESSION_PROBE_QUERY,
  isLoginSuccessUrl,
  login,
  logout,
  probeSession
} from './auth'

describe('isLoginSuccessUrl', () => {
  it('最终路径为 /home 时判定登录成功', () => {
    expect(isLoginSuccessUrl('http://localhost/home')).toBe(true)
    expect(isLoginSuccessUrl('http://localhost:8889/home')).toBe(true)
  })

  it('带 ;jsessionid URL 重写后缀的 /home 也判定成功（联调真实形态）', () => {
    expect(isLoginSuccessUrl('http://127.0.0.1:8889/home;jsessionid=E9BE587BF9E83DE6B77BEF5B58589C89')).toBe(true)
    expect(isLoginSuccessUrl('/home;jsessionid=ABC123')).toBe(true)
  })

  it('最终路径为 /login 时判定登录失败', () => {
    expect(isLoginSuccessUrl('http://localhost/login')).toBe(false)
  })

  it('其它路径与非法 URL 均判定为失败', () => {
    expect(isLoginSuccessUrl('http://localhost/other')).toBe(false)
    expect(isLoginSuccessUrl('')).toBe(false)
  })
})

describe('login', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('复用 POST /login 并在成功后返回 success', async () => {
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, url: `http://localhost${HOME_PATH}` })
    vi.stubGlobal('fetch', fetchMock)

    const result = await login('admin', 'secret')

    expect(result).toEqual({ success: true, message: '' })
    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe(LOGIN_ENDPOINT)
    expect(options.method).toBe('POST')
    expect(options.credentials).toBe('same-origin')
    expect((options.body as URLSearchParams).get('username')).toBe('admin')
    expect((options.body as URLSearchParams).get('password')).toBe('secret')
  })

  it('账号密码错误（200 停留在 /login）时返回后端展示文案', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, url: `http://localhost${LOGIN_PATH}` }))

    const result = await login('admin', 'wrong')

    expect(result.success).toBe(false)
    expect(result.message).toBe(LOGIN_FAILURE_MESSAGE)
  })

  it('后端未启动/代理 500 时返回服务连接失败提示，而不是账号密码错误', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 500, url: `http://localhost${LOGIN_PATH}` }))

    const result = await login('admin', 'secret')

    expect(result.success).toBe(false)
    expect(result.message).toBe(LOGIN_SERVICE_ERROR_MESSAGE)
    expect(result.message).not.toBe(LOGIN_FAILURE_MESSAGE)
  })

  it('网关/代理不可用（502/503/504）时返回服务连接失败提示', async () => {
    for (const status of [502, 503, 504]) {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status, url: `http://localhost${LOGIN_PATH}` }))
      const result = await login('admin', 'secret')
      expect(result.message).toBe(LOGIN_SERVICE_ERROR_MESSAGE)
    }
  })

  it('网络异常时返回友好网络提示且不抛出', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))

    const result = await login('admin', 'secret')

    expect(result.success).toBe(false)
    expect(result.message).toBe(LOGIN_NETWORK_ERROR_MESSAGE)
  })
})

describe('logout', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('复用 GET /logOut', async () => {
    const fetchMock = vi.fn().mockResolvedValue({ url: `http://localhost${LOGIN_PATH}` })
    vi.stubGlobal('fetch', fetchMock)

    await logout()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe(LOGOUT_ENDPOINT)
    expect(options.method).toBe('GET')
    expect(options.credentials).toBe('same-origin')
  })

  it('网络异常时抛出异常，交由 store 清理本地状态', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    await expect(logout()).rejects.toThrow('offline')
  })
})

describe('probeSession', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('受保护接口返回 200 且未落登录页 → 会话有效', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      url: `http://localhost${SESSION_PROBE_ENDPOINT}?${SESSION_PROBE_QUERY}`,
      headers: { get: () => null }
    })
    vi.stubGlobal('fetch', fetchMock)

    await expect(probeSession()).resolves.toBe(true)
    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toContain(SESSION_PROBE_ENDPOINT)
    expect(options.credentials).toBe('same-origin')
    expect((options.headers as Record<string, string>)['X-Requested-With']).toBe('XMLHttpRequest')
  })

  it('响应头 logStat=timeout → 会话失效', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        url: `http://localhost${SESSION_PROBE_ENDPOINT}`,
        headers: { get: (key: string) => (key === 'logStat' ? 'timeout' : null) }
      })
    )
    await expect(probeSession()).resolves.toBe(false)
  })

  it('跟随重定向落到 /login → 会话失效', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        url: `http://localhost${LOGIN_PATH}`,
        headers: { get: () => null }
      })
    )
    await expect(probeSession()).resolves.toBe(false)
  })

  it('带 jsessionid 后缀的 /login 也判失效', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        url: `http://localhost${LOGIN_PATH};jsessionid=ABC123`,
        headers: { get: () => null }
      })
    )
    await expect(probeSession()).resolves.toBe(false)
  })

  it('网络异常 → 会话失效且不抛出', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    await expect(probeSession()).resolves.toBe(false)
  })
})
