import { ref } from 'vue'
import { getProcInstInfo } from '@/api/procInst'
import type { ProcInstDetail, ProcInstItem } from '@/api/types'

/** 详情展示字段（全部为可直接渲染的字符串，缺失时为 '-'） */
export interface ProcInstDetailView {
  procInstId: string
  systemName: string
  procName: string
  busKey: string
  curNode: string
  /** 运行状态中文：运行中 / 已结束 */
  status: string
  submitUser: string
  startUser: string
  startTime: string
  endTime: string
}

/** 取第一个非空文本（null/undefined/空白视为空） */
function firstText(...values: Array<string | number | null | undefined>): string {
  for (const value of values) {
    if (value === null || value === undefined) continue
    const text = String(value).trim()
    if (text) return text
  }
  return ''
}

/** 时间格式化：截断到秒（列表接口可能带毫秒），空值显示 '-'（与旧页 substring(0,19) 一致） */
export function formatProcInstTime(value: string | null | undefined): string {
  const text = firstText(value)
  return text ? text.slice(0, 19) : '-'
}

/**
 * 归一化运行状态：'1'=运行中，'0'=已结束。
 *
 * <p>`/api/v1/flow/process-instances/{procInstId}` 的存量 SQL 不返回 runStat，故缺省时按 endTime 是否有值推断：
 * 有结束时间视为已结束，否则运行中。列表行自带 runStat 时以列表为准。</p>
 */
export function resolveProcInstStatus(
  runStat?: string | null,
  endTime?: string | null
): '1' | '0' {
  if (runStat === '1' || runStat === '0') return runStat
  return firstText(endTime) ? '0' : '1'
}

/**
 * 合并列表行与详情接口结果，生成详情展示字段（T-25）。
 *
 * <p>旧详情接口只返回实例核心字段（不含 systemName/procName/modelId/runStat），
 * 优先取详情值，缺失时回退列表行；时间统一截断到秒。</p>
 */
export function buildProcInstDetailView(
  row: ProcInstItem | null,
  detail: ProcInstDetail | null
): ProcInstDetailView {
  const endTime = firstText(detail?.endTime, row?.endTime)
  // 详情接口优先：返回了详情时以详情的 runStat/endTime 为准；仅当详情缺失时才回退列表行推断
  const statusCode = detail
    ? detail.runStat === '1' || detail.runStat === '0'
      ? detail.runStat
      : firstText(detail.endTime)
        ? '0'
        : '1'
    : resolveProcInstStatus(row?.runStat, row?.endTime)
  return {
    procInstId: firstText(detail?.procInstId, row?.procInstId) || '-',
    systemName: firstText(detail?.systemName, row?.systemName) || '-',
    procName: firstText(detail?.procName, row?.procName) || '-',
    busKey: firstText(detail?.busKey, row?.busKey) || '-',
    curNode: firstText(detail?.curNode, row?.curNode) || '-',
    status: statusCode === '1' ? '运行中' : '已结束',
    submitUser: firstText(detail?.submitUser, row?.submitUser) || '-',
    startUser: firstText(detail?.startUser, row?.startUser) || '-',
    startTime: formatProcInstTime(detail?.startTime ?? row?.startTime),
    endTime: formatProcInstTime(endTime)
  }
}

/**
 * 流程实例详情逻辑（T-25）。
 *
 * <p>调用存量 GET `/api/v1/flow/process-instances/{procInstId}`：返回 {state,data,message}，
 * 请求层已把 state='S' 解包为 data、state='F' 转为 ApiError 并统一提示。
 * 本地先校验 procInstId，缺失时不发请求。</p>
 */
export function useProcInstDetail() {
  const visible = ref(false)
  const loading = ref(false)
  const target = ref<ProcInstItem | null>(null)
  const detail = ref<ProcInstDetail | null>(null)
  const error = ref<string | null>(null)

  /** 打开详情弹层并加载详情；本地校验失败或接口失败均抛出 Error */
  async function open(row: ProcInstItem): Promise<void> {
    const procInstId = firstText(row.procInstId)
    if (!procInstId) {
      throw new Error('流程实例号缺失，无法查看详情')
    }
    target.value = row
    detail.value = null
    error.value = null
    visible.value = true
    loading.value = true
    try {
      const data = await getProcInstInfo(procInstId)
      if (!data) {
        throw new Error('未获取到流程实例详情')
      }
      detail.value = data
    } catch (err) {
      error.value = err instanceof Error ? err.message : '流程实例详情加载失败'
      visible.value = false
      throw err
    } finally {
      loading.value = false
    }
  }

  /** 关闭详情弹层（保留 target 以便关闭动画期间内容不闪烁） */
  function close(): void {
    visible.value = false
    loading.value = false
    error.value = null
  }

  return {
    visible,
    loading,
    target,
    detail,
    error,
    open,
    close
  }
}
