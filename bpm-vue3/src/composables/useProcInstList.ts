import { computed, reactive, ref } from 'vue'
import { listProcInsts } from '@/api/procInst'
import type { PageResult, ProcInstItem, ProcInstListParams } from '@/api/types'

/** 默认页码/每页条数，与后端 PageParam 默认值一致 */
export const DEFAULT_PROC_INST_PAGE_NUM = 1
export const DEFAULT_PROC_INST_PAGE_SIZE = 10

/** 实例列表筛选状态（空字符串表示"全部"，number 为分页） */
export interface ProcInstListQuery {
  systemId: string
  procName: string
  busKey: string
  submitter: string
  /** 运行状态：''=全部，'1'=运行中，'0'=已结束 */
  status: string
  pageNum: number
  pageSize: number
}

/** 加载失败兜底文案（请求层已统一弹出 NMessage，此处仅作状态记录） */
const DEFAULT_LOAD_ERROR = '流程实例列表加载失败'

/**
 * 流程实例列表逻辑（T-24）。
 *
 * <p>与 T-11 定义列表同构：筛选组装、分页、请求序号丢弃过期响应；
 * 字段名对齐后端 `/api/proc-insts` 查询参数（systemId/procName/busKey/submitter/status）。</p>
 */
export function useProcInstList() {
  const query = reactive<ProcInstListQuery>({
    systemId: '',
    procName: '',
    busKey: '',
    submitter: '',
    status: '',
    pageNum: DEFAULT_PROC_INST_PAGE_NUM,
    pageSize: DEFAULT_PROC_INST_PAGE_SIZE
  })

  const list = ref<ProcInstItem[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)

  /** 总页数（Naive UI NPagination 只需 total，保留供视图/测试使用） */
  const pageCount = computed(() => Math.ceil(total.value / query.pageSize))

  /** 请求序号，用于丢弃过期响应 */
  let requestSeq = 0

  /** 组装后端查询参数：只传非空筛选值，文本统一 trim */
  function buildParams(): ProcInstListParams {
    const params: ProcInstListParams = {
      pageNum: query.pageNum,
      pageSize: query.pageSize
    }
    if (query.systemId) params.systemId = query.systemId
    if (query.procName.trim()) params.procName = query.procName.trim()
    if (query.busKey.trim()) params.busKey = query.busKey.trim()
    if (query.submitter.trim()) params.submitter = query.submitter.trim()
    if (query.status) params.status = query.status
    return params
  }

  /** 加载当前查询条件下的列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const data: PageResult<ProcInstItem> = await listProcInsts(buildParams())
      if (seq !== requestSeq) return
      list.value = Array.isArray(data?.list) ? data.list : []
      total.value = data?.total ?? 0
    } catch (err) {
      if (seq !== requestSeq) return
      error.value = err instanceof Error ? err.message : DEFAULT_LOAD_ERROR
      // 请求层已统一提示，此处保留旧列表避免闪空
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  /** 查询：回到第一页重新加载 */
  function search(): Promise<void> {
    query.pageNum = DEFAULT_PROC_INST_PAGE_NUM
    return load()
  }

  /** 重置：清空所有筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.systemId = ''
    query.procName = ''
    query.busKey = ''
    query.submitter = ''
    query.status = ''
    query.pageNum = DEFAULT_PROC_INST_PAGE_NUM
    query.pageSize = DEFAULT_PROC_INST_PAGE_SIZE
    return load()
  }

  /** 翻页 */
  function setPage(page: number): Promise<void> {
    if (page === query.pageNum) return Promise.resolve()
    query.pageNum = page
    return load()
  }

  /** 切换每页条数：回到第一页 */
  function setPageSize(size: number): Promise<void> {
    if (size === query.pageSize) return Promise.resolve()
    query.pageSize = size
    query.pageNum = DEFAULT_PROC_INST_PAGE_NUM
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
