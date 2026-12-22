import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { StartedItem } from '@/api/types'

const terminateStarted = vi.fn()

vi.mock('@/api/task', () => ({
  terminateStarted: (...args: unknown[]) => terminateStarted(...args)
}))

import {
  DEFAULT_TERMINATE_ERROR,
  TERMINATE_REASON_REQUIRED,
  useStartedTerminate
} from './useStartedTerminate'

const ok = (data: unknown = true) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

const row: StartedItem = { procInstId: '27501', runStat: '1', startUser: 'ADMIN' }

describe('useStartedTerminate（U-13 终止流程）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('成功：调 terminateStarted(procInstId, 去空格的 reason)，返回 true', async () => {
    terminateStarted.mockResolvedValue(ok())
    const s = useStartedTerminate()

    const result = await s.terminate(row, '  不再需要  ')

    expect(result).toBe(true)
    expect(terminateStarted).toHaveBeenCalledWith('27501', '不再需要')
    expect(s.terminateError.value).toBeNull()
    expect(s.terminating.value).toBe(false)
  })

  it('本地校验：缺实例号/原因为空时不发请求', async () => {
    const s = useStartedTerminate()

    expect(await s.terminate({ ...row, procInstId: '  ' }, '原因')).toBe(false)
    expect(s.terminateError.value).toBe('缺少流程实例号，无法终止')

    expect(await s.terminate(row, '   ')).toBe(false)
    expect(s.terminateError.value).toBe(TERMINATE_REASON_REQUIRED)
    expect(terminateStarted).not.toHaveBeenCalled()
  })

  it('业务失败：透传中文错误；无文案时用兜底', async () => {
    const s = useStartedTerminate()
    terminateStarted.mockResolvedValueOnce(fail('仅发起人可以终止该流程'))
    expect(await s.terminate(row, '原因')).toBe(false)
    expect(s.terminateError.value).toBe('仅发起人可以终止该流程')

    terminateStarted.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    await s.terminate(row, '原因')
    expect(s.terminateError.value).toBe(DEFAULT_TERMINATE_ERROR)
  })

  it('异常：取 Error.message，非 Error 用兜底', async () => {
    const s = useStartedTerminate()
    terminateStarted.mockRejectedValueOnce(new Error('网络异常，请稍后重试'))
    await s.terminate(row, '原因')
    expect(s.terminateError.value).toBe('网络异常，请稍后重试')

    terminateStarted.mockRejectedValueOnce('boom')
    await s.terminate(row, '原因')
    expect(s.terminateError.value).toBe(DEFAULT_TERMINATE_ERROR)
  })

  it('重复点击：terminating 为 true 时直接返回 false，不重复请求', async () => {
    let resolve: (value: unknown) => void = () => {}
    terminateStarted.mockImplementationOnce(() => new Promise((r) => (resolve = r)))
    const s = useStartedTerminate()
    const first = s.terminate(row, '原因')
    expect(s.terminating.value).toBe(true)
    expect(await s.terminate(row, '原因')).toBe(false)
    expect(terminateStarted).toHaveBeenCalledTimes(1)

    resolve(ok())
    expect(await first).toBe(true)
    expect(s.terminating.value).toBe(false)
  })

  it('reset 清空错误与状态', async () => {
    const s = useStartedTerminate()
    terminateStarted.mockResolvedValueOnce(fail('流程已结束，无法终止'))
    await s.terminate(row, '原因')
    expect(s.terminateError.value).toBe('流程已结束，无法终止')

    s.reset()
    expect(s.terminateError.value).toBeNull()
    expect(s.terminating.value).toBe(false)
  })
})
