import { computed, reactive, ref } from 'vue'
import { listMyStarted, pageListOf, type MyListQuery } from '@/api/task'
import type { StartedItem, TaskResult } from '@/api/types'

/** 默认页码/每页条数 */
export const DEFAULT_STARTED_PAGE_NO = 1
export const DEFAULT_STARTED_PAGE_SIZE = 10

/** 加载失败兜底文案 */
export const STARTED_LOAD_ERROR = '我的发起列表加载失败'

/** 运行状态筛选选项（空=全部） */
export const STARTED_STATUS_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '全部状态', value: '' },
  { label: '运行中', value: '1' },
  { label: '已结束', value: '0' }
]

/** 我的发起列表筛选状态 */
export interface StartedListQuery {
  status: string
  busKey: string
  pageNo: number
  pageSize: number
}

/** 是否运行中实例 */
export function isRunningStarted(row: Pick<StartedItem, 'runStat'> | null | undefined): boolean {
  return (row?.runStat ?? '') === '1'
}

/** 运行状态文案 */
export function startedStatusLabel(runStat: string | null | undefined): string {
  return (runStat ?? '') === '1' ? '运行中' : '已结束'
}

/** 时间截断到秒，空值显示 '-' */
export function formatStartedTime(value: string | null | undefined): string {
  const text = (value ?? '').trim()
  return text ? text.slice(0, 19) : '-'
}

/** 后端 ProcessInstance → 我的发起行（仅取展示字段，空值留空由页面 '-' 兜底） */
function normalizeRow(item: unknown): StartedItem {
  const record = (item ?? {}) as Record<string, unknown>
  const text = (value: unknown): string | null => {
    if (value === null || value === undefined) return null
    const str = String(value).trim()
    return str && str !== 'null' ? str : null
  }
  return {
    procInstId: text(record.procInstId) ?? '',
    systemName: text(record.systemName),
    procName: text(record.procName),
    startUser: text(record.startUser),
    busKey: text(record.busKey),
    submitUser: text(record.submitUser),
    startTime: text(record.startTime),
    endTime: text(record.endTime),
    curNode: text(record.curNode),
    currUser: text(record.currUser),
    runStat: text(record.runStat),
    modelId: text(record.modelId)
  }
}

/**
 * 我的发起列表逻辑（U-11）。
 *
 * <p>调用 GET /api/my/started（前端只传筛选与分页，发起人由后端从会话取，保证只看到本人发起）；
 * 支持运行状态筛选、业务单号筛选与分页；请求序号丢弃过期响应。</p>
 */
export function useStartedList() {
  const query = reactive<StartedListQuery>({
    status: '',
    busKey: '',
    pageNo: DEFAULT_STARTED_PAGE_NO,
    pageSize: DEFAULT_STARTED_PAGE_SIZE
  })

  const list = ref<StartedItem[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)

  /** 总页数（供视图/测试按需使用） */
  const pageCount = computed(() => Math.ceil(total.value / query.pageSize))

  /** 请求序号，丢弃过期响应 */
  let requestSeq = 0

  /** 组装后端查询参数：只传非空筛选，分页字段为 pageNum/pageSize */
  function buildParams(): MyListQuery {
    const params: MyListQuery = {
      pageNum: query.pageNo,
      pageSize: query.pageSize
    }
    if (query.status) params.status = query.status
    const busKey = query.busKey.trim()
    if (busKey) params.busKey = busKey
    return params
  }

  /** 加载当前查询条件下的我的发起列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const result: TaskResult<unknown[]> = await listMyStarted(buildParams())
      if (seq !== requestSeq) return
      if (!result.ok) {
        error.value = result.message || STARTED_LOAD_ERROR
        return
      }
      const rows = pageListOf(result)
      list.value = rows.map(normalizeRow)
      total.value = result.count
    } catch (err) {
      if (seq !== requestSeq) return
      error.value = err instanceof Error ? err.message : STARTED_LOAD_ERROR
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  /** 查询：回到第一页重新加载 */
  function search(): Promise<void> {
    query.pageNo = DEFAULT_STARTED_PAGE_NO
    return load()
  }

  /** 重置：清空筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.status = ''
    query.busKey = ''
    query.pageNo = DEFAULT_STARTED_PAGE_NO
    query.pageSize = DEFAULT_STARTED_PAGE_SIZE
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
    query.pageNo = DEFAULT_STARTED_PAGE_NO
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
