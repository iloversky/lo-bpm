import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { PageResult, ProcInstItem } from '@/api/types'

// mock API 层，仅验证 composable 的筛选组装/分页/状态逻辑
vi.mock('@/api/procInst', () => ({
  listProcInsts: vi.fn()
}))

import { listProcInsts } from '@/api/procInst'
import {
  DEFAULT_PROC_INST_PAGE_NUM,
  DEFAULT_PROC_INST_PAGE_SIZE,
  useProcInstList
} from './useProcInstList'

const mockedListProcInsts = vi.mocked(listProcInsts)

const ITEM: ProcInstItem = {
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
  list: [ITEM],
  total: 23,
  pageNum: 1,
  pageSize: 10
}

function pageOf(
  list: ProcInstItem[],
  total: number,
  pageNum: number,
  pageSize: number
): PageResult<ProcInstItem> {
  return { list, total, pageNum, pageSize }
}

describe('useProcInstList', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedListProcInsts.mockResolvedValue(PAGE)
  })

  it('初始状态为默认分页、空列表、空筛选', () => {
    const s = useProcInstList()
    expect(s.query.pageNum).toBe(DEFAULT_PROC_INST_PAGE_NUM)
    expect(s.query.pageSize).toBe(DEFAULT_PROC_INST_PAGE_SIZE)
    expect(s.query.systemId).toBe('')
    expect(s.query.procName).toBe('')
    expect(s.query.busKey).toBe('')
    expect(s.query.submitter).toBe('')
    expect(s.query.status).toBe('')
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)
    expect(s.loading.value).toBe(false)
  })

  it('load 只传非空筛选条件并写入列表与总数', async () => {
    const s = useProcInstList()
    s.query.systemId = '4'
    s.query.procName = '  报销  '
    s.query.busKey = ' 2026 '
    s.query.submitter = ' admin '
    s.query.status = '1'

    await s.load()

    expect(mockedListProcInsts).toHaveBeenCalledWith({
      systemId: '4',
      procName: '报销',
      busKey: '2026',
      submitter: 'admin',
      status: '1',
      pageNum: 1,
      pageSize: 10
    })
    expect(s.list.value).toEqual([ITEM])
    expect(s.total.value).toBe(23)
    expect(s.loading.value).toBe(false)
  })

  it('空筛选值不下发，仅空白的文本视为未筛选', async () => {
    const s = useProcInstList()
    s.query.procName = '   '
    s.query.busKey = ' '
    s.query.submitter = '  '

    await s.load()

    expect(mockedListProcInsts).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('search 回到第一页再加载', async () => {
    const s = useProcInstList()
    await s.setPage(3)
    expect(s.query.pageNum).toBe(3)

    await s.search()

    expect(s.query.pageNum).toBe(1)
    expect(mockedListProcInsts).toHaveBeenLastCalledWith(expect.objectContaining({ pageNum: 1 }))
  })

  it('reset 清空筛选并恢复默认分页', async () => {
    const s = useProcInstList()
    s.query.systemId = '4'
    s.query.procName = '报销'
    s.query.busKey = '2026'
    s.query.submitter = 'admin'
    s.query.status = '0'
    s.query.pageNum = 5
    s.query.pageSize = 20

    await s.reset()

    expect(s.query).toMatchObject({
      systemId: '',
      procName: '',
      busKey: '',
      submitter: '',
      status: '',
      pageNum: 1,
      pageSize: 10
    })
    expect(mockedListProcInsts).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('setPage 切换页码并加载，相同页码不重复请求', async () => {
    const s = useProcInstList()
    await s.load()
    const callsAfterLoad = mockedListProcInsts.mock.calls.length

    await s.setPage(2)
    expect(s.query.pageNum).toBe(2)
    expect(mockedListProcInsts).toHaveBeenCalledWith(expect.objectContaining({ pageNum: 2 }))

    const callsAfterPage = mockedListProcInsts.mock.calls.length
    await s.setPage(2)
    expect(mockedListProcInsts.mock.calls.length).toBe(callsAfterPage)
    expect(callsAfterPage).toBe(callsAfterLoad + 1)
  })

  it('setPageSize 切换每页条数并回到第一页', async () => {
    const s = useProcInstList()
    await s.setPage(3)

    await s.setPageSize(20)

    expect(s.query.pageSize).toBe(20)
    expect(s.query.pageNum).toBe(1)
    expect(mockedListProcInsts).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 20 })
  })

  it('pageCount 根据总数与每页条数计算', async () => {
    const s = useProcInstList()
    mockedListProcInsts.mockResolvedValueOnce(pageOf([ITEM], 23, 1, 10))
    await s.load()
    expect(s.pageCount.value).toBe(3)
  })

  it('后端返回空 list 时归一化为数组，total=0', async () => {
    const s = useProcInstList()
    mockedListProcInsts.mockResolvedValueOnce(pageOf([], 0, 1, 10))
    await s.load()
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)
  })

  it('加载失败时记录 error 并保留旧列表，loading 复位', async () => {
    const s = useProcInstList()
    await s.load()
    const previous = s.list.value

    mockedListProcInsts.mockRejectedValueOnce(new Error('网络异常'))
    await s.load()

    expect(s.error.value).toBe('网络异常')
    expect(s.list.value).toBe(previous)
    expect(s.loading.value).toBe(false)
  })

  it('快速翻页时丢弃过期响应，只保留最后一次结果', async () => {
    const s = useProcInstList()
    let resolveOld: (value: PageResult<ProcInstItem>) => void = () => undefined
    let resolveNew: (value: PageResult<ProcInstItem>) => void = () => undefined
    mockedListProcInsts
      .mockReturnValueOnce(new Promise((resolve) => { resolveOld = resolve }))
      .mockReturnValueOnce(new Promise((resolve) => { resolveNew = resolve }))

    const first = s.setPage(2)
    const second = s.setPage(3)

    resolveNew(pageOf([{ ...ITEM, procInstId: '3', curNode: '新页节点' }], 30, 3, 10))
    await second
    resolveOld(pageOf([{ ...ITEM, procInstId: '2', curNode: '旧页节点' }], 20, 2, 10))
    await first

    expect(s.list.value[0].curNode).toBe('新页节点')
    expect(s.total.value).toBe(30)
  })
})
