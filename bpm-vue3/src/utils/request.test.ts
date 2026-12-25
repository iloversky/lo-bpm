import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError, AxiosHeaders, type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { RESULT_SUCCESS_CODE } from '@/api/types'
import { clearErrorNotifier, setErrorNotifier } from './errorNotifier'
import {
  AJAX_HEADER,
  AJAX_HEADER_VALUE,
  ApiError,
  BIZ_ERROR_CODE,
  DEFAULT_ERROR_MESSAGE,
  DEFAULT_REQUEST_TIMEOUT_MS,
  NETWORK_ERROR_CODE,
  NETWORK_ERROR_MESSAGE,
  REQUEST_TIMEOUT_MESSAGE,
  SESSION_TIMEOUT_CODE,
  SESSION_TIMEOUT_MESSAGE,
  clearSessionTimeoutHandler,
  del,
  get,
  http,
  isSessionTimeoutResponse,
  normalizeResponse,
  post,
  put,
  request,
  requestRaw,
  setSessionTimeoutHandler,
  triggerSessionTimeout
} from './request'

/** 构造一个最小 AxiosResponse，供拦截器测试 */
function makeResponse(
  config: InternalAxiosRequestConfig,
  data: unknown,
  headers: Record<string, string> = {},
  requestPayload?: unknown
): AxiosResponse {
  return {
    data,
    status: 200,
    statusText: 'OK',
    headers,
    config,
    request: requestPayload
  }
}

describe('请求层实例配置', () => {
  it('同域 baseURL、withCredentials、timeout 符合契约', () => {
    expect(http.defaults.baseURL).toBe('')
    expect(http.defaults.withCredentials).toBe(true)
    expect(http.defaults.timeout).toBe(DEFAULT_REQUEST_TIMEOUT_MS)
  })
})

describe('normalizeResponse 状态适配', () => {
  it('识别新 Result 格式：code=0 成功，data 透传', () => {
    expect(normalizeResponse({ code: 0, data: { id: 1 }, message: '' })).toEqual({
      code: 0,
      data: { id: 1 },
      message: ''
    })
  })

  it('识别新 Result 格式：code 非 0 为失败并透传 message', () => {
    expect(normalizeResponse({ code: 9, data: null, message: '参数错误' })).toEqual({
      code: 9,
      data: null,
      message: '参数错误'
    })
  })

  it.each([
    ['S', RESULT_SUCCESS_CODE],
    ['success', RESULT_SUCCESS_CODE],
    ['成功', RESULT_SUCCESS_CODE],
    ['F', BIZ_ERROR_CODE],
    ['error', BIZ_ERROR_CODE],
    ['失败', BIZ_ERROR_CODE]
  ])('旧 REST state=%s 映射为 code=%s', (state, code) => {
    const result = normalizeResponse({ state, data: 'x', message: '提示' })
    expect(result.code).toBe(code)
    expect(result.data).toBe('x')
  })

  it('识别 NotifyServiceImpl 的 E 状态为失败', () => {
    expect(normalizeResponse({ state: 'E', message: '通知失败' }).code).toBe(BIZ_ERROR_CODE)
  })

  it('未知 state 保守判失败，message 缺省时用兜底文案', () => {
    expect(normalizeResponse({ state: 'WEIRD' })).toEqual({
      code: BIZ_ERROR_CODE,
      data: null,
      message: DEFAULT_ERROR_MESSAGE
    })
  })

  it('兼容 msg / resMsg 文案字段', () => {
    expect(normalizeResponse({ state: 'F', msg: '甲' }).message).toBe('甲')
    expect(normalizeResponse({ state: 'F', resMsg: '乙' }).message).toBe('乙')
  })

  it('裸数据与 null 作为成功透传', () => {
    expect(normalizeResponse({ id: 2 })).toEqual({
      code: RESULT_SUCCESS_CODE,
      data: { id: 2 },
      message: ''
    })
    expect(normalizeResponse(null)).toEqual({ code: RESULT_SUCCESS_CODE, data: null, message: '' })
    expect(normalizeResponse('纯字符串')).toEqual({
      code: RESULT_SUCCESS_CODE,
      data: '纯字符串',
      message: ''
    })
  })
})

describe('isSessionTimeoutResponse 会话过期判定', () => {
  const baseConfig = {} as InternalAxiosRequestConfig

  it('带 logStat=timeout 响应头判为过期', () => {
    expect(isSessionTimeoutResponse(makeResponse(baseConfig, '', { logStat: 'timeout' }))).toBe(true)
  })

  it('responseURL 被重定向到 /login 判为过期', () => {
    const response = makeResponse(baseConfig, '<html>login</html>', {}, { responseURL: 'http://localhost/login' })
    expect(isSessionTimeoutResponse(response)).toBe(true)
  })

  it('普通响应不判为过期', () => {
    expect(isSessionTimeoutResponse(makeResponse(baseConfig, { code: 0 }, {}, { responseURL: 'http://localhost/api/x' }))).toBe(false)
  })
})

describe('请求/响应拦截器', () => {
  const originalAdapter = http.defaults.adapter

  beforeEach(() => {
    clearSessionTimeoutHandler()
  })

  afterEach(() => {
    http.defaults.adapter = originalAdapter
    clearSessionTimeoutHandler()
    vi.restoreAllMocks()
  })

  it('请求头自动注入 X-Requested-With: XMLHttpRequest', async () => {
    let seen: InternalAxiosRequestConfig | undefined
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) => {
      seen = config
      return makeResponse(config, { code: 0, data: 'ok', message: '' })
    }) as AxiosAdapter

    await request({ url: '/api/x' })

    expect(seen).toBeDefined()
    const headers = seen?.headers as AxiosHeaders
    expect(headers.get(AJAX_HEADER)).toBe(AJAX_HEADER_VALUE)
  })

  it('成功响应解包 data 返回', async () => {
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 0, data: { list: [1], total: 1 }, message: '' })) as AxiosAdapter

    await expect(get<{ list: number[]; total: number }>('/api/models')).resolves.toEqual({
      list: [1],
      total: 1
    })
  })

  it('业务失败（code 非 0）抛出 ApiError', async () => {
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 7, data: null, message: '名称重复' })) as AxiosAdapter

    await expect(post('/api/x', {})).rejects.toMatchObject({ code: 7, message: '名称重复' })
  })

  it('旧 state=F 失败抛出 ApiError 并透传中文提示', async () => {
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { state: 'F', message: '启动流程失败' })) as AxiosAdapter

    await expect(put('/api/v1/flow/process-instances')).rejects.toMatchObject({
      code: BIZ_ERROR_CODE,
      message: '启动流程失败'
    })
  })

  it('logStat=timeout 触发会话过期回调并抛出 401 错误', async () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, '', { logStat: 'timeout' })) as AxiosAdapter

    await expect(del('/api/x')).rejects.toMatchObject({
      code: SESSION_TIMEOUT_CODE,
      message: SESSION_TIMEOUT_MESSAGE
    })
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('302→/login 同样触发会话过期回调', async () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, '<html>login</html>', {}, { responseURL: 'http://localhost/login' })) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toBeInstanceOf(ApiError)
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('网络超时映射为友好提示', async () => {
    http.defaults.adapter = (async () => {
      throw new AxiosError('timeout exceeded', 'ECONNABORTED')
    }) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toMatchObject({
      code: NETWORK_ERROR_CODE,
      message: REQUEST_TIMEOUT_MESSAGE
    })
  })

  it('普通网络异常映射为友好提示', async () => {
    http.defaults.adapter = (async () => {
      throw new AxiosError('Network Error', 'ERR_NETWORK')
    }) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toMatchObject({
      code: NETWORK_ERROR_CODE,
      message: NETWORK_ERROR_MESSAGE
    })
  })

  it('HTTP 500 响应体带中文 message 时透传给调用方', async () => {
    http.defaults.adapter = (async () => {
      const error = new AxiosError('Request failed with status code 500')
      error.response = {
        data: { state: 'error', message: '服务器内部错误' },
        status: 500,
        statusText: 'Internal Server Error',
        headers: {},
        config: {} as InternalAxiosRequestConfig
      }
      throw error
    }) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toMatchObject({ message: '服务器内部错误' })
  })

  it('HTTP 401 未登录响应触发会话过期回调并抛出 401 错误', async () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)
    http.defaults.adapter = (async () => {
      const error = new AxiosError('Request failed with status code 401')
      error.response = {
        data: { code: 1002, data: null, message: '未登录' },
        status: 401,
        statusText: 'Unauthorized',
        headers: {},
        config: {} as InternalAxiosRequestConfig
      }
      throw error
    }) as AxiosAdapter

    await expect(get('/api/admin/systems')).rejects.toMatchObject({
      code: SESSION_TIMEOUT_CODE,
      message: SESSION_TIMEOUT_MESSAGE
    })
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('HTTP 200 返回 code=1002 未登录同样触发跳转登录', async () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 1002, data: null, message: '未登录' })) as AxiosAdapter

    await expect(get('/api/admin/systems')).rejects.toMatchObject({
      code: SESSION_TIMEOUT_CODE,
      message: SESSION_TIMEOUT_MESSAGE
    })
    expect(handler).toHaveBeenCalledTimes(1)
  })
})

describe('T-10 请求层统一错误提示接线', () => {
  afterEach(() => {
    clearErrorNotifier()
  })

  it('业务失败（code 非 0）触发提示且仍抛出 ApiError', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 7, data: null, message: '名称重复' })) as AxiosAdapter

    await expect(post('/api/x', {})).rejects.toMatchObject({ code: 7, message: '名称重复' })
    expect(notifier).toHaveBeenCalledTimes(1)
    expect(notifier).toHaveBeenCalledWith({ code: 7, message: '名称重复' })
  })

  it('网络异常触发提示', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    http.defaults.adapter = (async () => {
      throw new AxiosError('Network Error', 'ERR_NETWORK')
    }) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toMatchObject({ code: NETWORK_ERROR_CODE })
    expect(notifier).toHaveBeenCalledTimes(1)
    expect(notifier).toHaveBeenCalledWith({ code: NETWORK_ERROR_CODE, message: NETWORK_ERROR_MESSAGE })
  })

  it('旧 state=F 失败同样触发提示', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { state: 'F', message: '启动流程失败' })) as AxiosAdapter

    await expect(put('/api/v1/flow/process-instances')).rejects.toMatchObject({ code: BIZ_ERROR_CODE })
    expect(notifier).toHaveBeenCalledTimes(1)
    expect(notifier).toHaveBeenCalledWith({ code: BIZ_ERROR_CODE, message: '启动流程失败' })
  })

  it('会话过期（401）不触发提示——已跳登录', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    setSessionTimeoutHandler(vi.fn())
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, '', { logStat: 'timeout' })) as AxiosAdapter

    await expect(del('/api/x')).rejects.toMatchObject({ code: SESSION_TIMEOUT_CODE })
    expect(notifier).not.toHaveBeenCalled()
  })

  it('成功响应不触发提示', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 0, data: 'ok', message: '' })) as AxiosAdapter

    await expect(get('/api/x')).resolves.toBe('ok')
    expect(notifier).not.toHaveBeenCalled()
  })

  it('未注入提示函数时错误仍正常抛出，不因提示缺失而吞错', async () => {
    clearErrorNotifier()
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, { code: 9, data: null, message: '参数错误' })) as AxiosAdapter

    await expect(request({ url: '/api/x' })).rejects.toMatchObject({ code: 9, message: '参数错误' })
  })
})

describe('原始响应通道 requestRaw', () => {
  afterEach(() => {
    clearErrorNotifier()
    clearSessionTimeoutHandler()
  })

  it('返回完整 AxiosResponse，不解包 data（保留 responseURL）', async () => {
    const notifier = vi.fn()
    setErrorNotifier(notifier)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(
        config,
        '<html>modeler</html>',
        {},
        { responseURL: 'http://localhost:5173/modeler?modelId=41' }
      )) as AxiosAdapter

    const response = await requestRaw({ method: 'POST', url: '/api/designer/models' })

    expect(response.data).toBe('<html>modeler</html>')
    expect(response.request).toEqual({ responseURL: 'http://localhost:5173/modeler?modelId=41' })
    expect(notifier).not.toHaveBeenCalled()
  })

  it('会话过期仍触发跳登录且不提示', async () => {
    const notifier = vi.fn()
    const handler = vi.fn()
    setErrorNotifier(notifier)
    setSessionTimeoutHandler(handler)
    http.defaults.adapter = (async (config: InternalAxiosRequestConfig) =>
      makeResponse(config, '', { logStat: 'timeout' })) as AxiosAdapter

    await expect(requestRaw({ method: 'POST', url: '/api/designer/models' })).rejects.toMatchObject({
      code: SESSION_TIMEOUT_CODE
    })
    expect(handler).toHaveBeenCalledTimes(1)
    expect(notifier).not.toHaveBeenCalled()
  })
})

describe('triggerSessionTimeout 统一会话过期入口', () => {
  afterEach(() => {
    clearSessionTimeoutHandler()
  })

  it('调用已注入的处理器，供 iframe 检测等非请求层场景复用', () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)

    triggerSessionTimeout()

    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('未注入处理器时静默忽略', () => {
    expect(() => triggerSessionTimeout()).not.toThrow()
  })
})
