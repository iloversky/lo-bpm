import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ApprovedItem, TodoItem } from '@/api/types'

const getProcInfo = vi.fn()
const findHistory = vi.fn()
const routerPush = vi.fn()

vi.mock('@/api/task', () => ({
  getProcInfo: (...args: unknown[]) => getProcInfo(...args),
  findHistory: (...args: unknown[]) => findHistory(...args)
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: routerPush })
}))

import {
  DEFAULT_DETAIL_ERROR,
  DEFAULT_HISTORY_ERROR,
  buildTodoDetailFields,
  useTaskDetail
} from './useTaskDetail'
import { TRACE_MISSING_MODEL_ERROR } from './useProcInstTrace'

const row: TodoItem = {
  taskId: 'T1',
  procInstId: 'PI-1',
  procDefId: 'PD-1',
  procName: '报销流程',
  busKey: 'BX001',
  nodeName: '部门审批',
  assignee: 'ADMIN',
  startUser: 'ZHANGSAN',
  submitUser: 'ADMIN',
  startTime: '2026-12-18 09:00:00.000',
  submitTime: '2026-12-18 09:05:00.123'
}

const detailData = {
  procInstId: 'PI-1',
  procName: '报销流程',
  busKey: 'BX001',
  curNode: '直线领导审批',
  currUser: 'ZHANGSAN',
  startUser: 'ZHANGSAN',
  submitUser: 'ADMIN',
  startTime: '2026-12-18 09:00:00',
  modelId: '10086',
  procDefId: 'PD-1'
}

const ok = (data: unknown) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('buildTodoDetailFields', () => {
  it('详情优先、缺失回退行数据，时间截断到秒', () => {
    const fields = buildTodoDetailFields(row, detailData as never)
    const byLabel = Object.fromEntries(fields.map((f) => [f.label, f.value]))
    expect(byLabel['流程实例号']).toBe('PI-1')
    expect(byLabel['当前节点']).toBe('直线领导审批')
    expect(byLabel['当前处理人']).toBe('ZHANGSAN')
    expect(byLabel['发起时间']).toBe('2026-12-18 09:00:00')
    expect(byLabel['接收时间']).toBe('2026-12-18 09:05:00')
  })

  it('详情为空时全部回退行数据，空字段为空串', () => {
    const fields = buildTodoDetailFields(row, null)
    const byLabel = Object.fromEntries(fields.map((f) => [f.label, f.value]))
    expect(byLabel['当前节点']).toBe('部门审批')
    expect(byLabel['当前处理人']).toBe('ADMIN')

    const empty = buildTodoDetailFields({ taskId: 'T2' }, null)
    const emptyByLabel = Object.fromEntries(empty.map((f) => [f.label, f.value]))
    expect(emptyByLabel['当前节点']).toBe('')
    expect(emptyByLabel['当前处理人']).toBe('')
    expect(emptyByLabel['发起时间']).toBe('-')
  })
})

describe('buildTodoDetailFields（U-09 已办行）', () => {
  const doneRow: ApprovedItem = {
    procInstId: '30094',
    busKey: 'TEST-ENDNODE',
    currNodeName: '已结束',
    currUser: 'ADMIN',
    startUser: 'ADMIN',
    submitUser: 'ADMIN',
    startTime: '2026-12-18 11:09:35.400',
    endTime: '2026-12-18 11:09:54.136'
  }

  it('已办行缺 detail 时回退 currNodeName/currUser，接收时间取结束时间', () => {
    const fields = buildTodoDetailFields(doneRow, null)
    const byLabel = Object.fromEntries(fields.map((f) => [f.label, f.value]))
    expect(byLabel['流程实例号']).toBe('30094')
    expect(byLabel['当前节点']).toBe('已结束')
    expect(byLabel['当前处理人']).toBe('ADMIN')
    expect(byLabel['接收时间']).toBe('2026-12-18 11:09:54')
  })
})

describe('useTaskDetail（U-08 详情抽屉）', () => {
  it('已办行按 procInstId 查详情（taskId 查已完成任务会报 Task Not Exist）', async () => {
    getProcInfo.mockResolvedValue(ok(detailData))
    findHistory.mockResolvedValue(ok([]))
    const doneRow: ApprovedItem = {
      procInstId: '30094',
      currNodeName: '已结束',
      endTime: '2026-12-18 11:09:54.136'
    }
    const s = useTaskDetail()
    await s.open(doneRow)

    expect(getProcInfo).toHaveBeenCalledWith({ procInstId: '30094' })
    expect(findHistory).toHaveBeenCalledWith('30094')
    expect(s.visible.value).toBe(true)
  })

  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('open 并行加载详情与审批历史，填充字段与时间线', async () => {
    getProcInfo.mockResolvedValue(ok(detailData))
    findHistory.mockResolvedValue(
      ok([
        { nodeName: '提交工单', nodeId: 'First', submitUser: 'ADMIN', submitDate: '2026-12-18 09:00:00' },
        { nodeName: '直线领导审批', nodeId: 'Leader', receiveDate: '2026-12-18 09:05:00' }
      ])
    )
    const s = useTaskDetail()
    await s.open(row)

    expect(getProcInfo).toHaveBeenCalledWith({ taskId: 'T1' })
    expect(findHistory).toHaveBeenCalledWith('PI-1')
    expect(s.visible.value).toBe(true)
    expect(s.loading.value).toBe(false)
    expect(s.historyLoading.value).toBe(false)
    expect(s.history.value).toHaveLength(2)
    expect(s.fields.value.find((f) => f.label === '当前节点')?.value).toBe('直线领导审批')
    expect(s.error.value).toBeNull()
    expect(s.historyError.value).toBeNull()
  })

  it('行缺 procInstId 时用详情返回的实例号查历史', async () => {
    getProcInfo.mockResolvedValue(ok(detailData))
    findHistory.mockResolvedValue(ok([]))
    const s = useTaskDetail()
    await s.open({ taskId: 'T1', procInstId: '' })

    expect(findHistory).toHaveBeenCalledWith('PI-1')
  })

  it('详情失败与历史失败分别记录，互不阻断', async () => {
    getProcInfo.mockResolvedValue(fail('无权查看该任务'))
    findHistory.mockResolvedValue(fail(''))
    const s = useTaskDetail()
    await s.open(row)

    expect(s.error.value).toBe('无权查看该任务')
    expect(s.historyError.value).toBe(DEFAULT_HISTORY_ERROR)
    expect(s.loading.value).toBe(false)
    expect(s.historyLoading.value).toBe(false)

    getProcInfo.mockResolvedValue(fail(''))
    s.reset()
    await s.open(row)
    expect(s.error.value).toBe(DEFAULT_DETAIL_ERROR)
  })

  it('网络异常转中文错误不抛出', async () => {
    getProcInfo.mockRejectedValue(new Error('网络异常'))
    findHistory.mockRejectedValue(new Error('历史网络异常'))
    const s = useTaskDetail()
    await s.open(row)

    expect(s.error.value).toBe('网络异常')
    expect(s.historyError.value).toBe('历史网络异常')
  })

  it('modelId 缺失时禁用轨迹并给出中文提示，goTrace 不跳转', async () => {
    getProcInfo.mockResolvedValue(ok({ ...detailData, modelId: null }))
    findHistory.mockResolvedValue(ok([]))
    const s = useTaskDetail()
    await s.open(row)

    expect(s.traceDisabled.value).toBe(true)
    expect(s.traceTip.value).toBe(TRACE_MISSING_MODEL_ERROR)
    expect(s.goTrace()).toBe(false)
    expect(routerPush).not.toHaveBeenCalled()
  })

  it('modelId 存在时 goTrace 跳三态设计器 trace 路由', async () => {
    getProcInfo.mockResolvedValue(ok(detailData))
    findHistory.mockResolvedValue(ok([]))
    const s = useTaskDetail()
    await s.open(row)

    expect(s.traceDisabled.value).toBe(false)
    expect(s.goTrace()).toBe(true)
    expect(routerPush).toHaveBeenCalledWith({
      name: 'designer',
      query: { mode: 'trace', modelId: '10086', procInstId: 'PI-1' }
    })
  })

  it('close 隐藏抽屉，reset 清空数据', async () => {
    getProcInfo.mockResolvedValue(ok(detailData))
    findHistory.mockResolvedValue(ok([]))
    const s = useTaskDetail()
    await s.open(row)
    s.close()
    expect(s.visible.value).toBe(false)
    s.reset()
    expect(s.detail.value).toBeNull()
    expect(s.history.value).toEqual([])
    expect(s.fields.value.length).toBeGreaterThan(0)
  })
})

