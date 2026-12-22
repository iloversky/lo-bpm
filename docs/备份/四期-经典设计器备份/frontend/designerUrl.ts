import { MODELER_PATH, MODELER_VIEW_PATH } from '@/api/legacy'

/**
 * 设计器三态路由参数与 iframe 地址构造（T-21）。
 *
 * <p>路由统一为 `/designer?mode=edit|view|trace&modelId=xxx[&procInstId=yyy]`：
 * - edit：`/modeler?modelId=xxx`（新增/复制/编辑后进入）
 * - view：`/modeler2?modelId=xxx`（查看流程图只读态）
 * - trace：`/showInstModeler.html?modelIdAndInstId=procInstId:modelId`（实例追踪只读态）</p>
 */
export const DESIGNER_MODE = {
  EDIT: 'edit',
  VIEW: 'view',
  TRACE: 'trace'
} as const

export type DesignerMode = (typeof DESIGNER_MODE)[keyof typeof DESIGNER_MODE]

/** 实例追踪态路径（对应后端 showInstModeler.html，app3.js 读取 modelIdAndInstId） */
export const SHOW_INST_MODELER_PATH = '/showInstModeler.html'

/** 各态顶部标识文案 */
export const DESIGNER_MODE_LABEL: Record<DesignerMode, string> = {
  edit: '流程设计器',
  view: '查看流程图（只读）',
  trace: '流程实例追踪（只读）'
}

/** 从路由 query 归一化模式：非法/缺省一律回落 edit（兼容 T-12~T-14 的旧跳转） */
export function resolveDesignerMode(value: unknown): DesignerMode {
  if (value === DESIGNER_MODE.VIEW) return DESIGNER_MODE.VIEW
  if (value === DESIGNER_MODE.TRACE) return DESIGNER_MODE.TRACE
  return DESIGNER_MODE.EDIT
}

export interface DesignerIframeParams {
  mode: DesignerMode
  modelId: string
  /** 实例追踪态所需：流程实例 ID（与 modelId 拼成 procInstId:modelId） */
  procInstId?: string
}

/**
 * 构造 iframe 地址（纯函数，便于单测）。
 * 必要参数缺失时返回空串，由组件展示占位提示，避免 iframe 加载 404 页面。
 */
export function buildDesignerIframeSrc(params: DesignerIframeParams): string {
  const modelId = params.modelId.trim()
  if (!modelId) return ''

  if (params.mode === DESIGNER_MODE.VIEW) {
    return `${MODELER_VIEW_PATH}?modelId=${encodeURIComponent(modelId)}`
  }

  if (params.mode === DESIGNER_MODE.TRACE) {
    const procInstId = (params.procInstId ?? '').trim()
    if (!procInstId) return ''
    const idAndInstId = encodeURIComponent(`${procInstId}:${modelId}`)
    return `${SHOW_INST_MODELER_PATH}?modelIdAndInstId=${idAndInstId}`
  }

  return `${MODELER_PATH}?modelId=${encodeURIComponent(modelId)}`
}
