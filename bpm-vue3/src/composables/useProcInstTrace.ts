import { useRouter } from 'vue-router'
import type { ProcInstItem } from '@/api/types'
import { resolveTraceDesignerRoute } from '@/utils/designerRollout'

/** 流程实例号缺失时提示 */
export const TRACE_MISSING_PROC_INST_ERROR = '流程实例号缺失，无法查看流程轨迹'

/** 列表行缺少模型 ID 时提示（旧详情接口与部分历史实例 modelId 可能为空） */
export const TRACE_MISSING_MODEL_ERROR = '流程实例缺少模型信息，无法查看流程轨迹'

/** 字符串/数字归一为非空文本，null/undefined/'null' 视为空 */
function normalizeId(value: string | number | null | undefined): string {
  if (value === null || value === undefined) return ''
  const text = String(value).trim()
  if (!text || text === 'null' || text === 'undefined') return ''
  return text
}

/**
 * 流程实例轨迹跳转逻辑（T-25，对应 FR-04.3 / AC-04.3）。
 *
 * <p>旧页 `showInst()` 新窗口打开 `/procOperate/showInst?modelIdAndInstId=instId:modelId`，
 * 后端仅 302 到追踪页；SPA 直接进入三态设计器路由 `/designer?mode=trace&modelId=xxx&procInstId=yyy`，
 * 由 Designer 壳 iframe 指向 `/showInstModeler.html?modelIdAndInstId=procInstId:modelId`
 * （T-21 已实现三态与参数编码）。</p>
 */
export function useProcInstTrace() {
  const router = useRouter()

  /** 进入实例追踪态；缺少实例号/模型 ID 时抛出可展示的中文错误 */
  function viewTrace(row: ProcInstItem): void {
    const procInstId = normalizeId(row.procInstId)
    if (!procInstId) {
      throw new Error(TRACE_MISSING_PROC_INST_ERROR)
    }
    const modelId = normalizeId(row.modelId)
    if (!modelId) {
      throw new Error(TRACE_MISSING_MODEL_ERROR)
    }
    void router.push(resolveTraceDesignerRoute(procInstId, modelId, row.modelCategory))
  }

  return {
    viewTrace
  }
}
