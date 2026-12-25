import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/designer', () => ({
  getDesignerModelStat: vi.fn(),
  deleteDesignerModel: vi.fn()
}))

import { deleteDesignerModel, getDesignerModelStat } from '@/api/designer'
import { DEPLOYED_DELETE_ERROR, useModelDelete } from './useModelDelete'

const mockedStat = vi.mocked(getDesignerModelStat)
const mockedDelete = vi.mocked(deleteDesignerModel)

function makeStat(overrides: Partial<Awaited<ReturnType<typeof getDesignerModelStat>>> = {}) {
  return {
    modelId: 41,
    deployed: false,
    runningTaskCount: 0,
    editable: true,
    offlineable: false,
    deletable: true,
    ...overrides
  }
}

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
    mockedStat.mockResolvedValue(makeStat())
    mockedDelete.mockResolvedValue(undefined)
  })

  it('已部署流程本地拦截，不调状态/删除接口', async () => {
    const s = useModelDelete()

    await expect(s.remove(makeRow({ depStatus: '1' }))).rejects.toThrow(DEPLOYED_DELETE_ERROR)

    expect(mockedStat).not.toHaveBeenCalled()
    expect(mockedDelete).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('完整流程：stat → delete → 返回成功文案', async () => {
    const s = useModelDelete()

    const result = await s.remove(makeRow())

    expect(mockedStat).toHaveBeenCalledWith(41)
    expect(mockedDelete).toHaveBeenCalledWith(41)
    expect(result).toBe('删除成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('服务端复核发现已部署时不调用删除接口', async () => {
    mockedStat.mockResolvedValueOnce(makeStat({ deployed: true, deletable: false }))
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow(DEPLOYED_DELETE_ERROR)

    expect(mockedDelete).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('删除接口抛业务错误时原样上抛', async () => {
    mockedDelete.mockRejectedValueOnce(new Error('流程已被部署，不能删除！'))
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('流程已被部署，不能删除！')

    expect(s.submitting.value).toBe(false)
  })

  it('请求层抛错时向上抛出并复位 submitting', async () => {
    mockedStat.mockRejectedValueOnce(new Error('网络异常'))
    const s = useModelDelete()

    await expect(s.remove(makeRow())).rejects.toThrow('网络异常')

    expect(s.submitting.value).toBe(false)
  })
})