import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { findHistory, getProcInfo, type ProcInfoQuery } from '@/api/task'
import type {
  ApprovedItem,
  DetailField,
  HistoryItem,
  ProcInstDetail,
  TaskResult,
  TodoItem
} from '@/api/types'
import { resolveTraceDesignerRoute } from '@/utils/designerRollout'
import { TRACE_MISSING_MODEL_ERROR, TRACE_MISSING_PROC_INST_ERROR } from './useProcInstTrace'

/** 详情加载失败兜底 */
export const DEFAULT_DETAIL_ERROR = '加载流程详情失败'
/** 历史加载失败兜底 */
export const DEFAULT_HISTORY_ERROR = '加载审批历史失败'

/** 详情抽屉字段（带展示值） */
export type TaskDetailField = DetailField & { value?: string | number | null }

/** 取第一个非空文本 */
function firstText(...values: Array<string | number | null | undefined>): string {
  for (const value of values) {
    if (value === null || value === undefined) continue
    const text = String(value).trim()
    if (text && text !== 'null') return text
  }
  return ''
}

/** 字符串/数字归一为非空文本，null/undefined/'null' 视为空 */
function normalizeId(value: string | number | null | undefined): string {
  return firstText(value)
}

/** 时间截断到秒，空值显示 '-' */
function formatTime(value: string | null | undefined): string {
  const text = firstText(value)
  return text ? text.slice(0, 19) : '-'
}

/** 详情抽屉支持的行：待办行（U-08）与已办行（U-09） */
export type DetailRow = TodoItem | ApprovedItem

/** 从行数据中取第一个非空字段（兼容待办/已办两种字段名） */
function rowText(row: DetailRow | null, keys: string[]): string {
  if (!row) return ''
  const record = row as unknown as Record<string, unknown>
  for (const key of keys) {
    const text = firstText(record[key] as string | number | null | undefined)
    if (text) return text
  }
  return ''
}

/**
 * 合并列表行与详情接口结果，生成详情抽屉展示字段（U-08/U-09）。
 * 详情接口优先，缺失时回退行数据；空值统一为 '-'（由抽屉兜底，这里保留原值）。
 */
export function buildTodoDetailFields(row: DetailRow | null, detail: ProcInstDetail | null): TaskDetailField[] {
  return [
    { label: '流程实例号', key: 'procInstId', value: firstText(detail?.procInstId, rowText(row, ['procInstId'])) },
    { label: '流程名称', key: 'procName', value: firstText(detail?.procName, rowText(row, ['procName'])) },
    { label: '业务单号', key: 'busKey', value: firstText(detail?.busKey, rowText(row, ['busKey'])) },
    {
      label: '当前节点',
      key: 'curNode',
      value: firstText(detail?.curNode, rowText(row, ['nodeName', 'currNodeName']))
    },
    {
      label: '当前处理人',
      key: 'currUser',
      value: firstText(detail?.currUser, rowText(row, ['assignee', 'currUser']))
    },
    { label: '发起人', key: 'startUser', value: firstText(detail?.startUser, rowText(row, ['startUser'])) },
    { label: '提交人', key: 'submitUser', value: firstText(detail?.submitUser, rowText(row, ['submitUser'])) },
    {
      label: '发起时间',
      key: 'startTime',
      value: formatTime(firstText(detail?.startTime, rowText(row, ['startTime', 'createTime'])))
    },
    {
      label: '接收时间',
      key: 'submitTime',
      value: formatTime(rowText(row, ['submitTime', 'endTime']))
    }
  ]
}

/**
 * 待办「详情」抽屉逻辑（U-08）。
 *
 * <p>打开时并行加载 GET /api/v1/flow/process-instances/{procInstId}（taskId 维度，含权限校验）与
 * GET /api/v1/flow/process-instances/{procInstId}/history（审批历史时间线）。轨迹跳转沿用 T-25 的
 * `/designer?mode=trace&modelId=&procInstId=`；缺少 modelId 时只提示不跳转。</p>
 */
export function useTaskDetail() {
  const router = useRouter()

  const visible = ref(false)
  const loading = ref(false)
  const historyLoading = ref(false)
  const detail = ref<ProcInstDetail | null>(null)
  const history = ref<HistoryItem[]>([])
  const error = ref<string | null>(null)
  const historyError = ref<string | null>(null)
  const currentRow = ref<DetailRow | null>(null)

  /** 请求序号：丢弃过期响应 */
  let loadSeq = 0

  const fields = computed<TaskDetailField[]>(() => buildTodoDetailFields(currentRow.value, detail.value))

  /** 轨迹所需的模型 ID（详情接口返回） */
  const modelId = computed(() => normalizeId(detail.value?.modelId))
  /** 模型格式标识：bpmn2 → 新版设计器追踪态 */
  const modelCategory = computed(() => firstText(detail.value?.modelCategory) || null)
  /** 是否可查看轨迹 */
  const traceDisabled = computed(() => !modelId.value)
  const traceTip = computed(() => (traceDisabled.value ? TRACE_MISSING_MODEL_ERROR : ''))

  /** 加载详情 + 历史；各自失败互不影响 */
  async function open(row: DetailRow): Promise<void> {
    const seq = ++loadSeq
    currentRow.value = row
    visible.value = true
    detail.value = null
    history.value = []
    error.value = null
    historyError.value = null
    loading.value = true
    historyLoading.value = true

    const detailPromise = (async () => {
      try {
        // 待办按 taskId 查（含权限校验）；已办任务已完成，按 taskId 查会报 Task Not Exist，
        // 因此改按 procInstId 查（实测可用）。
        const query: ProcInfoQuery = 'taskId' in row && row.taskId
          ? { taskId: row.taskId }
          : { procInstId: firstText(row.procInstId) }
        const result: TaskResult<unknown> = await getProcInfo(query)
        if (seq !== loadSeq) return
        if (!result.ok) {
          error.value = result.message || DEFAULT_DETAIL_ERROR
          return
        }
        detail.value = (result.data ?? null) as ProcInstDetail | null
      } catch (err) {
        if (seq !== loadSeq) return
        error.value = err instanceof Error ? err.message : DEFAULT_DETAIL_ERROR
      } finally {
        if (seq === loadSeq) loading.value = false
      }
    })()

    const historyPromise = (async () => {
      let procInstId = firstText(row.procInstId)
      if (!procInstId) {
        // 行数据缺实例号时等详情返回再取，保证历史仍能查到
        await detailPromise
        if (seq !== loadSeq) return
        procInstId = firstText(detail.value?.procInstId)
      }
      if (!procInstId) {
        historyError.value = ''
        historyLoading.value = false
        return
      }
      try {
        const result: TaskResult<unknown[]> = await findHistory(procInstId)
        if (seq !== loadSeq) return
        if (!result.ok) {
          historyError.value = result.message || DEFAULT_HISTORY_ERROR
          return
        }
        history.value = Array.isArray(result.data) ? (result.data as HistoryItem[]) : []
      } catch (err) {
        if (seq !== loadSeq) return
        historyError.value = err instanceof Error ? err.message : DEFAULT_HISTORY_ERROR
      } finally {
        if (seq === loadSeq) historyLoading.value = false
      }
    })()

    await Promise.all([detailPromise, historyPromise])
  }

  /** 关闭抽屉 */
  function close(): void {
    visible.value = false
  }

  /**
   * 跳转流程轨迹（三态设计器）。缺少 modelId 或实例号时返回 false 且不跳转（由页面提示）。
   */
  function goTrace(): boolean {
    const procInstId = normalizeId(detail.value?.procInstId) || normalizeId(currentRow.value?.procInstId)
    if (!procInstId) {
      error.value = TRACE_MISSING_PROC_INST_ERROR
      return false
    }
    if (!modelId.value) {
      error.value = TRACE_MISSING_MODEL_ERROR
      return false
    }
    void router.push(resolveTraceDesignerRoute(procInstId, modelId.value, modelCategory.value))
    return true
  }

  /** 重置（关闭/切换行时清空，使进行中的加载失效） */
  function reset(): void {
    loadSeq++
    visible.value = false
    loading.value = false
    historyLoading.value = false
    detail.value = null
    history.value = []
    error.value = null
    historyError.value = null
    currentRow.value = null
  }

  return {
    visible,
    loading,
    historyLoading,
    detail,
    history,
    error,
    historyError,
    currentRow,
    fields,
    modelId,
    traceDisabled,
    traceTip,
    open,
    close,
    goTrace,
    reset
  }
}
