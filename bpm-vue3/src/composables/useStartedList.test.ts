import { beforeEach, describe, expect, it, vi } from 'vitest'

const listMyStarted = vi.fn()

vi.mock('@/api/task', () => ({
  listMyStarted: (...args: unknown[]) => listMyStarted(...args),
  pageListOf: (result: { data?: { list?: unknown[] } | null }) =>
    Array.isArray(result?.data?.list) ? result.data.list : []
}))

import {
  DEFAULT_STARTED_PAGE_NO,
  DEFAULT_STARTED_PAGE_SIZE,
  STARTED_LOAD_ERROR,
  formatStartedTime,
  isRunningStarted,
  startedStatusLabel,
  useStartedList
} from './useStartedList'

/** 构造成功响应：data 为 PageResult，count 已由适配层从 total 归一 */
const pageOk = (list: unknown[] = [], total = list.length) => ({
  ok: true,
  data: { list, total, pageNum: 1, pageSize: 10 },
  count: total,
  message: ''
})

const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('useStartedList 辅助函数', () => {
  it('状态文案与运行中判断', () => {
    expect(isRunningStarted({ runStat: '1' })).toBe(true)
    expect(isRunningStarted({ runStat: '0' })).toBe(false)
    expect(isRunningStarted(null)).toBe(false)
    expect(startedStatusLabel('1')).toBe('运行中')
    expect(startedStatusLabel('0')).toBe('已结束')
    expect(startedStatusLabel(null)).toBe('已结束')
  })

  it('时间截断到秒，空值显示 -', () => {
    expect(formatStartedTime('2026-12-18 09:23:54.97')).toBe('2026-12-18 09:23:54')
    expect(formatStartedTime('2026-12-18 09:23:54')).toBe('2026-12-18 09:23:54')
    expect(formatStartedTime(null)).toBe('-')
    expect(formatStartedTime('   ')).toBe('-')
  })
})

describe('useStartedList（U-11 我的发起列表）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('load 成功：传分页参数、映射字段、写入总数并清空错误', async () => {
    listMyStarted.mockResolvedValue(
      pageOk(
        [
          {
            procInstId: '25156',
            procName: '测试流程demo',
            busKey: 'TEST-RECALL',
            curNode: '已结束',
            currUser: 'ZHANGSAN',
            runStat: '0',
            startUser: 'ADMIN',
            startTime: '2026-12-18 09:33:10.059',
            endTime: '2026-12-18 09:33:31.673',
            modelId: '2503',
            count: null,
            extra: 'ignored'
          }
        ],
        5
      )
    )

    const s = useStartedList()
    await s.load()

    expect(listMyStarted).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
    expect(s.list.value).toEqual([
      {
        procInstId: '25156',
        systemName: null,
        procName: '测试流程demo',
        startUser: 'ADMIN',
        busKey: 'TEST-RECALL',
        submitUser: null,
        startTime: '2026-12-18 09:33:10.059',
        endTime: '2026-12-18 09:33:31.673',
        curNode: '已结束',
        currUser: 'ZHANGSAN',
        runStat: '0',
        modelId: '2503'
      }
    ])
    expect(s.total.value).toBe(5)
    expect(s.error.value).toBeNull()
    expect(s.loading.value).toBe(false)
  })

  it('null/字符串 null 字段归一为空，缺失实例号兜底空串', async () => {
    listMyStarted.mockResolvedValue(
      pageOk([{ procInstId: 'PI-1', procName: 'null', busKey: '  BX-1 ', systemName: '' }])
    )

    const s = useStartedList()
    await s.load()

    const row = s.list.value[0]
    expect(row.procName).toBeNull()
    expect(row.busKey).toBe('BX-1')
    expect(row.systemName).toBeNull()
    expect(row.curNode).toBeNull()
    expect(row.currUser).toBeNull()
    expect(row.runStat).toBeNull()
  })

  it('筛选：传 status 与去空格的 busKey；空筛选不传这两个字段；search 回到第一页', async () => {
    listMyStarted.mockResolvedValue(pageOk([]))
    const s = useStartedList()
    s.query.pageNo = 3
    s.query.status = '1'
    s.query.busKey = '  RECALL  '

    await s.search()

    expect(s.query.pageNo).toBe(DEFAULT_STARTED_PAGE_NO)
    expect(listMyStarted).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10, status: '1', busKey: 'RECALL' })

    listMyStarted.mockClear()
    s.query.status = ''
    s.query.busKey = '   '
    await s.load()
    expect(listMyStarted).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('业务失败：保留旧列表并写入中文错误', async () => {
    listMyStarted.mockResolvedValueOnce(pageOk([{ procInstId: 'PI-1' }]))
    const s = useStartedList()
    await s.load()

    listMyStarted.mockResolvedValueOnce(fail('查询失败：会话异常'))
    await s.load()

    expect(s.error.value).toBe('查询失败：会话异常')
    expect(s.list.value).toHaveLength(1)
    expect(s.loading.value).toBe(false)
  })

  it('业务失败且无文案时使用兜底错误；结果行非数组时回落空列表', async () => {
    const s = useStartedList()
    listMyStarted.mockResolvedValueOnce({ ok: true, data: null, count: 0, message: '' })
    await s.load()
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)

    listMyStarted.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    await s.load()
    expect(s.error.value).toBe(STARTED_LOAD_ERROR)
  })

  it('异常：取 Error.message；非 Error 使用兜底文案', async () => {
    const s = useStartedList()
    listMyStarted.mockRejectedValueOnce(new Error('网络异常，请稍后重试'))
    await s.load()
    expect(s.error.value).toBe('网络异常，请稍后重试')
    expect(s.loading.value).toBe(false)

    listMyStarted.mockRejectedValueOnce('boom')
    await s.load()
    expect(s.error.value).toBe(STARTED_LOAD_ERROR)
  })

  it('翻页/切换每页条数/重置：状态更新并触发加载', async () => {
    listMyStarted.mockResolvedValue(pageOk([], 25))
    const s = useStartedList()
    s.total.value = 25

    await s.setPage(2)
    expect(s.query.pageNo).toBe(2)
    expect(listMyStarted).toHaveBeenLastCalledWith({ pageNum: 2, pageSize: 10 })

    listMyStarted.mockClear()
    await s.setPage(2)
    expect(listMyStarted).not.toHaveBeenCalled()

    await s.setPageSize(20)
    expect(s.query.pageSize).toBe(20)
    expect(s.query.pageNo).toBe(DEFAULT_STARTED_PAGE_NO)
    expect(listMyStarted).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 20 })

    await s.setPageSize(20)
    expect(listMyStarted).toHaveBeenCalledTimes(1)

    s.query.status = '0'
    s.query.busKey = 'X'
    s.query.pageNo = 4
    listMyStarted.mockClear()
    await s.reset()
    expect(s.query.status).toBe('')
    expect(s.query.busKey).toBe('')
    expect(s.query.pageNo).toBe(1)
    expect(s.query.pageSize).toBe(DEFAULT_STARTED_PAGE_SIZE)
    expect(listMyStarted).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('pageCount 按总数/每页条数计算', () => {
    const s = useStartedList()
    s.query.pageSize = 10
    s.total.value = 21
    expect(s.pageCount.value).toBe(3)
  })

  it('过期响应被丢弃：后发请求先返回时只采用最新结果', async () => {
    let resolveFirst: (value: unknown) => void = () => {}
    let resolveSecond: (value: unknown) => void = () => {}
    listMyStarted
      .mockImplementationOnce(() => new Promise((resolve) => (resolveFirst = resolve)))
      .mockImplementationOnce(() => new Promise((resolve) => (resolveSecond = resolve)))

    const s = useStartedList()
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
