import { beforeEach, describe, expect, it, vi } from 'vitest'

const listMyReadTodo = vi.fn()
const listMyReadDone = vi.fn()
const markRead = vi.fn()

vi.mock('@/api/task', () => ({
  listMyReadTodo: (...args: unknown[]) => listMyReadTodo(...args),
  listMyReadDone: (...args: unknown[]) => listMyReadDone(...args),
  markRead: (...args: unknown[]) => markRead(...args),
  pageListOf: (result: { data?: { list?: unknown[] } | null }) =>
    Array.isArray(result?.data?.list) ? result.data.list : []
}))

import {
  CC_TYPE_OPTIONS,
  DEFAULT_READ_PAGE_SIZE,
  MAX_MARK_SIZE,
  READ_LOAD_ERROR,
  ccTypeLabel,
  formatReadTime,
  isReadRow,
  normalizeReadRow,
  readFlagLabel,
  useReadList
} from './useReadList'

/** 构造成功响应：data 为 PageResult，count 已由适配层从 total 归一 */
const pageOk = (list: unknown[] = [], total = list.length) => ({
  ok: true,
  data: { list, total, pageNum: 1, pageSize: 10 },
  count: total,
  message: ''
})

const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

const okCount = (count: number) => ({ ok: true, data: count, count, message: '' })

describe('useReadList 辅助函数', () => {
  it('知会来源选项与文案（未知值原样回显，空值 -）', () => {
    expect(CC_TYPE_OPTIONS.map((o) => o.value)).toEqual(['', 'USER', 'ROLE', 'STARTER', 'SUBMITTER', 'VAR'])
    expect(ccTypeLabel('USER')).toBe('指定人员')
    expect(ccTypeLabel('ROLE')).toBe('角色')
    expect(ccTypeLabel('OTHER')).toBe('OTHER')
    expect(ccTypeLabel(null)).toBe('-')
  })

  it('时间截断到秒，空值显示 -', () => {
    expect(formatReadTime('2026-12-19 09:23:54.97')).toBe('2026-12-19 09:23:54')
    expect(formatReadTime(null)).toBe('-')
  })

  it('已阅判断兼容 Y/N、布尔与数字形态', () => {
    expect(isReadRow({ readFlag: 'Y' })).toBe(true)
    expect(isReadRow({ readFlag: 'y' })).toBe(true)
    expect(isReadRow({ readFlag: 1 })).toBe(true)
    expect(isReadRow({ readFlag: true })).toBe(true)
    expect(isReadRow({ readFlag: 'N' })).toBe(false)
    expect(isReadRow({ readFlag: null })).toBe(false)
    expect(isReadRow(null)).toBe(false)
    expect(readFlagLabel({ readFlag: 'Y' })).toBe('已阅')
    expect(readFlagLabel({ readFlag: 'N' })).toBe('未阅')
  })

  it('行归一：空值转 null，id 兜底为空串', () => {
    const row = normalizeReadRow({
      id: 'r1',
      title: '请假申请 / TEST-001',
      ccType: 'USER',
      readFlag: 'N',
      busKey: null,
      createTime: '2026-12-19 10:00:00'
    })
    expect(row.id).toBe('r1')
    expect(row.title).toBe('请假申请 / TEST-001')
    expect(row.busKey).toBeNull()
    expect(row.sender).toBeNull()
    expect(normalizeReadRow(null).id).toBe('')
  })
})

describe('useReadList（U-16 / U-17）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('load 成功：传分页参数、映射字段、写入总数', async () => {
    listMyReadTodo.mockResolvedValue(
      pageOk([{ id: 'r1', title: '请假 / B1', ccType: 'USER', readFlag: 'N', busKey: 'B1' }], 1)
    )
    const state = useReadList('todo')
    await state.load()

    expect(listMyReadTodo).toHaveBeenCalledWith({ pageNum: 1, pageSize: DEFAULT_READ_PAGE_SIZE })
    expect(state.list.value).toHaveLength(1)
    expect(state.list.value[0].id).toBe('r1')
    expect(state.total.value).toBe(1)
    expect(state.error.value).toBeNull()
    expect(state.loading.value).toBe(false)
  })

  it('load 带筛选：只传非空 busKey 与 ccType', async () => {
    listMyReadDone.mockResolvedValue(pageOk([], 0))
    const state = useReadList('done')
    state.query.busKey = '  B1 '
    state.query.ccType = 'ROLE'
    await state.load()

    expect(listMyReadDone).toHaveBeenCalledWith({ pageNum: 1, pageSize: DEFAULT_READ_PAGE_SIZE, busKey: 'B1', ccType: 'ROLE' })
  })

  it('load 失败：写入中文错误并保留空列表', async () => {
    listMyReadTodo.mockResolvedValue(fail(''))
    const state = useReadList('todo')
    await state.load()

    expect(state.error.value).toBe(READ_LOAD_ERROR)
    expect(state.list.value).toEqual([])
  })

  it('页码越界：本页为空且总数大于 0 时回退一页重取', async () => {
    const state = useReadList('todo')
    state.query.pageNo = 2
    listMyReadTodo
      .mockResolvedValueOnce(pageOk([], 5))
      .mockResolvedValueOnce(pageOk([{ id: 'r1' }], 5))

    await state.load()

    expect(state.query.pageNo).toBe(1)
    expect(listMyReadTodo).toHaveBeenCalledTimes(2)
    expect(state.list.value).toHaveLength(1)
  })

  it('mark：去重后按字符串 id 提交，成功后重新拉取并清理勾选', async () => {
    markRead.mockResolvedValue(okCount(2))
    listMyReadTodo.mockResolvedValue(pageOk([], 0))
    const state = useReadList('todo')
    state.checkedKeys.value = ['r1', 2]

    const result = await state.mark(['r1', 2, 'r1'])

    expect(markRead).toHaveBeenCalledWith(['r1', '2'])
    expect(result).toEqual({ ok: true, count: 2, message: '' })
    expect(state.checkedKeys.value).toEqual([])
    expect(listMyReadTodo).toHaveBeenCalledTimes(1)
    expect(state.marking.value).toBe(false)
  })

  it('mark：空选择与超上限直接拦截，不调接口', async () => {
    const state = useReadList('todo')

    expect((await state.mark([])).message).toContain('请先选择')
    const tooMany = Array.from({ length: MAX_MARK_SIZE + 1 }, (_, i) => `r${i}`)
    expect((await state.mark(tooMany)).message).toContain(String(MAX_MARK_SIZE))
    expect(markRead).not.toHaveBeenCalled()
  })

  it('mark：接口失败透传中文原因且不刷新列表', async () => {
    markRead.mockResolvedValue(fail('记录不存在'))
    const state = useReadList('todo')

    const result = await state.mark(['r1'])

    expect(result.ok).toBe(false)
    expect(result.message).toBe('记录不存在')
    expect(listMyReadTodo).not.toHaveBeenCalled()
  })

  it('markChecked 使用勾选行；reset 清空筛选与勾选', async () => {
    markRead.mockResolvedValue(okCount(1))
    listMyReadTodo.mockResolvedValue(pageOk([], 0))
    const state = useReadList('todo')
    state.checkedKeys.value = ['r9']

    expect((await state.markChecked()).ok).toBe(true)
    expect(markRead).toHaveBeenCalledWith(['r9'])

    state.query.busKey = 'B1'
    state.query.ccType = 'USER'
    state.query.pageNo = 3
    await state.reset()
    expect(state.query).toMatchObject({ busKey: '', ccType: '', pageNo: 1, pageSize: DEFAULT_READ_PAGE_SIZE })
    expect(state.checkedKeys.value).toEqual([])
  })
})
