import { describe, expect, it } from 'vitest'
import router from './index'
import { NAV_PATH, ROUTE_NAME } from './navigation'

describe('路由表（U-01 任务管理）', () => {
  const cases = [
    { path: NAV_PATH.TASK_STARTED, name: ROUTE_NAME.TASK_STARTED, title: '我的发起' },
    { path: NAV_PATH.TASK_TODO, name: ROUTE_NAME.TASK_TODO, title: '我的待办' },
    { path: NAV_PATH.TASK_DONE, name: ROUTE_NAME.TASK_DONE, title: '我的已办' },
    { path: NAV_PATH.TASK_READ_TODO, name: ROUTE_NAME.TASK_READ_TODO, title: '我的待阅' },
    { path: NAV_PATH.TASK_READ_DONE, name: ROUTE_NAME.TASK_READ_DONE, title: '我的已阅' }
  ]

  it.each(cases)('$path 解析为路由 $name，标题“$title”', ({ path, name, title }) => {
    const resolved = router.resolve(path)
    expect(resolved.name).toBe(name)
    expect(resolved.meta.title).toBe(title)
  })

  it('5 条任务管理路由均为受保护路由（未标记 public）', () => {
    for (const item of cases) {
      expect(router.resolve(item.path).meta.public).toBeUndefined()
    }
  })

  it('原有路由保持不变', () => {
    expect(router.resolve(NAV_PATH.LOGIN).name).toBe(ROUTE_NAME.LOGIN)
    expect(router.resolve(NAV_PATH.LOGIN).meta.public).toBe(true)
    expect(router.resolve(NAV_PATH.MODEL_MANAGE).name).toBe(ROUTE_NAME.MODEL_MANAGE)
    expect(router.resolve(NAV_PATH.PROC_INST_MANAGE).name).toBe(ROUTE_NAME.PROC_INST_MANAGE)
  })
})
