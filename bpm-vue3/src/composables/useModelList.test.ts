import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem, PageResult } from '@/api/types'

// mock API 层，仅验证 composable 的筛选组装/分页/状态逻辑
vi.mock('@/api/model', () => ({
  listModels: vi.fn()
}))

import { listModels } from '@/api/model'
import {
  DEFAULT_PAGE_NUM,
  DEFAULT_PAGE_SIZE,
  useModelList
} from './useModelList'

const mockedListModels = vi.mocked(listModels)

const ITEM: ModelItem = {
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

const PAGE: PageResult<ModelItem> = {
  list: [ITEM],
  total: 23,
  pageNum: 1,
  pageSize: 10
}

function pageOf(list: ModelItem[], total: number, pageNum: number, pageSize: number): PageResult<ModelItem> {
  return { list, total, pageNum, pageSize }
}

describe('useModelList', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedListModels.mockResolvedValue(PAGE)
  })

  it('初始状态为默认分页、空列表', () => {
    const s = useModelList()
    expect(s.query.pageNum).toBe(DEFAULT_PAGE_NUM)
    expect(s.query.pageSize).toBe(DEFAULT_PAGE_SIZE)
    expect(s.query.systemId).toBe('')
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)
    expect(s.loading.value).toBe(false)
  })

  it('load 只传非空筛选条件并写入列表与总数', async () => {
    const s = useModelList()
    s.query.systemId = '4'
    s.query.modelName = '  报销  '
    s.query.deployStatus = '1'

    await s.load()

    expect(mockedListModels).toHaveBeenCalledWith({
      systemId: '4',
      modelName: '报销',
      deployStatus: '1',
      pageNum: 1,
      pageSize: 10
    })
    expect(s.list.value).toEqual([ITEM])
    expect(s.total.value).toBe(23)
    expect(s.loading.value).toBe(false)
  })

  it('空筛选值不下发，modelName 仅空白时视为未筛选', async () => {
    const s = useModelList()
    s.query.modelName = '   '

    await s.load()

    expect(mockedListModels).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('search 回到第一页再加载', async () => {
    const s = useModelList()
    await s.setPage(3)
    expect(s.query.pageNum).toBe(3)

    await s.search()

    expect(s.query.pageNum).toBe(1)
    expect(mockedListModels).toHaveBeenLastCalledWith(expect.objectContaining({ pageNum: 1 }))
  })

  it('reset 清空筛选并恢复默认分页', async () => {
    const s = useModelList()
    s.query.systemId = '4'
    s.query.modelName = '报销'
    s.query.deployStatus = '1'
    s.query.pageNum = 5
    s.query.pageSize = 20

    await s.reset()

    expect(s.query).toMatchObject({
      systemId: '',
      modelName: '',
      deployStatus: '',
      pageNum: 1,
      pageSize: 10
    })
    expect(mockedListModels).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10 })
  })

  it('setPage 切换页码并加载，相同页码不重复请求', async () => {
    const s = useModelList()
    await s.load()
    const callsAfterLoad = mockedListModels.mock.calls.length

    await s.setPage(2)
    expect(s.query.pageNum).toBe(2)
    expect(mockedListModels).toHaveBeenCalledWith(expect.objectContaining({ pageNum: 2 }))

    const callsAfterPage = mockedListModels.mock.calls.length
    await s.setPage(2)
    expect(mockedListModels.mock.calls.length).toBe(callsAfterPage)
    expect(callsAfterPage).toBe(callsAfterLoad + 1)
  })

  it('setPageSize 切换每页条数并回到第一页', async () => {
    const s = useModelList()
    await s.setPage(3)

    await s.setPageSize(20)

    expect(s.query.pageSize).toBe(20)
    expect(s.query.pageNum).toBe(1)
    expect(mockedListModels).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 20 })
  })

  it('pageCount 根据总数与每页条数计算', async () => {
    const s = useModelList()
    mockedListModels.mockResolvedValueOnce(pageOf([ITEM], 23, 1, 10))
    await s.load()
    expect(s.pageCount.value).toBe(3)
  })

  it('后端返回空 list 时归一化为数组，total=0', async () => {
    const s = useModelList()
    mockedListModels.mockResolvedValueOnce(pageOf([], 0, 1, 10))
    await s.load()
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)
  })

  it('加载失败时记录 error 并保留旧列表，loading 复位', async () => {
    const s = useModelList()
    await s.load()
    const previous = s.list.value

    mockedListModels.mockRejectedValueOnce(new Error('网络异常'))
    await s.load()

    expect(s.error.value).toBe('网络异常')
    expect(s.list.value).toBe(previous)
    expect(s.loading.value).toBe(false)
  })

  it('快速翻页时丢弃过期响应，只保留最后一次结果', async () => {
    const s = useModelList()
    let resolveOld: (value: PageResult<ModelItem>) => void = () => undefined
    let resolveNew: (value: PageResult<ModelItem>) => void = () => undefined
    mockedListModels
      .mockReturnValueOnce(new Promise((resolve) => { resolveOld = resolve }))
      .mockReturnValueOnce(new Promise((resolve) => { resolveNew = resolve }))

    const first = s.setPage(2)
    const second = s.setPage(3)

    // 新请求先返回，旧请求后返回：旧响应不得覆盖新结果
    resolveNew(pageOf([{ ...ITEM, modelId: 3, modelName: '新页' }], 30, 3, 10))
    await second
    resolveOld(pageOf([{ ...ITEM, modelId: 2, modelName: '旧页' }], 20, 2, 10))
    await first

    expect(s.list.value[0].modelName).toBe('新页')
    expect(s.total.value).toBe(30)
  })
})
