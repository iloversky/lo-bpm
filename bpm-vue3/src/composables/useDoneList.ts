import { computed, reactive, ref } from 'vue'
import { listMyApproved, pageListOf, type MyListQuery } from '@/api/task'
import type { ApprovedItem, TaskResult } from '@/api/types'
import {
  DEFAULT_STARTED_PAGE_NO,
  DEFAULT_STARTED_PAGE_SIZE,
  STARTED_STATUS_OPTIONS,
  formatStartedTime
} from './useStartedList'

/** 默认页码/每页条数（与我的发起保持一致） */
export const DEFAULT_DONE_PAGE_NO = DEFAULT_STARTED_PAGE_NO
export const DEFAULT_DONE_PAGE_SIZE = DEFAULT_STARTED_PAGE_SIZE

/** 加载失败兜底文案 */
export const DONE_LOAD_ERROR = '我的已办列表加载失败'

/** 状态筛选选项（空=全部，与我的发起一致） */
export const DONE_STATUS_OPTIONS = STARTED_STATUS_OPTIONS

/** 我的已办列表筛选状态 */
export interface DoneListQuery {
  status: string
  busKey: string
  pageNo: number
  pageSize: number
}

/** 实例是否仍在运行（后端 ApprovedVo 无 runStat，用 endTime 判断） */
export function isRunningDone(row: Pick<ApprovedItem, 'endTime'> | null | undefined): boolean {
  return !row?.endTime
}

/** 运行状态文案 */
export function doneStatusLabel(row: Pick<ApprovedItem, 'endTime'> | null | undefined): string {
  return isRunningDone(row) ? '运行中' : '已结束'
}

/** 时间截断到秒，空值显示 '-' */
export function formatDoneTime(value: string | null | undefined): string {
  return formatStartedTime(value)
}

/** 后端 ApprovedVo → 已办行（仅取展示字段，空值留空由页面 '-' 兜底） */
function normalizeRow(item: unknown): ApprovedItem {
  const record = (item ?? {}) as Record<string, unknown>
  const text = (value: unknown): string | null => {
    if (value === null || value === undefined) return null
    const str = String(value).trim()
    return str && str !== 'null' ? str : null
  }
  return {
    procDefId: text(record.procDefId),
    procInstId: text(record.procInstId) ?? '',
    busKey: text(record.busKey),
    currNodeId: text(record.currNodeId),
    currNodeName: text(record.currNodeName),
    startUser: text(record.startUser),
    currUser: text(record.currUser),
    createTime: text(record.createTime),
    startTime: text(record.startTime),
    endTime: text(record.endTime),
    submitUser: text(record.submitUser)
  }
}

/**
 * 我的已办列表逻辑（U-09）。
 *
 * <p>调用 GET /api/my/approved（服务端按会话登录人过滤，排除发起时的提交工单节点）；
 * 支持运行状态/业务单号筛选与分页；请求序号丢弃过期响应。</p>
 */
export function useDoneList() {
  const query = reactive<DoneListQuery>({
    status: '',
    busKey: '',
    pageNo: DEFAULT_DONE_PAGE_NO,
    pageSize: DEFAULT_DONE_PAGE_SIZE
  })

  const list = ref<ApprovedItem[]>([])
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

  /** 加载当前查询条件下的我的已办列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const result: TaskResult<unknown[]> = await listMyApproved(buildParams())
      if (seq !== requestSeq) return
      if (!result.ok) {
        error.value = result.message || DONE_LOAD_ERROR
        return
      }
      const rows = pageListOf(result)
      list.value = rows.map(normalizeRow)
      total.value = result.count
    } catch (err) {
      if (seq !== requestSeq) return
      error.value = err instanceof Error ? err.message : DONE_LOAD_ERROR
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  /** 查询：回到第一页重新加载 */
  function search(): Promise<void> {
    query.pageNo = DEFAULT_DONE_PAGE_NO
    return load()
  }

  /** 重置：清空筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.status = ''
    query.busKey = ''
    query.pageNo = DEFAULT_DONE_PAGE_NO
    query.pageSize = DEFAULT_DONE_PAGE_SIZE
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
    query.pageNo = DEFAULT_DONE_PAGE_NO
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
