import { describe, expect, it, vi } from 'vitest'
import type { SystemItem } from './types'

// mock T-07 请求层，仅验证 system.ts 正确委托调用，不重复测试 request 自身
vi.mock('@/utils/request', () => ({
  get: vi.fn()
}))

import { get } from '@/utils/request'
import { SYSTEMS_ENDPOINT, listSystems } from './system'

const mockedGet = vi.mocked(get)

describe('listSystems', () => {
  it('通过 GET 请求 /api/systems 并返回系统别数组', async () => {
    const data: SystemItem[] = [
      { id: '1', sysName: 'OA系统', sysCode: 'oa' },
      { id: '2', sysName: '财务系统', sysCode: 'fin' }
    ]
    mockedGet.mockResolvedValueOnce(data)

    const result = await listSystems()

    expect(mockedGet).toHaveBeenCalledTimes(1)
    expect(mockedGet).toHaveBeenCalledWith(SYSTEMS_ENDPOINT)
    expect(SYSTEMS_ENDPOINT).toBe('/api/systems')
    expect(result).toBe(data)
    expect(result).toHaveLength(2)
  })

  it('请求异常时向上抛出，由 store 层捕获记录', async () => {
    mockedGet.mockRejectedValueOnce(new Error('网络异常'))

    await expect(listSystems()).rejects.toThrow('网络异常')
  })

  it('后端返回空数组时原样透传', async () => {
    mockedGet.mockResolvedValueOnce([])
    const result = await listSystems()
    expect(result).toEqual([])
  })
})
