import { computed, reactive, ref } from 'vue'
import { listModels } from '@/api/model'
import type { ModelItem, ModelListParams, PageResult } from '@/api/types'

/** 默认页码/每页条数，与后端 PageParam 默认值一致 */
export const DEFAULT_PAGE_NUM = 1
export const DEFAULT_PAGE_SIZE = 10

/** 列表筛选状态（空字符串表示"全部"，number 为分页） */
export interface ModelListQuery {
  systemId: string
  modelName: string
  deployStatus: string
  pageNum: number
  pageSize: number
}

/** 加载失败兜底文案（请求层已统一弹出 NMessage，此处仅作状态记录） */
const DEFAULT_LOAD_ERROR = '流程定义列表加载失败'

/**
 * 流程定义列表逻辑（T-11）。
 *
 * <p>把筛选/分页状态与加载职责从视图抽离：
 * - buildParams 只把非空筛选条件传给后端，避免空串干扰；
 * - load 用请求序号丢弃过期响应，防止快速翻页时旧结果覆盖新结果；
 * - search/reset/setPage/setPageSize 统一回到第 1 页或指定页再加载；
 * - 异常由 T-07 请求层统一提示，这里仅记录 error 状态，保留上一页数据避免列表闪空。</p>
 */
export function useModelList() {
  const query = reactive<ModelListQuery>({
    systemId: '',
    modelName: '',
    deployStatus: '',
    pageNum: DEFAULT_PAGE_NUM,
    pageSize: DEFAULT_PAGE_SIZE
  })

  const list = ref<ModelItem[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)

  /** 总页数（供视图展示，Naive UI NPagination 只需 total） */
  const pageCount = computed(() => Math.ceil(total.value / query.pageSize))

  /** 请求序号，用于丢弃过期响应 */
  let requestSeq = 0

  /** 组装后端查询参数：只传非空筛选值 */
  function buildParams(): ModelListParams {
    const params: ModelListParams = {
      pageNum: query.pageNum,
      pageSize: query.pageSize
    }
    if (query.systemId) params.systemId = query.systemId
    if (query.modelName.trim()) params.modelName = query.modelName.trim()
    if (query.deployStatus) params.deployStatus = query.deployStatus
    return params
  }

  /** 加载当前查询条件下的列表 */
  async function load(): Promise<void> {
    const seq = ++requestSeq
    loading.value = true
    error.value = null
    try {
      const data: PageResult<ModelItem> = await listModels(buildParams())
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
    query.pageNum = DEFAULT_PAGE_NUM
    return load()
  }

  /** 重置：清空所有筛选并恢复默认分页 */
  function reset(): Promise<void> {
    query.systemId = ''
    query.modelName = ''
    query.deployStatus = ''
    query.pageNum = DEFAULT_PAGE_NUM
    query.pageSize = DEFAULT_PAGE_SIZE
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
    query.pageNum = DEFAULT_PAGE_NUM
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
