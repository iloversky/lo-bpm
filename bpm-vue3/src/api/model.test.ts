import { describe, expect, it, vi } from 'vitest'
import type { ModelItem, PageResult } from './types'

// mock T-07 请求层，仅验证 model.ts 正确委托调用，不重复测试 request 自身
vi.mock('@/utils/request', () => ({
  get: vi.fn()
}))

import { get } from '@/utils/request'
import { MODELS_ENDPOINT, listModels } from './model'

const mockedGet = vi.mocked(get)

const PAGE: PageResult<ModelItem> = {
  list: [
    {
      modelId: 1,
      systemId: 4,
      systemName: '演示',
      modelName: '报销流程',
      creUserName: 'ADMIN',
      creTime: '2026-12-15 10:00:00',
      depStatus: '1',
      instCount: '2',
      instId: null,
      defId: 'demo:1:1'
    }
  ],
  total: 1,
  pageNum: 1,
  pageSize: 10
}

describe('listModels', () => {
  it('通过 GET 请求 /api/models 并透传筛选与分页参数', async () => {
    mockedGet.mockResolvedValueOnce(PAGE)

    const result = await listModels({ systemId: '4', modelName: '报销', deployStatus: '1', pageNum: 2, pageSize: 5 })

    expect(mockedGet).toHaveBeenCalledTimes(1)
    expect(mockedGet).toHaveBeenCalledWith(MODELS_ENDPOINT, {
      systemId: '4',
      modelName: '报销',
      deployStatus: '1',
      pageNum: 2,
      pageSize: 5
    })
    expect(MODELS_ENDPOINT).toBe('/api/models')
    expect(result).toBe(PAGE)
  })

  it('无参数调用时传空对象，由后端使用默认分页', async () => {
    mockedGet.mockResolvedValueOnce(PAGE)

    await listModels()

    expect(mockedGet).toHaveBeenCalledWith(MODELS_ENDPOINT, {})
  })

  it('请求异常时向上抛出，由 composable 层捕获', async () => {
    mockedGet.mockRejectedValueOnce(new Error('网络异常'))

    await expect(listModels({ modelName: 'x' })).rejects.toThrow('网络异常')
  })
})
