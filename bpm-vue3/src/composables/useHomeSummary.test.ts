import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

const getHomeSummary = vi.fn()

vi.mock('@/api/home', () => ({
  getHomeSummary: (...args: unknown[]) => getHomeSummary(...args)
}))

import {
  HOME_LOAD_ERROR,
  useHomeSummary
} from './useHomeSummary'
import { HOME_SCOPE_STORAGE_KEY } from '@/stores/home'
import type { HomeSummary } from '@/api/types'

const summary: HomeSummary = {
  counts: { todo: 3, started: 12, approved: 9, readTodo: 0, runningInstances: 2, timeoutTotal: 1 },
  timeoutTodos: [
    {
      taskId: 'T1',
      procInstId: 'P1',
      procName: '测试流程',
      busKey: 'BK-1',
      nodeName: '部门领导审批',
      assignee: 'ADMIN',
      systemName: '演示',
      dueDate: '2026-12-18 08:00:00',
      overdueHours: 3
    }
  ],
  charts: {
    bySystem: [{ name: '演示', todo: 3, running: 1, finished: 10 }],
    byProcess: [{ name: '测试流程', count: 11 }],
    trend7d: [{ date: '2026-12-18', started: 2, finished: 1 }],
    timeoutByNode: [{ name: '部门领导审批', count: 1 }]
  },
  canViewAll: true,
  scope: 'mine'
}

const ok = (data: HomeSummary | null) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('useHomeSummary（U-18 首页聚合 / U-21 范围偏好保持）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getHomeSummary.mockResolvedValue(ok(summary))
    // 先清持久化值再建 store，避免用例间读到上一个用例残留的范围
    localStorage.clear()
    setActivePinia(createPinia())
  })

  it('load 成功写入统计/超时/图表并清空错误', async () => {
    const s = useHomeSummary()
    await s.load()

    expect(getHomeSummary).toHaveBeenCalledWith('mine')
    expect(s.summary.value).toStrictEqual(summary)
    expect(s.loading.value).toBe(false)
    expect(s.error.value).toBeNull()
    expect(s.canViewAll.value).toBe(true)
  })

  it('load 业务失败写入中文错误，不覆盖旧数据', async () => {
    const s = useHomeSummary()
    await s.load()
    getHomeSummary.mockResolvedValueOnce(fail('无权查看全局超时待办'))
    await s.load()

    expect(s.error.value).toBe('无权查看全局超时待办')
    expect(s.summary.value).toStrictEqual(summary)
  })

  it('失败无文案时使用兜底提示；data 为空也视为失败', async () => {
    getHomeSummary.mockResolvedValueOnce(fail(''))
    const s = useHomeSummary()
    await s.load()
    expect(s.error.value).toBe(HOME_LOAD_ERROR)

    getHomeSummary.mockResolvedValueOnce(ok(null))
    await s.load()
    expect(s.error.value).toBe(HOME_LOAD_ERROR)
  })

  it('网络异常归一化为中文错误', async () => {
    getHomeSummary.mockRejectedValueOnce(new Error('网络异常'))
    const s = useHomeSummary()
    await s.load()
    expect(s.error.value).toBe('网络异常')
  })

  it('setScope 切换 all 时重新请求并更新 scope', async () => {
    const s = useHomeSummary()
    await s.load()
    await s.setScope('all')
    expect(getHomeSummary).toHaveBeenLastCalledWith('all')
    expect(s.scope.value).toBe('all')
  })

  it('非管理员不能切全局：保持 mine 且不发请求', async () => {
    const s = useHomeSummary()
    await s.load()
    s.summary.value = { ...summary, canViewAll: false }
    await s.setScope('all')
    expect(s.scope.value).toBe('mine')
    expect(getHomeSummary).toHaveBeenCalledTimes(1)
  })

  it('重复点击全局开关时不并发发请求', async () => {
    const s = useHomeSummary()
    await s.load()
    await Promise.all([s.setScope('all'), s.setScope('all')])
    expect(getHomeSummary).toHaveBeenCalledTimes(2)
  })

  it('reset 清空数据与错误，但保留已选的范围偏好', async () => {
    const s = useHomeSummary()
    await s.load()
    await s.setScope('all')
    s.reset()
    expect(s.summary.value).toBeNull()
    expect(s.error.value).toBeNull()
    // scope 属用户偏好，归 store 管，不随页面数据重置
    expect(s.scope.value).toBe('all')
  })

  // ---- U-21：范围偏好跨路由/跨刷新保持 ----

  it('返回首页重新创建 composable 后仍保持全局视图（路由切换不丢）', async () => {
    const first = useHomeSummary()
    await first.load()
    await first.setScope('all')
    expect(first.scope.value).toBe('all')

    // 模拟跳转其他页面再回来：组件销毁重建，composable 重新创建
    const second = useHomeSummary()
    expect(second.scope.value).toBe('all')
    await second.load()
    expect(getHomeSummary).toHaveBeenLastCalledWith('all')
  })

  it('范围持久化到 localStorage，重建应用后可恢复', async () => {
    const s = useHomeSummary()
    await s.load()
    await s.setScope('all')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBe('all')

    // 模拟刷新页面：应用重启，Pinia 实例重建
    setActivePinia(createPinia())
    const after = useHomeSummary()
    expect(after.scope.value).toBe('all')
  })

  it('持久化的全局视图越权时自动降级回仅本人并清除偏好', async () => {
    const s = useHomeSummary()
    await s.load()
    await s.setScope('all')
    expect(s.scope.value).toBe('all')

    // 模拟换账号或权限被收回：后端拒绝全局范围
    getHomeSummary.mockResolvedValueOnce(fail('无权查看全局超时待办'))
    const success = await s.load()

    expect(success).toBe(true)
    expect(s.scope.value).toBe('mine')
    expect(localStorage.getItem(HOME_SCOPE_STORAGE_KEY)).toBe('mine')
    expect(getHomeSummary).toHaveBeenLastCalledWith('mine')
    expect(s.error.value).toBeNull()
  })

  it('非越权失败不做降级，仍按原样报错', async () => {
    const s = useHomeSummary()
    await s.load()
    await s.setScope('all')
    getHomeSummary.mockResolvedValueOnce(fail('服务异常'))
    await s.load()

    expect(s.scope.value).toBe('all')
    expect(s.error.value).toBe('服务异常')
  })

  // ---- U-24：超时统计与列表同源；范围切换竞态修复 ----

  it('超时总数以后端全量计数为准', async () => {
    const s = useHomeSummary()
    await s.load()

    expect(s.timeoutCount.value).toBe(1)
  })

  it('后端全量计数为 0 但列表有数据时，超时数不低于可见条数（防「量是 0、列表有数据」）', async () => {
    const inconsistent = {
      ...summary,
      counts: { ...summary.counts, timeoutTotal: 0 },
      timeoutTodos: [
        summary.timeoutTodos[0],
        { ...summary.timeoutTodos[0], taskId: 'T2' },
        { ...summary.timeoutTodos[0], taskId: 'T3' }
      ]
    }
    getHomeSummary.mockResolvedValueOnce(ok(inconsistent))
    const s = useHomeSummary()
    await s.load()

    expect(s.counts.value.timeoutTotal).toBe(0)
    expect(s.timeoutCount.value).toBe(3)
  })

  it('范围切换时旧范围的响应不会覆盖新范围的数据', async () => {
    const s = useHomeSummary()
    // 先给一个管理员身份，否则 setScope('all') 会被本地权限拦截
    s.summary.value = summary
    const mineSummary = { ...summary, counts: { ...summary.counts, timeoutTotal: 4 } }
    const allSummary = { ...summary, counts: { ...summary.counts, timeoutTotal: 9 } }

    // mine 请求挂起不返回，all 请求先返回
    let resolveMine: (value: unknown) => void = () => undefined
    getHomeSummary.mockImplementation((scope: string) => {
      if (scope === 'mine') {
        return new Promise((resolve) => {
          resolveMine = resolve
        })
      }
      return Promise.resolve(ok(allSummary))
    })

    const pendingMine = s.load()
    await s.setScope('all')

    expect(s.scope.value).toBe('all')
    expect(s.counts.value.timeoutTotal).toBe(9)

    // mine 的迟到响应到达后不得改写页面
    resolveMine(ok(mineSummary))
    await pendingMine

    expect(s.scope.value).toBe('all')
    expect(s.counts.value.timeoutTotal).toBe(9)
  })

  it('切回原范围时复用仍在途的同范围请求，不重复发请求', async () => {
    const s = useHomeSummary()
    s.summary.value = summary
    let resolveMine: (value: unknown) => void = () => undefined
    getHomeSummary.mockImplementation((scope: string) => {
      if (scope === 'mine') {
        return new Promise((resolve) => {
          resolveMine = resolve
        })
      }
      return Promise.resolve(ok(summary))
    })

    const pendingMine = s.load()
    await s.setScope('all')
    // 切回 mine：mine 仍在途，直接复用其结果
    await s.setScope('mine')

    expect(getHomeSummary.mock.calls.map((c) => c[0])).toEqual(['mine', 'all'])

    resolveMine(ok(summary))
    await pendingMine
    expect(s.scope.value).toBe('mine')
  })
})
