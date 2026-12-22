/**
 * 设计器三态路由参数（edit/view/trace）。
 */
export const DESIGNER_MODE = {
  EDIT: 'edit',
  VIEW: 'view',
  TRACE: 'trace'
} as const

export type DesignerMode = (typeof DESIGNER_MODE)[keyof typeof DESIGNER_MODE]

/** 各态顶部标识文案 */
export const DESIGNER_MODE_LABEL: Record<DesignerMode, string> = {
  edit: '流程设计器',
  view: '查看流程图（只读）',
  trace: '流程实例追踪（只读）'
}

/** 从路由 query 归一化模式：非法/缺省一律回落 edit */
export function resolveDesignerMode(value: unknown): DesignerMode {
  if (value === DESIGNER_MODE.VIEW) return DESIGNER_MODE.VIEW
  if (value === DESIGNER_MODE.TRACE) return DESIGNER_MODE.TRACE
  return DESIGNER_MODE.EDIT
}