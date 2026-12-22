/**
 * 设计器格式与路由（经典设计器已下线，全部进入 bpmn-js 设计器）。
 */
export const DESIGNER_CATEGORY_NEW = 'bpmn2'

/** 设计器路由目标（与 vue-router 的 RouteLocationRaw 兼容） */
export interface DesignerRouteTarget {
  name: 'designer'
  query: Record<string, string>
}

/** 编辑/查看入口统一进入流程设计器 */
export function resolveModelDesignerRoute(
  mode: 'edit' | 'view',
  modelId: string | number,
  category?: string | null
): DesignerRouteTarget {
  void category
  return { name: 'designer', query: { mode, modelId: String(modelId) } }
}

/** 实例追踪入口统一进入流程设计器追踪态 */
export function resolveTraceDesignerRoute(
  procInstId: string,
  modelId: string,
  modelCategory?: string | null
): DesignerRouteTarget {
  void modelCategory
  return { name: 'designer', query: { mode: 'trace', modelId, procInstId } }
}
