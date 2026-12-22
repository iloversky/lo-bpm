import { computed, reactive, ref } from 'vue'
import { listTodo, type TodoQuery } from '@/api/task'
import type { TaskResult, TodoItem } from '@/api/types'

/** 默认页码/每页条数，与存量接口 variables 默认值一致 */
export const DEFAULT_TODO_PAGE_NO = 1
export const DEFAULT_TODO_PAGE_SIZE = 10

/** 加载失败兜底文案（业务失败由适配层返回中文 message，网络/会话异常由请求层提示） */
const DEFAULT_LOAD_ERROR = '待办列表加载失败'

/** 待办列表筛选状态：仅业务单号一个筛选条件（U-04 范围） */
export interface TodoListQuery {
  busKey: string
  pageNo: number
  pageSize: number
}

/**
 * 处理人显示：存量接口在代理时把 assignee 拼成 `登录名,实际处理人`。
 * <p>拆成两段展示为「登录名（代理→实际处理人）」，普通情况原样返回；空值返回 '-'。</p>
 */
export function formatAssignee(assignee: string | null | undefined): string {
  const text = (assignee ?? '').trim()
  if (!text) return '-'
  const parts = text.split(',').map((part) => part.trim()).filter(Boolean)
  if (parts.length < 2) return text
  return `${parts[0]}（代理→${parts.slice(1).join('、')}）`
}

/** 时间截断到秒，空值显示 '-' */
export function formatTodoTime(value: string | null | undefined): string {
  const text = (value ?? '').trim()
  return text ? text.slice(0, 19) : '-'
}

/**
 * 我的待办列表逻辑（U-04）。
 *
 * <p>调用 GET /restOperate/todo；userName 由适配层自动注入登录名（C-04）。
 * 存量接口把分页放在 variables 内、总数放在响应顶层 count，适配层已归一化，
 * 这里只负责筛选组装、分页状态、请求序号丢弃过期响应与错误态。</p>
 */
export function useTaskTodo() {
  const query = reactive<TodoListQuery>({
    busKey: '',
    pageNo: DEFAULT_TODO_PAGE_NO,
    pageSize: DEFAULT_TODO_PAGE_SIZE
  })

  const list = ref<TodoItem[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)

  /** 总页数（供视图/测试按需使用） */
  const pageCount = computed(() => Math.ceil(total.value / query.pageSize))

  /** 请求序号，丢弃过期响应 */
  let requestSeq = 0

  /** 组装后端查询参数：只传非空筛选，业务单号 trim */
  function buildParams(): TodoQuery {
    const params: TodoQuery = {
      pageNo: query.pageNo,
      pageSize: query.pageSize
    }
    if (query.busKey.trim()) params.busKey = query.busKey.trim()
    return params
  }

  /** 加载当前查询条件下的待办列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const result: TaskResult<unknown[]> = await listTodo(buildParams())
      if (seq !== requestSeq) return
      if (!result.ok) {
        // 业务失败：适配层不抛错，中文错误在此落错误态并保留旧列表避免闪空
        error.value = result.message || DEFAULT_LOAD_ERROR
        return
      }
      list.value = Array.isArray(result.data) ? (result.data as TodoItem[]) : []
      total.value = result.count
    } catch (err) {
      if (seq !== requestSeq) return
      error.value = err instanceof Error ? err.message : DEFAULT_LOAD_ERROR
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  /** 查询：回到第一页重新加载 */
  function search(): Promise<void> {
    query.pageNo = DEFAULT_TODO_PAGE_NO
    return load()
  }

  /** 重置：清空筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.busKey = ''
    query.pageNo = DEFAULT_TODO_PAGE_NO
    query.pageSize = DEFAULT_TODO_PAGE_SIZE
    return load()
  }

  /** 翻页 */
  function setPage(page: number): Promise<void> {
    if (page === query.pageNo) return Promise.resolve()
    query.pageNo = page
    return load()
  }

  /** 切换每页条数：回到第一页 */
  function setPageSize(size: number): Promise<void> {
    if (size === query.pageSize) return Promise.resolve()
    query.pageSize = size
    query.pageNo = DEFAULT_TODO_PAGE_NO
    return load()
  }

  return {
    query,
    list,
    total,
    loading,
    error,
    pageCount,
    load,
    search,
    reset,
    setPage,
    setPageSize
  }
}
