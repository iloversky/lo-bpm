import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/legacy', () => ({
  LEGACY_DELETE_SUCCESS: '删除成功！',
  LEGACY_SUCCESS: 'success',
  checkModelStat: vi.fn(),
  deleteModel: vi.fn(),
  joinModelIdAndName: vi.fn()
}))

import {
  LEGACY_DELETE_SUCCESS,
  LEGACY_SUCCESS,
  checkModelStat,
  deleteModel,
  joinModelIdAndName
} from '@/api/legacy'
import { DEPLOYED_DELETE_ERROR, useModelDelete } from './useModelDelete'

const mockedCheckStat = vi.mocked(checkModelStat)
const mockedDelete = vi.mocked(deleteModel)
const mockedJoin = vi.mocked(joinModelIdAndName)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '0',
    instCount: '0',
    instId: null,
    defId: null,
    ...overrides
  }
}

describe('useModelDelete', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedJoin.mockImplementation((id, name) => `${id}:${name}`)
    mockedCheckStat.mockResolvedValue(LEGACY_SUCCESS)
    mockedDelete.mockResolvedValue(LEGACY_DELETE_SUCCESS)
  })

  it('已部署流程本地拦截，不调状态/删除接口', async () => {
    const s = useModelDelete()

    await expect(s.remove(makeRow({ depStatus: '1' }))).rejects.toThrow(DEPLOYED_DELETE_ERROR)

    expect(mockedCheckStat).not.toHaveBeenCalled()
    expect(mockedDelete).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('完整流程：checkModelStat(true,true) → deleteModel → 返回成功文案', async () => {
    const s = useModelDelete()

    const result = await s.remove(makeRow())

    expect(mockedJoin).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedCheckStat).toHaveBeenCalledWith('41:报销流程', true, true)
    expect(mockedDelete).toHaveBeenCalledWith('41:报销流程')
    expect(result).toBe('删除成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('状态校验失败时不调用删除接口', async () => {
    mockedCheckStat.mockResolvedValueOnce('该流程不存在，操作失败！')
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('该流程不存在，操作失败！')

    expect(mockedDelete).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('状态校验返回空串时用兜底文案', async () => {
    mockedCheckStat.mockResolvedValueOnce('')
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('流程状态校验失败')

    expect(mockedDelete).not.toHaveBeenCalled()
  })

  it('删除接口返回中文错误时原样抛出', async () => {
    mockedDelete.mockResolvedValueOnce('流程已被部署，不能删除！')
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('流程已被部署，不能删除！')

    expect(s.submitting.value).toBe(false)
  })

  it('删除接口返回空串时用兜底文案，不静默成功', async () => {
    mockedDelete.mockResolvedValueOnce('')
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('删除失败')
  })

  it('请求层抛错时向上抛出并复位 submitting', async () => {
    mockedDelete.mockRejectedValueOnce(new Error('网络异常'))
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('网络异常')

    expect(s.submitting.value).toBe(false)
  })
})
