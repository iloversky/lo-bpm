import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ProcInstDetail, ProcInstItem } from '@/api/types'

vi.mock('@/api/procInst', () => ({
  getProcInstInfo: vi.fn()
}))

import { getProcInstInfo } from '@/api/procInst'
import {
  buildProcInstDetailView,
  formatProcInstTime,
  resolveProcInstStatus,
  useProcInstDetail
} from './useProcInstDetail'

const mockedGetProcInstInfo = vi.mocked(getProcInstInfo)

const ROW: ProcInstItem = {
  procInstId: '5032',
  systemName: '演示',
  procName: '测试流程',
  startUser: 'admin',
  busKey: '20261127001',
  submitUser: 'admin',
  startTime: '2026-11-27 20:27:43.295',
  endTime: null,
  curNode: '审批',
  runStat: '1',
  modelId: '2503'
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

describe('流程实例详情纯函数', () => {
  it('formatProcInstTime 截断到秒，空值显示 -', () => {
    expect(formatProcInstTime('2026-11-27 20:27:43.295')).toBe('2026-11-27 20:27:43')
    expect(formatProcInstTime('2026-11-29 10:01:22')).toBe('2026-11-29 10:01:22')
    expect(formatProcInstTime(null)).toBe('-')
    expect(formatProcInstTime('   ')).toBe('-')
  })

  it('resolveProcInstStatus 优先用 runStat，缺省按 endTime 推断', () => {
    expect(resolveProcInstStatus('1', null)).toBe('1')
    expect(resolveProcInstStatus('0', null)).toBe('0')
    expect(resolveProcInstStatus(null, null)).toBe('1')
    expect(resolveProcInstStatus(null, '2026-11-29 10:01:22')).toBe('0')
    expect(resolveProcInstStatus('', '')).toBe('1')
  })

  it('buildProcInstDetailView 详情优先、缺失回退列表行，状态由 endTime 推断', () => {
    const view = buildProcInstDetailView(ROW, {
      procInstId: '5032',
      startUser: 'admin',
      busKey: '20261127001',
      submitUser: 'admin',
      startTime: '2026-11-27 20:27:43',
      endTime: '2026-11-29 10:01:22',
      curNode: '已结束',
      runStat: null
    })

    expect(view).toEqual({
      procInstId: '5032',
      systemName: '演示',
      procName: '测试流程',
      busKey: '20261127001',
      curNode: '已结束',
      status: '已结束',
      submitUser: 'admin',
      startUser: 'admin',
      startTime: '2026-11-27 20:27:43',
      endTime: '2026-11-29 10:01:22'
    })
  })

  it('buildProcInstDetailView 缺失字段统一显示 -', () => {
    const view = buildProcInstDetailView(
      {
        ...ROW,
        systemName: null,
        procName: null,
        busKey: null,
        curNode: null,
        submitUser: null,
        startUser: null,
        startTime: null,
        endTime: null,
        runStat: '1'
      },
      DETAIL
    )

    expect(view.systemName).toBe('-')
    expect(view.procName).toBe('-')
    expect(view.startUser).toBe('admin')
    expect(view.busKey).toBe('20261127001')
    expect(view.startTime).toBe('2026-11-27 20:27:43')
    expect(view.endTime).toBe('-')
    expect(view.status).toBe('运行中')
  })
})

describe('useProcInstDetail', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedGetProcInstInfo.mockResolvedValue(DETAIL)
  })

  it('open 调详情接口并写入详情，visible/loading 状态正确', async () => {
    const s = useProcInstDetail()

    await s.open(ROW)

    expect(mockedGetProcInstInfo).toHaveBeenCalledWith('5032')
    expect(s.visible.value).toBe(true)
    expect(s.loading.value).toBe(false)
    expect(s.target.value).toEqual(ROW)
    expect(s.detail.value).toEqual(DETAIL)
    expect(s.error.value).toBeNull()
  })

  it('procInstId 为空时抛错，不发请求也不打开弹层', async () => {
    const s = useProcInstDetail()

    await expect(s.open({ ...ROW, procInstId: '  ' })).rejects.toThrow(
      '流程实例号缺失，无法查看详情'
    )

    expect(mockedGetProcInstInfo).not.toHaveBeenCalled()
    expect(s.visible.value).toBe(false)
  })

  it('接口失败时抛错、关闭弹层并记录 error', async () => {
    mockedGetProcInstInfo.mockRejectedValueOnce(new Error('Process Instance 999 Not Exist'))
    const s = useProcInstDetail()

    await expect(s.open(ROW)).rejects.toThrow('Process Instance 999 Not Exist')

    expect(s.visible.value).toBe(false)
    expect(s.loading.value).toBe(false)
    expect(s.error.value).toBe('Process Instance 999 Not Exist')
  })

  it('接口成功但 data 为空时抛兜底错误', async () => {
    mockedGetProcInstInfo.mockResolvedValueOnce(null as unknown as ProcInstDetail)
    const s = useProcInstDetail()

    await expect(s.open(ROW)).rejects.toThrow('未获取到流程实例详情')
    expect(s.visible.value).toBe(false)
  })

  it('close 关闭弹层并复位 loading/error', async () => {
    const s = useProcInstDetail()
    await s.open(ROW)

    s.close()

    expect(s.visible.value).toBe(false)
    expect(s.loading.value).toBe(false)
    expect(s.error.value).toBeNull()
  })
})
