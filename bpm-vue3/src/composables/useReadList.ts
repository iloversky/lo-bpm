import { computed, reactive, ref } from 'vue'
import {
  listMyReadDone,
  listMyReadTodo,
  markRead,
  pageListOf,
  type MyListQuery
} from '@/api/task'
import type { ReadItem, TaskResult } from '@/api/types'
import { formatStartedTime } from './useStartedList'

/** 列表模式：待阅（未阅）/ 已阅 */
export type ReadListMode = 'todo' | 'done'

/** 默认页码与每页条数（与我的已办一致） */
export const DEFAULT_READ_PAGE_NO = 1
export const DEFAULT_READ_PAGE_SIZE = 10

/** 列表加载失败兜底文案 */
export const READ_LOAD_ERROR = '我的待阅 / 已阅列表加载失败'

/** 标记已阅失败兜底文案 */
export const MARK_READ_ERROR = '标记已阅失败'

/** 单次标记上限（与后端 ApiReadServiceImpl.MAX_MARK_SIZE 对齐） */
export const MAX_MARK_SIZE = 200

/** 已阅标记值 */
export const READ_FLAG_DONE = 'Y'

/** 知会来源类型选项（与后端 CcConfig.TYPE_* 对齐） */
export const CC_TYPE_OPTIONS = [
  { label: '全部来源', value: '' },
  { label: '指定人员', value: 'USER' },
  { label: '角色', value: 'ROLE' },
  { label: '发起人', value: 'STARTER' },
  { label: '提交人', value: 'SUBMITTER' },
  { label: '流程变量', value: 'VAR' }
]

/** 知会来源文案：未知值原样回显，空值显示 '-' */
export function ccTypeLabel(value: string | null | undefined): string {
  const text = (value ?? '').trim()
  if (!text) return '-'
  return CC_TYPE_OPTIONS.find((option) => option.value === text)?.label ?? text
}

/** 时间截断到秒，空值显示 '-' */
export function formatReadTime(value: string | null | undefined): string {
  return formatStartedTime(value)
}

/** 是否已阅（后端 read_flag 为 Y/N，兼容布尔与数字形态） */
export function isReadRow(row: Pick<ReadItem, 'readFlag'> | null | undefined): boolean {
  const flag = row?.readFlag
  if (flag === null || flag === undefined) return false
  if (typeof flag === 'boolean') return flag
  const text = String(flag).trim().toUpperCase()
  return text === READ_FLAG_DONE || text === '1' || text === 'TRUE'
}

/** 阅读状态文案 */
export function readFlagLabel(row: Pick<ReadItem, 'readFlag'> | null | undefined): string {
  return isReadRow(row) ? '已阅' : '未阅'
}

/** 后端 ReadRecordVo → 列表行（仅取展示字段，空值留空由页面 '-' 兜底） */
export function normalizeReadRow(item: unknown): ReadItem {
  const record = (item ?? {}) as Record<string, unknown>
  const text = (value: unknown): string | null => {
    if (value === null || value === undefined) return null
    const str = String(value).trim()
    return str && str !== 'null' ? str : null
  }
  return {
    id: text(record.id) ?? '',
    title: text(record.title),
    ccType: text(record.ccType),
    ccValue: text(record.ccValue),
    procInstId: text(record.procInstId),
    taskId: text(record.taskId),
    nodeId: text(record.nodeId),
    nodeName: text(record.nodeName),
    busKey: text(record.busKey),
    sender: text(record.sender),
    receiver: text(record.receiver),
    readFlag: text(record.readFlag),
    createTime: text(record.createTime),
    readTime: text(record.readTime)
  }
}

/**
 * 待阅 / 已阅列表逻辑（U-16 / U-17）。
 *
 * <p>待阅走 GET /api/my/read-todo（未阅），已阅走 GET /api/my/read-done；
 * 服务端按会话登录人过滤，前端只传 busKey / ccType 筛选与分页。
 * 标记已阅调 POST /api/my/read（单条与批量共用），成功后重新拉取列表，
 * 保证「未阅减少、已阅增加」与总数一致。</p>
 */
export function useReadList(mode: ReadListMode = 'todo') {
  const query = reactive({
    busKey: '',
    ccType: '',
    pageNo: DEFAULT_READ_PAGE_NO,
    pageSize: DEFAULT_READ_PAGE_SIZE
  })

  const list = ref<ReadItem[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)
  /** 批量标记中（避免重复提交） */
  const marking = ref(false)
  /** 表格勾选的行 key（批量标记用） */
  const checkedKeys = ref<Array<string | number>>([])

  /** 总页数 */
  const pageCount = computed(() => Math.ceil(total.value / query.pageSize))

  /** 请求序号，丢弃过期响应 */
  let requestSeq = 0

  /** 组装后端查询参数：只传非空筛选，分页字段为 pageNum/pageSize */
  function buildParams(): MyListQuery {
    const params: MyListQuery = {
      pageNum: query.pageNo,
      pageSize: query.pageSize
    }
    const busKey = query.busKey.trim()
    if (busKey) params.busKey = busKey
    if (query.ccType) params.ccType = query.ccType
    return params
  }

  /** 当前模式下调用的列表接口 */
  function fetchPage(params: MyListQuery): Promise<TaskResult<unknown[]>> {
    return mode === 'done' ? listMyReadDone(params) : listMyReadTodo(params)
  }

  /** 加载当前查询条件下的列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const result = await fetchPage(buildParams())
      if (seq !== requestSeq) return
      if (!result.ok) {
        error.value = result.message || READ_LOAD_ERROR
        return
      }
      const rows = pageListOf(result).map(normalizeReadRow)
      list.value = rows
      total.value = result.count
      // 页码越界（标记后本页被清空）回退一页重取
      if (rows.length === 0 && query.pageNo > 1 && total.value > 0) {
        query.pageNo -= 1
        await load()
      }
    } catch (err) {
      if (seq !== requestSeq) return
      error.value = err instanceof Error ? err.message : READ_LOAD_ERROR
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  /** 查询：回到第一页重新加载 */
  function search(): Promise<void> {
    query.pageNo = DEFAULT_READ_PAGE_NO
    checkedKeys.value = []
    return load()
  }

  /** 重置：清空筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.busKey = ''
    query.ccType = ''
    query.pageNo = DEFAULT_READ_PAGE_NO
    query.pageSize = DEFAULT_READ_PAGE_SIZE
    checkedKeys.value = []
    return load()
  }

  /** 翻页 */
  function setPage(page: number): Promise<void> {
    if (page === query.pageNo) return Promise.resolve()
    query.pageNo = page
    checkedKeys.value = []
    return load()
  }

  /** 切换每页条数：回到第一页 */
  function setPageSize(size: number): Promise<void> {
    if (size === query.pageSize) return Promise.resolve()
    query.pageSize = size
    query.pageNo = DEFAULT_READ_PAGE_NO
    checkedKeys.value = []
    return load()
  }

  /** 标记结果的统一形态 */
  interface MarkResult {
    ok: boolean
    /** 后端实际更新条数 */
    count: number
    message: string
  }

  /**
   * 标记若干条已阅（单条与批量共用）。
   *
   * <p>不做乐观更新：成功后重新拉取，保证列表与总数、已阅时间都来自服务端。</p>
   */
  async function mark(ids: Array<string | number>): Promise<MarkResult> {
    const unique = Array.from(new Set(ids.map((id) => String(id)).filter(Boolean)))
    if (unique.length === 0) {
      return { ok: false, count: 0, message: '请先选择要标记的记录' }
    }
    if (unique.length > MAX_MARK_SIZE) {
      return { ok: false, count: 0, message: `单次最多标记 ${MAX_MARK_SIZE} 条` }
    }
    marking.value = true
    try {
      const result = await markRead(unique)
      if (!result.ok) {
        return { ok: false, count: 0, message: result.message || MARK_READ_ERROR }
      }
      const count = typeof result.count === 'number' ? result.count : unique.length
      checkedKeys.value = checkedKeys.value.filter((key) => !unique.includes(String(key)))
      await load()
      return { ok: true, count, message: '' }
    } catch (err) {
      return {
        ok: false,
        count: 0,
        message: err instanceof Error ? err.message : MARK_READ_ERROR
      }
    } finally {
      marking.value = false
    }
  }

  /** 单条标记已阅 */
  function markOne(id: string | number): Promise<MarkResult> {
    return mark([id])
  }

  /** 批量标记已选记录 */
  function markChecked(): Promise<MarkResult> {
    return mark(checkedKeys.value)
  }

  return {
    mode,
    query,
    list,
    total,
    loading,
    error,
    marking,
    checkedKeys,
    pageCount,
    load,
    search,
    reset,
    setPage,
    setPageSize,
    mark,
    markOne,
    markChecked
  }
}
