import { describe, expect, it, vi } from 'vitest'
import type { PageResult, ProcInstDetail, ProcInstItem } from './types'

// mock T-07 请求层，仅验证 procInst.ts 正确委托调用
vi.mock('@/utils/request', () => ({
  get: vi.fn()
}))

import { get } from '@/utils/request'
import {
  PROC_INST_INFO_ENDPOINT,
  PROC_INSTS_ENDPOINT,
  getProcInstInfo,
  listProcInsts
} from './procInst'

const mockedGet = vi.mocked(get)

const INST: ProcInstItem = {
  procInstId: '5032',
  systemName: '演示',
  procName: '测试流程',
  startUser: 'admin',
  busKey: '20261127001',
  submitUser: 'admin',
  startTime: '2026-11-27 20:27:43',
  endTime: null,
  curNode: '审批',
  runStat: '1',
  modelId: '2503'
}

const PAGE: PageResult<ProcInstItem> = {
  list: [INST],
  total: 1,
  pageNum: 1,
  pageSize: 10
}

const DETAIL: ProcInstDetail = {
  procInstId: '5032',
  startUser: 'admin',
  busKey: '20261127001',
  submitUser: 'admin',
  startTime: '2026-11-27 20:27:43',
  endTime: null,
  curNode: '审批',
  curNodeId: 'sid-1',
  procDefId: 'PROC_DEMO:1:5004'
}

describe('listProcInsts', () => {
  it('通过 GET 请求 /api/proc-insts 并透传筛选与分页参数', async () => {
    mockedGet.mockResolvedValueOnce(PAGE)

    const params = {
      systemId: '4',
      procName: '报销',
      busKey: '2026',
      submitter: 'admin',
      status: '1',
      pageNum: 2,
      pageSize: 20
    }
    const result = await listProcInsts(params)

    expect(mockedGet).toHaveBeenCalledTimes(1)
    expect(mockedGet).toHaveBeenCalledWith(PROC_INSTS_ENDPOINT, params)
    expect(PROC_INSTS_ENDPOINT).toBe('/api/proc-insts')
    expect(result).toBe(PAGE)
  })

  it('无参数调用时传空对象，由后端使用默认分页', async () => {
    mockedGet.mockResolvedValueOnce(PAGE)

    await listProcInsts()

    expect(mockedGet).toHaveBeenCalledWith('/api/proc-insts', {})
  })

  it('请求异常时向上抛出，由 composable 层捕获', async () => {
    mockedGet.mockRejectedValueOnce(new Error('网络异常'))

    await expect(listProcInsts({ procName: 'x' })).rejects.toThrow('网络异常')
  })
})

describe('getProcInstInfo', () => {
  it('通过 GET 请求 /restOperate/procInstInfo 并传 procInstId', async () => {
    mockedGet.mockResolvedValueOnce(DETAIL)

    const result = await getProcInstInfo('5032')

    expect(mockedGet).toHaveBeenCalledWith(PROC_INST_INFO_ENDPOINT, { procInstId: '5032' })
    expect(PROC_INST_INFO_ENDPOINT).toBe('/restOperate/procInstInfo')
    expect(result).toBe(DETAIL)
  })

  it('详情接口异常时向上抛出', async () => {
    mockedGet.mockRejectedValueOnce(new Error('Process Instance 999 Not Exist'))

    await expect(getProcInstInfo('999')).rejects.toThrow('Process Instance 999 Not Exist')
  })
})
