/**
 * 路由导航常量与纯函数（T-08）。
 * 守卫判断逻辑抽离为纯函数，便于 Vitest 不依赖 router/pinia 实例直接单测。
 */

/** 路由名称常量（避免散落魔法字符串） */
export const ROUTE_NAME = {
  LOGIN: 'login',
  HOME: 'home',
  MODEL_MANAGE: 'model-manage',
  PROC_INST_MANAGE: 'proc-inst-manage',
  /** 系统设置旧入口（重定向到业务系统与凭证） */
  SYSTEM_CONFIG: 'system-config',
  /** 系统设置二级菜单 */
  SYSTEM_CONFIG_SYSTEM_CATEGORIES: 'system-config-system-categories',
  SYSTEM_CONFIG_SYSTEMS: 'system-config-systems',
  SYSTEM_CONFIG_CONFIG: 'system-config-config',
  SYSTEM_CONFIG_NOTIFY: 'system-config-notify',
  SYSTEM_CONFIG_TIMEOUT: 'system-config-timeout',
  SYSTEM_CONFIG_TODO: 'system-config-todo',
  SYSTEM_CONFIG_IDENTITY: 'system-config-identity',
  SYSTEM_CONFIG_AGENT: 'system-config-agent',
  DESIGNER: 'designer',
  /** 任务管理二级路由（U-01） */
  TASK_STARTED: 'task-started',
  TASK_TODO: 'task-todo',
  TASK_DONE: 'task-done',
  TASK_READ_TODO: 'task-read-todo',
  TASK_READ_DONE: 'task-read-done'
} as const

/** 页面路径常量 */
export const NAV_PATH = {
  LOGIN: '/login',
  HOME: '/home',
  MODEL_MANAGE: '/model-manage',
  PROC_INST_MANAGE: '/proc-inst-manage',
  SYSTEM_CONFIG: '/system-config',
  /** 系统设置二级菜单路径 */
  SYSTEM_CONFIG_SYSTEM_CATEGORIES: '/system-config/system-categories',
  SYSTEM_CONFIG_SYSTEMS: '/system-config/systems',
  SYSTEM_CONFIG_CONFIG: '/system-config/config',
  SYSTEM_CONFIG_NOTIFY: '/system-config/notify',
  SYSTEM_CONFIG_TIMEOUT: '/system-config/timeout',
  SYSTEM_CONFIG_TODO: '/system-config/todo',
  SYSTEM_CONFIG_IDENTITY: '/system-config/identity',
  SYSTEM_CONFIG_AGENT: '/system-config/agent',
  DESIGNER: '/designer',
  /** 任务管理二级页面路径（U-01） */
  TASK_STARTED: '/task/started',
  TASK_TODO: '/task/todo',
  TASK_DONE: '/task/done',
  TASK_READ_TODO: '/task/read-todo',
  TASK_READ_DONE: '/task/read-done'
} as const

/** 一级分组菜单 key（无独立页面，仅承载二级菜单展开） */
export const MENU_GROUP_KEY = {
  TASK_MANAGE: 'task-manage',
  SYSTEM_SETTINGS: 'system-settings'
} as const

/** 侧栏菜单项（支持一级分组 + 二级子菜单） */
export interface MenuItem {
  key: string
  label: string
  /** 叶子菜单的跳转路径；分组菜单不填 */
  path?: string
  /** 二级菜单项（如「任务管理」下的 5 个页面） */
  children?: readonly MenuItem[]
}

/** 任务管理二级菜单（U-01），顺序：我的发起 / 我的待办 / 我的已办 / 我的待阅 / 我的已阅 */
export const TASK_MENU_ITEMS: readonly MenuItem[] = [
  { key: ROUTE_NAME.TASK_STARTED, label: '我的发起', path: NAV_PATH.TASK_STARTED },
  { key: ROUTE_NAME.TASK_TODO, label: '我的待办', path: NAV_PATH.TASK_TODO },
  { key: ROUTE_NAME.TASK_DONE, label: '我的已办', path: NAV_PATH.TASK_DONE },
  { key: ROUTE_NAME.TASK_READ_TODO, label: '我的待阅', path: NAV_PATH.TASK_READ_TODO },
  { key: ROUTE_NAME.TASK_READ_DONE, label: '我的已阅', path: NAV_PATH.TASK_READ_DONE }
]

/** 系统设置二级菜单（原系统配置页 7 个 Tab + 引擎系统别管理），顺序：系统别管理 / 业务系统与凭证 / 配置中心 / 待办通知 / 超时与工作日历 / 统一待办 / 外部人员接口 / 代理配置 */
export const SYSTEM_CONFIG_MENU_ITEMS: readonly MenuItem[] = [
  { key: ROUTE_NAME.SYSTEM_CONFIG_SYSTEM_CATEGORIES, label: '系统别管理', path: NAV_PATH.SYSTEM_CONFIG_SYSTEM_CATEGORIES },
  { key: ROUTE_NAME.SYSTEM_CONFIG_SYSTEMS, label: '业务系统与凭证', path: NAV_PATH.SYSTEM_CONFIG_SYSTEMS },
  { key: ROUTE_NAME.SYSTEM_CONFIG_CONFIG, label: '配置中心', path: NAV_PATH.SYSTEM_CONFIG_CONFIG },
  { key: ROUTE_NAME.SYSTEM_CONFIG_NOTIFY, label: '待办通知', path: NAV_PATH.SYSTEM_CONFIG_NOTIFY },
  { key: ROUTE_NAME.SYSTEM_CONFIG_TIMEOUT, label: '超时与工作日历', path: NAV_PATH.SYSTEM_CONFIG_TIMEOUT },
  { key: ROUTE_NAME.SYSTEM_CONFIG_TODO, label: '统一待办', path: NAV_PATH.SYSTEM_CONFIG_TODO },
  { key: ROUTE_NAME.SYSTEM_CONFIG_IDENTITY, label: '外部人员接口', path: NAV_PATH.SYSTEM_CONFIG_IDENTITY },
  { key: ROUTE_NAME.SYSTEM_CONFIG_AGENT, label: '代理配置', path: NAV_PATH.SYSTEM_CONFIG_AGENT }
]

/** 左侧菜单配置：驾驶舱 + 流程定义管理 + 流程实例管理 + 任务管理（二级 5 项）+ 系统设置（二级 7 项）
 *  P3 D-21 起新版设计器入口融合进「流程定义管理」列表（新增/编辑/查看按格式分流），不再保留独立内测菜单 */
export const MENU_ITEMS: readonly MenuItem[] = [
  { key: ROUTE_NAME.HOME, label: '驾驶舱', path: NAV_PATH.HOME },
  { key: ROUTE_NAME.MODEL_MANAGE, label: '流程定义管理', path: NAV_PATH.MODEL_MANAGE },
  { key: ROUTE_NAME.PROC_INST_MANAGE, label: '流程实例管理', path: NAV_PATH.PROC_INST_MANAGE },
  {
    key: MENU_GROUP_KEY.TASK_MANAGE,
    label: '任务管理',
    children: TASK_MENU_ITEMS
  },
  {
    key: MENU_GROUP_KEY.SYSTEM_SETTINGS,
    label: '系统设置',
    children: SYSTEM_CONFIG_MENU_ITEMS
  }
]

/**
 * 展平菜单树为叶子菜单（仅可跳转项）。
 *
 * <p>用于激活态、面包屑标题与菜单点击后的路由跳转查找，避免页面层重复写递归。</p>
 */
export function flattenMenuItems(items: readonly MenuItem[] = MENU_ITEMS): MenuItem[] {
  return items.flatMap((item) =>
    item.children?.length ? flattenMenuItems(item.children) : [item]
  )
}

/** 守卫判断所需的最小上下文（由调用方从 router/pinia 组装） */
export interface NavigationContext {
  /** 目标路径是否为公开页面（如 /login） */
  isPublic: boolean
  /** 本地是否已有登录态 */
  isAuthenticated: boolean
  /** 尝试恢复会话（探测后端 Session），返回是否有效 */
  restoreSession: () => Promise<boolean>
}

/** 守卫决策：放行或重定向到指定路径 */
export type NavigationDecision =
  | { action: 'allow' }
  | { action: 'redirect'; path: string }

/**
 * 纯函数：解析一次导航的放行/重定向决策。
 *
 * 规则：
 * 1. 公开页（/login）：已登录 → 跳首页；未登录 → 放行。
 * 2. 受保护页：已登录 → 放行；未登录 → 尝试恢复 Session，成功放行、失败跳登录页。
 */
export async function resolveNavigation(ctx: NavigationContext): Promise<NavigationDecision> {
  if (ctx.isPublic) {
    return ctx.isAuthenticated
      ? { action: 'redirect', path: NAV_PATH.HOME }
      : { action: 'allow' }
  }

  if (ctx.isAuthenticated) {
    return { action: 'allow' }
  }

  const restored = await ctx.restoreSession()
  return restored ? { action: 'allow' } : { action: 'redirect', path: NAV_PATH.LOGIN }
}
