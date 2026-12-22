import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/legacy', () => ({
  LEGACY_OFFLINE_SUCCESS: '下线成功！',
  LEGACY_SUCCESS: 'success',
  joinModelIdAndName: vi.fn(),
  offlineModel: vi.fn()
}))

import { LEGACY_OFFLINE_SUCCESS, joinModelIdAndName, offlineModel } from '@/api/legacy'
import { RUNNING_OFFLINE_ERROR, UNDEPLOYED_OFFLINE_ERROR, useModelOffline } from './useModelOffline'

const mockedOffline = vi.mocked(offlineModel)
const mockedJoin = vi.mocked(joinModelIdAndName)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '1',
    instCount: '0',
    instId: null,
    defId: 'demo:1:1',
    ...overrides
  }
}

describe('useModelOffline', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedJoin.mockImplementation((id, name) => `${id}:${name}`)
    mockedOffline.mockResolvedValue(LEGACY_OFFLINE_SUCCESS)
  })

  it('未部署流程本地拦截，不下发下线请求', async () => {
    const s = useModelOffline()

    await expect(s.offline(makeRow({ depStatus: '0' }))).rejects.toThrow(UNDEPLOYED_OFFLINE_ERROR)

    expect(mockedOffline).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('有运行中实例的流程本地拦截，不下发下线请求', async () => {
    const s = useModelOffline()

    await expect(s.offline(makeRow({ instCount: '2' }))).rejects.toThrow(RUNNING_OFFLINE_ERROR)

    expect(mockedOffline).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('instCount 为 null 或非数字时不误拦截，交给后端兜底', async () => {
    const s = useModelOffline()

    await expect(s.offline(makeRow({ instCount: null }))).resolves.toBe('下线成功！')
    await expect(s.offline(makeRow({ instCount: 'N/A' }))).resolves.toBe('下线成功！')

    expect(mockedOffline).toHaveBeenCalledTimes(2)
  })

  it('已部署且无实例：冒号参数拼接后调 offlineModel 并返回成功文案', async () => {
    const s = useModelOffline()

    const result = await s.offline(makeRow())

    expect(mockedJoin).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedOffline).toHaveBeenCalledWith('41:报销流程')
    expect(result).toBe('下线成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('后端返回中文错误时原样抛出', async () => {
    mockedOffline.mockResolvedValueOnce('该流程已在下线状态，请刷新浏览器！')
    const s = useModelOffline()

    await expect(s.offline(makeRow())).rejects.toThrow('该流程已在下线状态，请刷新浏览器！')

    expect(s.submitting.value).toBe(false)
  })

  it('后端返回空串时用兜底文案，不静默成功', async () => {
    mockedOffline.mockResolvedValueOnce('')
    const s = useModelOffline()

    await expect(s.offline(makeRow())).rejects.toThrow('下线失败')
  })

  it('请求层抛错时向上抛出并复位 submitting', async () => {
    mockedOffline.mockRejectedValueOnce(new Error('网络异常'))
    const s = useModelOffline()

    await expect(s.offline(makeRow())).rejects.toThrow('网络异常')

    expect(s.submitting.value).toBe(false)
  })
})
