import { describe, expect, it, vi } from 'vitest'
import {
  MENU_GROUP_KEY,
  MENU_ITEMS,
  NAV_PATH,
  ROUTE_NAME,
  SYSTEM_CONFIG_MENU_ITEMS,
  TASK_MENU_ITEMS,
  flattenMenuItems,
  resolveNavigation,
  type NavigationContext
} from './navigation'

function ctx(overrides: Partial<NavigationContext> = {}): NavigationContext {
  return {
    isPublic: false,
    isAuthenticated: false,
    restoreSession: vi.fn().mockResolvedValue(false),
    ...overrides
  }
}

describe('resolveNavigation 导航决策', () => {
  it('公开页面未登录 → 放行', async () => {
    const restoreSession = vi.fn()
    const decision = await resolveNavigation(ctx({ isPublic: true, restoreSession }))
    expect(decision).toEqual({ action: 'allow' })
    expect(restoreSession).not.toHaveBeenCalled()
  })

  it('公开页面已登录 → 重定向首页', async () => {
    const decision = await resolveNavigation(ctx({ isPublic: true, isAuthenticated: true }))
    expect(decision).toEqual({ action: 'redirect', path: NAV_PATH.HOME })
  })

  it('受保护页面已登录 → 放行且不探测 Session', async () => {
    const restoreSession = vi.fn()
    const decision = await resolveNavigation(ctx({ isAuthenticated: true, restoreSession }))
    expect(decision).toEqual({ action: 'allow' })
    expect(restoreSession).not.toHaveBeenCalled()
  })

  it('受保护页面未登录但 Session 有效 → 恢复后放行', async () => {
    const decision = await resolveNavigation(ctx({ restoreSession: vi.fn().mockResolvedValue(true) }))
    expect(decision).toEqual({ action: 'allow' })
  })

  it('受保护页面未登录且 Session 失效 → 跳登录页', async () => {
    const decision = await resolveNavigation(ctx({ restoreSession: vi.fn().mockResolvedValue(false) }))
    expect(decision).toEqual({ action: 'redirect', path: NAV_PATH.LOGIN })
  })
})

describe('菜单与路由常量', () => {
  it('一级菜单依次为工作台/流程定义/流程实例/任务中心/系统设置，系统设置位于最后', () => {
    expect(MENU_ITEMS.map((item) => item.key)).toEqual([
      ROUTE_NAME.HOME,
      ROUTE_NAME.MODEL_MANAGE,
      ROUTE_NAME.PROC_INST_MANAGE,
      MENU_GROUP_KEY.TASK_MANAGE,
      MENU_GROUP_KEY.SYSTEM_SETTINGS
    ])
    expect(MENU_ITEMS.some((item) => item.key === ROUTE_NAME.SYSTEM_CONFIG)).toBe(false)
    expect(MENU_ITEMS.some((item) => item.key === ROUTE_NAME.DESIGNER)).toBe(false)
    expect(MENU_ITEMS[0].label).toBe('工作台')
    expect(MENU_ITEMS[0].path).toBe(NAV_PATH.HOME)
    expect(MENU_ITEMS[1].label).toBe('流程定义')
    expect(MENU_ITEMS[2].label).toBe('流程实例')
    const taskGroup = MENU_ITEMS.find((item) => item.key === MENU_GROUP_KEY.TASK_MANAGE)
    expect(taskGroup?.label).toBe('任务中心')
    expect(taskGroup?.path).toBeUndefined()
    expect(taskGroup?.children).toBe(TASK_MENU_ITEMS)
    const systemGroup = MENU_ITEMS[MENU_ITEMS.length - 1]
    expect(systemGroup.label).toBe('系统设置')
    expect(systemGroup.path).toBeUndefined()
    expect(systemGroup.children).toBe(SYSTEM_CONFIG_MENU_ITEMS)
  })

  it('系统设置包含系统注册与系统接入二级菜单', () => {
    expect(SYSTEM_CONFIG_MENU_ITEMS.map((item) => item.label)).toEqual([
      '系统注册',
      '系统接入',
      '消息通知',
      '超时配置',
      '待办推送',
      '人员组织接口',
      '待办代理',
      '参数配置'
    ])
    expect(SYSTEM_CONFIG_MENU_ITEMS.map((item) => item.path)).toEqual([
      '/system-config/system-categories',
      '/system-config/systems',
      '/system-config/notify',
      '/system-config/timeout',
      '/system-config/todo',
      '/system-config/identity',
      '/system-config/agent',
      '/system-config/config'
    ])
  })

  it('任务中心包含 5 个二级菜单：我的发起/待办/已办/待阅/已阅', () => {
    expect(TASK_MENU_ITEMS.map((item) => item.key)).toEqual([
      ROUTE_NAME.TASK_STARTED,
      ROUTE_NAME.TASK_TODO,
      ROUTE_NAME.TASK_DONE,
      ROUTE_NAME.TASK_READ_TODO,
      ROUTE_NAME.TASK_READ_DONE
    ])
    expect(TASK_MENU_ITEMS.map((item) => item.label)).toEqual([
      '我的发起',
      '我的待办',
      '我的已办',
      '我的待阅',
      '我的已阅'
    ])
    expect(TASK_MENU_ITEMS.map((item) => item.path)).toEqual([
      NAV_PATH.TASK_STARTED,
      NAV_PATH.TASK_TODO,
      NAV_PATH.TASK_DONE,
      NAV_PATH.TASK_READ_TODO,
      NAV_PATH.TASK_READ_DONE
    ])
    expect(NAV_PATH.TASK_STARTED).toBe('/task/started')
    expect(NAV_PATH.TASK_TODO).toBe('/task/todo')
    expect(NAV_PATH.TASK_DONE).toBe('/task/done')
    expect(NAV_PATH.TASK_READ_TODO).toBe('/task/read-todo')
    expect(NAV_PATH.TASK_READ_DONE).toBe('/task/read-done')
  })

  it('展平后仅保留 16 个叶子菜单且路径唯一、均以 / 开头', () => {
    const leaves = flattenMenuItems()
    expect(leaves).toHaveLength(16)
    expect(leaves.every((item) => typeof item.path === 'string' && item.path.startsWith('/'))).toBe(
      true
    )
    expect(new Set(leaves.map((item) => item.path)).size).toBe(leaves.length)
  })
})
