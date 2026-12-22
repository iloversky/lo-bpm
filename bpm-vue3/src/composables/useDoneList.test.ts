import { beforeEach, describe, expect, it, vi } from 'vitest'

const listMyApproved = vi.fn()

vi.mock('@/api/task', () => ({
  listMyApproved: (...args: unknown[]) => listMyApproved(...args),
  pageListOf: (result: { data?: { list?: unknown[] } | null }) =>
    Array.isArray(result?.data?.list) ? result.data.list : []
}))

import {
  DEFAULT_DONE_PAGE_SIZE,
  DONE_LOAD_ERROR,
  DONE_STATUS_OPTIONS,
  doneStatusLabel,
  formatDoneTime,
  isRunningDone,
  useDoneList
} from './useDoneList'

/** 构造成功响应：data 为 PageResult，count 已由适配层从 total 归一 */
const pageOk = (list: unknown[] = [], total = list.length) => ({
  ok: true,
  data: { list, total, pageNum: 1, pageSize: 10 },
  count: total,
  message: ''
})

const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('useDoneList 辅助函数', () => {
  it('状态选项与运行中判断（endTime 为空即运行中）', () => {
    expect(DONE_STATUS_OPTIONS.map((o) => o.value)).toEqual(['', '1', '0'])
    expect(isRunningDone({ endTime: null })).toBe(true)
    expect(isRunningDone({ endTime: '2026-12-18 10:00:00' })).toBe(false)
    expect(isRunningDone(null)).toBe(true)
    expect(doneStatusLabel({ endTime: null })).toBe('运行中')
    expect(doneStatusLabel({ endTime: 'x' })).toBe('已结束')
  })

  it('时间截断到秒，空值显示 -', () => {
    expect(formatDoneTime('2026-12-18 09:23:54.97')).toBe('2026-12-18 09:23:54')
    expect(formatDoneTime(null)).toBe('-')
  })
})

describe('useDoneList（U-09 我的已办列表）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('load 成功：传分页参数、映射字段、写入总数并清空错误', async () => {
    listMyApproved.mockResolvedValue(
      pageOk(
        [
          {
            procInstId: '30094',
            procDefId: 'PROC_DEMO:1:10011',
            busKey: 'TEST-ENDNODE',
            currNodeId: null,
            currNodeName: '已结束',
            currUser: null,
            startUser: 'ADMIN',
            submitUser: 'ADMIN',
            createTime: '2026-12-18 11:09:35.4',
            startTime: '2026-12-18 11:09:35.4',
            endTime: '2026-12-18 11:09:54.136',
            extra: 'ignored'
          }
        ],
        11
      )
    )

    const s = useDoneList()
    await s.load()

    expect(listMyApproved).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
    expect(s.list.value).toEqual([
      {
        procInstId: '30094',
        procDefId: 'PROC_DEMO:1:10011',
        busKey: 'TEST-ENDNODE',
        currNodeId: null,
        currNodeName: '已结束',
        currUser: null,
        startUser: 'ADMIN',
        submitUser: 'ADMIN',
        createTime: '2026-12-18 11:09:35.4',
        startTime: '2026-12-18 11:09:35.4',
        endTime: '2026-12-18 11:09:54.136'
      }
    ])
    expect(s.total.value).toBe(11)
    expect(s.error.value).toBeNull()
    expect(s.loading.value).toBe(false)
  })

  it('null/字符串 null 字段归一为空，缺失实例号兜底空串', async () => {
    listMyApproved.mockResolvedValue(
      pageOk([{ procInstId: '', busKey: 'null', currNodeName: 'null', extra: '' }])
    )

    const s = useDoneList()
    await s.load()

    expect(s.list.value[0].procInstId).toBe('')
    expect(s.list.value[0].busKey).toBeNull()
    expect(s.list.value[0].currNodeName).toBeNull()
  })

  it('筛选：传 status 与去空格的 busKey；search 回到第一页', async () => {
    listMyApproved.mockResolvedValue(pageOk([]))
    const s = useDoneList()
    s.query.pageNo = 3
    s.query.status = '1'
    s.query.busKey = '  BX-001  '

    await s.search()

    expect(s.query.pageNo).toBe(1)
    expect(listMyApproved).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10, status: '1', busKey: 'BX-001' })

    listMyApproved.mockClear()
    s.query.status = ''
    s.query.busKey = '   '
    await s.load()
    expect(listMyApproved).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('业务失败：保留旧列表并写入中文错误', async () => {
    listMyApproved.mockResolvedValueOnce(pageOk([{ procInstId: '30094' }]))
    const s = useDoneList()
    await s.load()

    listMyApproved.mockResolvedValueOnce(fail('查询失败：会话异常'))
    await s.load()

    expect(s.error.value).toBe('查询失败：会话异常')
    expect(s.list.value).toHaveLength(1)
    expect(s.loading.value).toBe(false)
  })

  it('业务失败且无文案使用兜底；结果行非数组回落空列表', async () => {
    const s = useDoneList()
    listMyApproved.mockResolvedValueOnce({ ok: true, data: null, count: 0, message: '' })
    await s.load()
    expect(s.list.value).toEqual([])

    listMyApproved.mockResolvedValueOnce(fail(''))
    await s.load()
    expect(s.error.value).toBe(DONE_LOAD_ERROR)
  })

  it('异常：Error.message 与非 Error 兜底', async () => {
    const s = useDoneList()
    listMyApproved.mockRejectedValueOnce(new Error('网络异常'))
    await s.load()
    expect(s.error.value).toBe('网络异常')

    listMyApproved.mockRejectedValueOnce('boom')
    await s.load()
    expect(s.error.value).toBe(DONE_LOAD_ERROR)
  })

  it('翻页/切换每页条数/重置：状态更新并触发加载', async () => {
    listMyApproved.mockResolvedValue(pageOk([], 25))
    const s = useDoneList()

    await s.setPage(2)
    expect(s.query.pageNo).toBe(2)
    expect(listMyApproved).toHaveBeenLastCalledWith({ pageNum: 2, pageSize: 10 })

    listMyApproved.mockClear()
    await s.setPage(2)
    expect(listMyApproved).not.toHaveBeenCalled()

    await s.setPageSize(20)
    expect(s.query.pageSize).toBe(20)
    expect(s.query.pageNo).toBe(1)
    expect(listMyApproved).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 20 })

    s.query.status = '0'
    s.query.busKey = 'X'
    s.query.pageNo = 4
    listMyApproved.mockClear()
    await s.reset()
    expect(s.query.status).toBe('')
    expect(s.query.busKey).toBe('')
    expect(s.query.pageNo).toBe(1)
    expect(s.query.pageSize).toBe(DEFAULT_DONE_PAGE_SIZE)
    expect(listMyApproved).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('pageCount 按总数/每页条数计算', () => {
    const s = useDoneList()
    s.total.value = 21
    expect(s.pageCount.value).toBe(3)
  })

  it('过期响应被丢弃：后发请求先返回时只采用最新结果', async () => {
    let resolveFirst: (value: unknown) => void = () => {}
    let resolveSecond: (value: unknown) => void = () => {}
    listMyApproved
      .mockImplementationOnce(() => new Promise((resolve) => (resolveFirst = resolve)))
      .mockImplementationOnce(() => new Promise((resolve) => (resolveSecond = resolve)))

    const s = useDoneList()
    const first = s.load()
    const second = s.load()

    resolveSecond(pageOk([{ procInstId: 'NEW' }], 1))
    await second
    resolveFirst(pageOk([{ procInstId: 'OLD' }], 1))
    await first

    expect(s.list.value.map((row) => row.procInstId)).toEqual(['NEW'])
    expect(s.loading.value).toBe(false)
  })
})
