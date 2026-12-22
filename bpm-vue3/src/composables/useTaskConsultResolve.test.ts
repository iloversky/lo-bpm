import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/task', () => ({
  consultResolve: vi.fn()
}))

import { consultResolve } from '@/api/task'
import {
  canResolveDelegation,
  useTaskConsultResolve
} from './useTaskConsultResolve'

const mockedResolve = vi.mocked(consultResolve)

describe('canResolveDelegation', () => {
  it('仅被委派 PENDING 且原处理人非当前人时显示', () => {
    expect(canResolveDelegation({ delegationState: 'PENDING', owner: 'OWNER', assignee: 'B' }, 'B')).toBe(true)
    expect(canResolveDelegation({ delegationState: 'PENDING', owner: 'OWNER', assignee: 'OWNER' }, 'OWNER')).toBe(false)
    expect(canResolveDelegation({ delegationState: 'RESOLVED', owner: 'OWNER', assignee: 'B' }, 'B')).toBe(false)
    expect(canResolveDelegation({ delegationState: null, owner: 'OWNER', assignee: 'B' }, 'B')).toBe(false)
    expect(canResolveDelegation({ delegationState: 'PENDING', owner: '', assignee: 'B' }, 'B')).toBe(false)
  })
})

describe('useTaskConsultResolve', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('意见必填且不发请求', async () => {
    const s = useTaskConsultResolve()
    const ok = await s.resolve({ taskId: 'T1' }, '  ')
    expect(ok).toBe(false)
    expect(s.resolveError.value).toContain('委派意见')
    expect(mockedResolve).not.toHaveBeenCalled()
  })

  it('提交意见成功后成功并复位状态', async () => {
    mockedResolve.mockResolvedValueOnce({ ok: true } as never)
    const s = useTaskConsultResolve()
    const ok = await s.resolve({ taskId: 'T1' }, '已核实')
    expect(ok).toBe(true)
    expect(mockedResolve).toHaveBeenCalledWith({ taskId: 'T1', variables: { comment: '已核实' } })
    expect(s.resolving.value).toBe(false)
    expect(s.resolveError.value).toBeNull()
  })

  it('后端返回失败时写入中文错误', async () => {
    mockedResolve.mockResolvedValueOnce({ ok: false, message: '无权处理' } as never)
    const s = useTaskConsultResolve()
    expect(await s.resolve({ taskId: 'T1' }, '同意')).toBe(false)
    expect(s.resolveError.value).toBe('无权处理')
  })

  it('网络异常用兜底文案', async () => {
    mockedResolve.mockRejectedValueOnce(new Error('网络异常'))
    const s = useTaskConsultResolve()
    expect(await s.resolve({ taskId: 'T1' }, '同意')).toBe(false)
    expect(s.resolveError.value).toBe('网络异常')
  })
})

