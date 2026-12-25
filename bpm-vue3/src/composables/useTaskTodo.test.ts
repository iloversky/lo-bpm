import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { PageResult, TaskResult, TodoItem } from '@/api/types'

// mock API 层，仅验证 composable 的筛选组装/分页/状态逻辑
vi.mock('@/api/task', () => ({
  listTodo: vi.fn(),
  pageListOf: (result: { data?: { list?: unknown[] } | null }) =>
    Array.isArray(result.data?.list) ? result.data.list : []
}))

import { listTodo } from '@/api/task'
import {
  DEFAULT_TODO_PAGE_NO,
  DEFAULT_TODO_PAGE_SIZE,
  formatAssignee,
  formatTodoTime,
  useTaskTodo
} from './useTaskTodo'

const mockedListTodo = vi.mocked(listTodo)

const ITEM: TodoItem = {
  taskId: '25001',
  procName: '报销流程',
  busKey: 'BX2026001',
  nodeName: '部门经理审批',
  startUser: 'admin',
  submitUser: 'zhangsan',
  submitTime: '2026-12-17 10:20:30.123',
  assignee: 'ADMIN'
}

function ok(list: unknown[], count: number): TaskResult<PageResult<unknown>> {
  return {
    ok: true,
    data: { list, total: count, pageNum: 1, pageSize: 10 },
    count,
    message: ''
  }
}

describe('useTaskTodo', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedListTodo.mockResolvedValue(ok([ITEM], 23))
  })

  it('初始状态为默认分页、空列表、空筛选', () => {
    const s = useTaskTodo()
    expect(s.query.busKey).toBe('')
    expect(s.query.pageNo).toBe(DEFAULT_TODO_PAGE_NO)
    expect(s.query.pageSize).toBe(DEFAULT_TODO_PAGE_SIZE)
    expect(s.list.value).toEqual([])
    expect(s.total.value).toBe(0)
    expect(s.loading.value).toBe(false)
    expect(s.error.value).toBeNull()
  })

  it('load 只传非空筛选并写入列表与顶层 count', async () => {
    const s = useTaskTodo()
    s.query.busKey = '  BX2026  '
    await s.load()
    expect(mockedListTodo).toHaveBeenCalledWith({
      pageNo: 1,
      pageSize: 10,
      busKey: 'BX2026'
    })
    expect(s.list.value).toEqual([ITEM])
    expect(s.total.value).toBe(23)
    expect(s.loading.value).toBe(false)
  })

  it('空业务单号不传给后端', async () => {
    const s = useTaskTodo()
    s.query.busKey = '   '
    await s.load()
    expect(mockedListTodo).toHaveBeenCalledWith({ pageNo: 1, pageSize: 10 })
  })

  it('业务失败 ok:false 落错误态并保留旧列表', async () => {
    const s = useTaskTodo()
    mockedListTodo.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '查询失败：无权限' })
    await s.load()
    expect(s.error.value).toBe('查询失败：无权限')
    expect(s.list.value).toEqual([]) // 首次加载，保留空列表
    expect(s.loading.value).toBe(false)
  })

  it('业务失败无文案时用兜底提示', async () => {
    const s = useTaskTodo()
    mockedListTodo.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    await s.load()
    expect(s.error.value).toBe('待办列表加载失败')
  })

  it('异常抛出时落错误态', async () => {
    const s = useTaskTodo()
    mockedListTodo.mockRejectedValueOnce(new Error('网络异常'))
    await s.load()
    expect(s.error.value).toBe('网络异常')
    expect(s.loading.value).toBe(false)
  })

  it('load 前清空上一次错误，成功请求不留旧错误', async () => {
    const s = useTaskTodo()
    mockedListTodo.mockRejectedValueOnce(new Error('网络异常'))
    await s.load()
    expect(s.error.value).toBe('网络异常')
    await s.load()
    expect(s.error.value).toBeNull()
  })

  it('丢弃过期响应：先发请求未返回时，后发请求先返回不会被旧结果覆盖', async () => {
    const s = useTaskTodo()
    let resolveFirst!: (value: TaskResult<PageResult<unknown>>) => void
    const first = new Promise<TaskResult<PageResult<unknown>>>((resolve) => {
      resolveFirst = resolve
    })
    mockedListTodo.mockReturnValueOnce(first).mockResolvedValueOnce(ok([], 0))

    const p1 = s.load()
    const p2 = s.load()
    resolveFirst(ok([ITEM], 23)) // 旧请求后返回
    await Promise.all([p1, p2])

    expect(s.list.value).toEqual([]) // 保留新请求结果
    expect(s.total.value).toBe(0)
  })

  it('search 回到第一页；reset 清空筛选并恢复默认分页', async () => {
    const s = useTaskTodo()
    s.query.busKey = 'BX'
    s.query.pageNo = 5
    await s.search()
    expect(s.query.pageNo).toBe(1)
    expect(mockedListTodo).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10, busKey: 'BX' })

    await s.reset()
    expect(s.query.busKey).toBe('')
    expect(s.query.pageNo).toBe(1)
    expect(s.query.pageSize).toBe(10)
    expect(mockedListTodo).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10 })
  })

  it('setPage / setPageSize 更新分页并重载，切换每页条数回到第一页', async () => {
    const s = useTaskTodo()
    s.query.pageNo = 3
    await s.setPage(3) // 同页码不重复请求
    expect(mockedListTodo).toHaveBeenCalledTimes(0)

    await s.setPage(2)
    expect(s.query.pageNo).toBe(2)
    expect(mockedListTodo).toHaveBeenLastCalledWith({ pageNo: 2, pageSize: 10 })

    await s.setPageSize(20)
    expect(s.query.pageSize).toBe(20)
    expect(s.query.pageNo).toBe(1)
    expect(mockedListTodo).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 20 })
  })

  it('pageCount 按总数与每页条数计算', async () => {
    const s = useTaskTodo()
    await s.load()
    expect(s.pageCount.value).toBe(3) // ceil(23/10)
  })
})

describe('formatAssignee', () => {
  it('普通处理人原样返回', () => {
    expect(formatAssignee('ADMIN')).toBe('ADMIN')
  })

  it('代理时展示为登录名→实际处理人', () => {
    expect(formatAssignee('ADMIN,zhangsan')).toBe('ADMIN（代理→zhangsan）')
  })

  it('多个实际处理人用顿号连接', () => {
    expect(formatAssignee('ADMIN,zhangsan, lisi')).toBe('ADMIN（代理→zhangsan、lisi）')
  })

  it('空值返回 -', () => {
    expect(formatAssignee(null)).toBe('-')
    expect(formatAssignee('   ')).toBe('-')
  })
})

describe('formatTodoTime', () => {
  it('截断到秒', () => {
    expect(formatTodoTime('2026-12-17 10:20:30.123')).toBe('2026-12-17 10:20:30')
  })

  it('空值返回 -', () => {
    expect(formatTodoTime(undefined)).toBe('-')
  })
})
