import { DESIGNER_MODE, resolveDesignerMode, type DesignerMode } from './designerUrl'

/** 流程设计器路由路径 */
export const DESIGNER_PATH = '/designer'

/** 设计器三态参数（edit/view/trace） */
export interface DesignerQuery {
  mode: DesignerMode
  modelId: string
  procInstId: string
}

/** 读取单值 query（数组取首项，非字符串归空） */
function readQueryValue(value: unknown): string {
  if (typeof value === 'string') {
    return value.trim()
  }
  if (Array.isArray(value) && typeof value[0] === 'string') {
    return value[0].trim()
  }
  return ''
}

/**
 * 解析流程设计器路由 query。
 *
 * <p>mode 归一化复用设计器规则（非法/缺省回落 edit），
 * modelId/procInstId 去空白；不会因参数缺失抛错，由页面展示占位提示。</p>
 */
export function parseDesignerQuery(query: Record<string, unknown> | undefined | null): DesignerQuery {
  const source = query ?? {}
  return {
    mode: resolveDesignerMode(source.mode),
    modelId: readQueryValue(source.modelId),
    procInstId: readQueryValue(source.procInstId)
  }
}

/** 构造流程设计器路由地址（空字段不写入 query） */
export function buildDesignerPath(params: Partial<DesignerQuery>): string {
  const mode = params.mode ?? DESIGNER_MODE.EDIT
  const parts: string[] = [`mode=${encodeURIComponent(mode)}`]
  if (params.modelId && params.modelId.trim()) {
    parts.push(`modelId=${encodeURIComponent(params.modelId.trim())}`)
  }
  if (params.procInstId && params.procInstId.trim()) {
    parts.push(`procInstId=${encodeURIComponent(params.procInstId.trim())}`)
  }
  return `${DESIGNER_PATH}?${parts.join('&')}`
}

export type { DesignerMode }