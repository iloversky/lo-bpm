import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { TodoItem } from '@/api/types'

// mock API 层：验证 composable 编排顺序与参数组装，不打真实网络
const getProcInfo = vi.fn()
const getNextNodeInfo = vi.fn()
const submitTask = vi.fn()
const listUsers = vi.fn()

vi.mock('@/api/task', () => ({
  getProcInfo: (...args: unknown[]) => getProcInfo(...args),
  getNextNodeInfo: (...args: unknown[]) => getNextNodeInfo(...args),
  submitTask: (...args: unknown[]) => submitTask(...args),
  listUsers: (...args: unknown[]) => listUsers(...args)
}))

import {
  isEndNextNode,
  parseEndNodeIds,
  parseNextNodePreviews,
  parseNextNodes,
  parseNodeParticipants,
  useTaskSubmit
} from './useTaskSubmit'

const row: TodoItem = {
  taskId: 'T1',
  nodeId: 'nodeFallback',
  procDefId: 'PD-fallback',
  procInstId: 'PI-fallback',
  procName: '报销流程'
}

const detailOk = (overrides: Record<string, unknown> = {}) => ({
  ok: true,
  data: {
    procDefId: 'PD-1',
    procInstId: 'PI-1',
    curNodeId: 'nodeLeader,nodeOther',
    ...overrides
  },
  count: 0,
  message: ''
})

const nodesOk = (data: unknown[] = []) => ({ ok: true, data, count: 0, message: '' })
const usersOk = (
  data: unknown[] = [
    { username: 'ADMIN', realname: 'admin' },
    { username: 'ZHANGSAN', realname: '张三' }
  ]
) => ({ ok: true, data, count: data.length, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

const FALLBACK_OPTIONS = [
  { label: 'admin', value: 'ADMIN' },
  { label: '张三', value: 'ZHANGSAN' }
]

describe('parseNodeParticipants', () => {
  it('按节点分组提取 nextUserInfo：value=username、label 优先 realname，节点内去重', () => {
    expect(
      parseNodeParticipants([
        {
          nodeId: 'Dept_Leader',
          nextUserInfo: [
            { username: 'zhangsan', realname: '张三' },
            { username: 'zhangsan', realname: '重复' },
            { username: 'lisi', realname: '李四' }
          ]
        },
        { nodeId: 'Boss', nextUserInfo: [{ username: 'wangwu' }] },
        { nodeId: 'Empty' },
        { nodeId: '' },
        null
      ])
    ).toEqual({
      Dept_Leader: [
        { label: '张三', value: 'zhangsan' },
        { label: '李四', value: 'lisi' }
      ],
      Boss: [{ label: 'wangwu', value: 'wangwu' }],
      Empty: []
    })
  })

  it('空数组或非节点项返回空对象', () => {
    expect(parseNodeParticipants([])).toEqual({})
    expect(parseNodeParticipants([null, undefined, {}])).toEqual({})
  })
})

describe('parseNextNodes', () => {
  it('提取 nodeId/nodeName，value=nodeId，缺 nodeName 用 nodeId，去重保留顺序', () => {
    expect(
      parseNextNodes([
        { nodeId: 'Dept_Leader', nodeName: '部门领导审批' },
        { nodeId: ' Dept_Leader ', nodeName: '重复节点' },
        { nodeId: '', nodeName: '空节点' },
        { nodeId: 'Boss', nodeName: '  ' },
        null
      ])
    ).toEqual([
      { label: '部门领导审批', value: 'Dept_Leader' },
      { label: 'Boss', value: 'Boss' }
    ])
  })

  it('空数组或非节点项返回空数组', () => {
    expect(parseNextNodes([])).toEqual([])
    expect(parseNextNodes([null, undefined, {}])).toEqual([])
  })

  it('结束事件（order<0）统一显示“流程结束”', () => {
    expect(
      parseNextNodes([
        { nodeId: 'Dept_Leader', nodeName: '部门领导审批', order: 1 },
        { nodeId: 'End', nodeName: '节点未命名(End)', order: -1 }
      ])
    ).toEqual([
      { label: '部门领导审批', value: 'Dept_Leader' },
      { label: '流程结束', value: 'End' }
    ])
  })
})

describe('parseNextNodePreviews（多实例/并行节点）', () => {
  it('保留多实例类型、集合/元素变量、基数与节点默认参与人；结束节点标记 isEnd', () => {
    const previews = parseNextNodePreviews([
      {
        nodeId: 'ParallelReview',
        nodeName: '并行会审',
        multi: true,
        multiInstanceType: 'parallel',
        collectionVariable: 'reviewers',
        elementVariable: 'reviewer',
        cardinality: '${reviewers}',
        parallel: true,
        nextUserInfo: [
          { username: 'lisi', realname: '李四' },
          { username: 'zhangsan', realname: '张三' }
        ]
      },
      { nodeId: 'ParallelReview', nodeName: '重复节点' },
      { nodeId: 'Normal', nodeName: '普通审批', multi: false, parallel: false },
      { nodeId: 'End', nodeName: '节点未命名(End)', order: -1 }
    ])
    expect(previews).toEqual([
      {
        nodeId: 'ParallelReview',
        label: '并行会审',
        multi: true,
        multiInstanceType: 'parallel',
        collectionVariable: 'reviewers',
        elementVariable: 'reviewer',
        cardinality: '${reviewers}',
        parallel: true,
        isEnd: false,
        participants: [
          { label: '李四', value: 'lisi' },
          { label: '张三', value: 'zhangsan' }
        ]
      },
      {
        nodeId: 'Normal',
        label: '普通审批',
        multi: false,
        multiInstanceType: null,
        collectionVariable: null,
        elementVariable: null,
        cardinality: null,
        parallel: false,
        isEnd: false,
        participants: []
      },
      {
        nodeId: 'End',
        label: '流程结束',
        multi: false,
        multiInstanceType: null,
        collectionVariable: null,
        elementVariable: null,
        cardinality: null,
        parallel: false,
        isEnd: true,
        participants: []
      }
    ])
  })

  it('顺序多实例类型与固定数字基数解析', () => {
    const previews = parseNextNodePreviews([
      {
        nodeId: 'SeqReview',
        nodeName: '顺序会签',
        multi: true,
        multiInstanceType: 'sequential',
        cardinality: 3
      }
    ])
    expect(previews[0].multiInstanceType).toBe('sequential')
    expect(previews[0].cardinality).toBe('3')
  })
})

describe('结束节点识别', () => {
  it('isEndNextNode 仅 order<0 视为结束节点', () => {
    expect(isEndNextNode({ nodeId: 'End', nodeName: '', order: -1 })).toBe(true)
    expect(isEndNextNode({ nodeId: 'A', nodeName: '', order: 0 })).toBe(false)
    expect(isEndNextNode({ nodeId: 'A', nodeName: '', order: 1 })).toBe(false)
    expect(isEndNextNode({ nodeId: 'A', nodeName: '' })).toBe(false)
    expect(isEndNextNode(null)).toBe(false)
  })

  it('parseEndNodeIds 提取结束节点 nodeId 并去重，忽略非结束节点与空值', () => {
    expect(
      parseEndNodeIds([
        { nodeId: 'Dept_Leader', nodeName: '部门领导审批', order: 1 },
        { nodeId: 'End', nodeName: '节点未命名(End)', order: -1 },
        { nodeId: ' End ', nodeName: '重复' },
        { nodeId: '', order: -1 },
        null
      ])
    ).toEqual(['End'])
    expect(parseEndNodeIds([])).toEqual([])
  })
})

describe('useTaskSubmit.prepare（U-05）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listUsers.mockResolvedValue(usersOk())
  })

  it('先取详情再取候选：解析目标节点与各节点参与人，均有参与人时不加载兜底用户', async () => {
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(
      nodesOk([
        {
          nodeId: 'Dept_Leader',
          nodeName: '部门领导审批',
          nextUserInfo: [{ username: 'zhangsan', realname: '张三' }]
        }
      ])
    )
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(getProcInfo).toHaveBeenCalledWith({ taskId: 'T1' })
    expect(getNextNodeInfo).toHaveBeenCalledWith({
      procDefId: 'PD-1',
      actDefId: 'nodeLeader',
      procInstId: 'PI-1'
    })
    expect(ctx.actDefId).toBe('nodeLeader')
    expect(ctx.procDefId).toBe('PD-1')
    expect(ctx.detailOk).toBe(true)
    expect(ctx.nextNodes).toEqual([{ label: '部门领导审批', value: 'Dept_Leader' }])
    expect(ctx.nextNodePreviews).toHaveLength(1)
    expect(ctx.nextNodePreviews[0]).toMatchObject({
      nodeId: 'Dept_Leader',
      label: '部门领导审批',
      multi: false,
      participants: [{ label: '张三', value: 'zhangsan' }]
    })
    expect(ctx.nodeParticipants).toEqual({
      Dept_Leader: [{ label: '张三', value: 'zhangsan' }]
    })
    expect(ctx.fallbackUsers).toEqual([])
    expect(listUsers).not.toHaveBeenCalled()
    expect(s.preparing.value).toBe(false)
    expect(s.prepareError.value).toBeNull()
  })

  it('详情失败时用列表行兜底、不抛错，记录中文错误', async () => {
    getProcInfo.mockResolvedValue(fail('任务不存在'))
    getNextNodeInfo.mockResolvedValue(nodesOk([]))
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.actDefId).toBe('nodeFallback')
    expect(ctx.procDefId).toBe('PD-fallback')
    expect(ctx.detailOk).toBe(false)
    expect(ctx.nextNodes).toEqual([])
    expect(s.prepareError.value).toBe('任务不存在')
  })

  it('候选接口失败时保留详情、记录错误但不阻断，并加载系统用户兜底', async () => {
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(fail('候选节点查询失败'))
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.detailOk).toBe(true)
    expect(ctx.nextNodes).toEqual([])
    expect(ctx.nodeParticipants).toEqual({})
    expect(ctx.fallbackUsers).toEqual(FALLBACK_OPTIONS)
    expect(listUsers).toHaveBeenCalledTimes(1)
    expect(s.prepareError.value).toBe('候选节点查询失败')
  })

  it('目标节点解析并映射各节点参与人；某节点无参与人时加载系统前 10 用户兜底', async () => {
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(
      nodesOk([
        {
          nodeId: 'Dept_Leader',
          nodeName: '部门领导审批',
          nextUserInfo: [{ username: 'zhangsan', realname: '张三' }]
        },
        { nodeId: 'Dept_Leader', nodeName: '重复节点' },
        { nodeId: '  ', nodeName: '空节点' },
        { nodeId: 'Boss', nodeName: '' }
      ])
    )
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.nextNodes).toEqual([
      { label: '部门领导审批', value: 'Dept_Leader' },
      { label: 'Boss', value: 'Boss' }
    ])
    expect(ctx.nodeParticipants).toEqual({
      Dept_Leader: [{ label: '张三', value: 'zhangsan' }],
      Boss: []
    })
    expect(ctx.fallbackUsers).toEqual(FALLBACK_OPTIONS)
    expect(listUsers).toHaveBeenCalledTimes(1)
  })

  it('兜底用户超过 10 个时只保留前 10 个（去重、label 优先 realname）', async () => {
    const many = Array.from({ length: 12 }, (_, i) => ({
      username: i === 0 ? 'ADMIN' : `U${String(i).padStart(2, '0')}`,
      realname: i === 1 ? '李四' : ''
    }))
    listUsers.mockResolvedValue(usersOk(many))
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(
      nodesOk([{ nodeId: 'Dept_Leader', nodeName: '部门领导审批', nextUserInfo: [] }])
    )
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.fallbackUsers).toHaveLength(10)
    expect(ctx.fallbackUsers[0]).toEqual({ label: 'ADMIN', value: 'ADMIN' })
    expect(ctx.fallbackUsers[1]).toEqual({ label: '李四', value: 'U01' })
  })

  it('兜底用户接口失败时返回空列表，不阻断 prepare', async () => {
    listUsers.mockResolvedValueOnce(fail('查询用户失败'))
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(nodesOk([]))
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.fallbackUsers).toEqual([])
    expect(s.preparing.value).toBe(false)
  })

  it('详情缺 procDefId 时跳过候选查询', async () => {
    getProcInfo.mockResolvedValue(detailOk({ procDefId: '' }))
    const s = useTaskSubmit()
    const ctx = await s.prepare({ ...row, procDefId: '' })
    expect(getNextNodeInfo).not.toHaveBeenCalled()
    expect(ctx.nextNodes).toEqual([])
    expect(ctx.endNodeIds).toEqual([])
  })

  it('目标节点全部为结束节点时不加载兜底用户（流程结束无需处理人）', async () => {
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(
      nodesOk([{ nodeId: 'End', nodeName: '节点未命名(End)', order: -1 }])
    )
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.nextNodes).toEqual([{ label: '流程结束', value: 'End' }])
    expect(ctx.endNodeIds).toEqual(['End'])
    expect(ctx.fallbackUsers).toEqual([])
    expect(listUsers).not.toHaveBeenCalled()
  })

  it('普通节点 + 结束节点并存：仅普通节点无参与人时加载兜底，结束节点不参与判断', async () => {
    getProcInfo.mockResolvedValue(detailOk())
    getNextNodeInfo.mockResolvedValue(
      nodesOk([
        { nodeId: 'End', nodeName: '节点未命名(End)', order: -1 },
        {
          nodeId: 'Dept_Leader',
          nodeName: '部门领导审批',
          order: 1,
          nextUserInfo: [{ username: 'zhangsan', realname: '张三' }]
        }
      ])
    )
    const s = useTaskSubmit()
    const ctx = await s.prepare(row)

    expect(ctx.endNodeIds).toEqual(['End'])
    expect(ctx.nodeParticipants.End).toEqual([])
    expect(ctx.fallbackUsers).toEqual([])
    expect(listUsers).not.toHaveBeenCalled()
  })
})

describe('useTaskSubmit.submit（U-05）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listUsers.mockResolvedValue(usersOk())
  })

  const ctx = {
    actDefId: 'nodeLeader',
    procDefId: 'PD-1',
    procInstId: 'PI-1',
    nextNodes: [] as { label: string; value: string }[],
    nextNodePreviews: [] as import('./useTaskSubmit').NextNodePreview[],
    nodeParticipants: {} as Record<string, { label: string; value: string }[]>,
    fallbackUsers: [] as { label: string; value: string }[],
    endNodeIds: [] as string[],
    detailOk: true
  }

  it('提交走原生 complete：携带 comment/action，不携带 skip/destActDefId，选中处理人时带 nextUser', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    const ok = await s.submit(row, { opinion: '同意', nextUser: 'zhangsan' }, ctx)

    expect(ok).toBe(true)
    expect(submitTask).toHaveBeenCalledWith({
      taskId: 'T1',
      actDefId: 'nodeLeader',
      variables: {
        comment: '同意',
        action: 'Submit',
        nextUser: 'zhangsan'
      }
    })
    expect(submitTask.mock.calls[0][0]).not.toHaveProperty('destActDefId')
    expect(submitTask.mock.calls[0][0].variables).not.toHaveProperty('skip')
    expect(s.submitError.value).toBeNull()
  })

  it('未选处理人时不传 nextUser，仍可提交', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    await s.submit(row, { opinion: '同意' }, ctx)
    const params = submitTask.mock.calls[0][0]
    expect(params.variables).not.toHaveProperty('nextUser')
    expect(params.variables).not.toHaveProperty('skip')
    expect(params).not.toHaveProperty('destActDefId')
  })

  it('业务失败返回 false 并透传中文错误', async () => {
    submitTask.mockResolvedValue(fail('流程已结束，无法提交'))
    const s = useTaskSubmit()
    const ok = await s.submit(row, { opinion: '同意' }, ctx)

    expect(ok).toBe(false)
    expect(s.submitError.value).toBe('流程已结束，无法提交')
  })

  it('D-01：即使传入 targetNodeId 也忽略，不带 skip=1 与 destActDefId（不绕过网关）', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    const ok = await s.submit(
      row,
      { opinion: '同意', nextUser: 'zhangsan', targetNodeId: 'Dept_Leader' },
      { ...ctx, nextNodes: [{ label: '部门领导审批', value: 'Dept_Leader' }] }
    )

    expect(ok).toBe(true)
    expect(submitTask).toHaveBeenCalledWith({
      taskId: 'T1',
      actDefId: 'nodeLeader',
      variables: {
        comment: '同意',
        action: 'Submit',
        nextUser: 'zhangsan'
      }
    })
    expect(submitTask.mock.calls[0][0]).not.toHaveProperty('destActDefId')
    expect(submitTask.mock.calls[0][0].variables).not.toHaveProperty('skip')
    expect(s.submitError.value).toBeNull()
  })

  it('D-01：存在下一节点预览但未选择目标节点时仍走原生提交，不本地拦截', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    const ok = await s.submit(row, { opinion: '同意' }, {
      ...ctx,
      nextNodes: [
        { label: '节点A', value: 'A' },
        { label: '节点B', value: 'B' }
      ]
    })

    expect(ok).toBe(true)
    expect(submitTask).toHaveBeenCalledTimes(1)
    expect(submitTask.mock.calls[0][0]).not.toHaveProperty('destActDefId')
    expect(submitTask.mock.calls[0][0].variables).not.toHaveProperty('skip')
  })

  it('网络异常兜底错误文案', async () => {
    submitTask.mockRejectedValue(new Error('网络断开'))
    const s = useTaskSubmit()
    const ok = await s.submit(row, { opinion: '同意' }, ctx)

    expect(ok).toBe(false)
    expect(s.submitError.value).toBe('网络断开')
  })

  it('提交中重复调用直接返回 false', async () => {
    let resolveFirst: (v: unknown) => void = () => {}
    submitTask.mockImplementation(() => new Promise((r) => { resolveFirst = r }))
    const s = useTaskSubmit()
    const p1 = s.submit(row, { opinion: 'x' }, ctx)
    const p2 = await s.submit(row, { opinion: 'y' }, ctx)
    expect(p2).toBe(false)
    expect(submitTask).toHaveBeenCalledTimes(1)
    resolveFirst({ ok: true, data: null, count: 0, message: '' })
    await p1
  })

  it('按节点提交处理人：nextAssignments 原样透传；单节点单人兼容带 nextUser', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    const ok = await s.submit(
      row,
      { opinion: '同意', nextAssignments: [{ nodeId: 'Dept_Leader', users: ['LISI'] }] },
      ctx
    )
    expect(ok).toBe(true)
    expect(submitTask.mock.calls[0][0].variables).toEqual({
      comment: '同意',
      action: 'Submit',
      nextAssignments: [{ nodeId: 'Dept_Leader', users: ['LISI'] }],
      nextUser: 'LISI'
    })
  })

  it('多实例多人/并行多节点提交：带 nextAssignments，不带旧 nextUser', async () => {
    submitTask.mockResolvedValue({ ok: true, data: null, count: 0, message: '' })
    const s = useTaskSubmit()
    await s.submit(
      row,
      {
        opinion: '同意',
        nextAssignments: [
          { nodeId: 'ParallelReview', users: ['LISI', 'ZHANGSAN'] },
          { nodeId: 'Archive', users: ['WANGWU'] }
        ]
      },
      ctx
    )
    const variables = submitTask.mock.calls[0][0].variables
    expect(variables.nextAssignments).toEqual([
      { nodeId: 'ParallelReview', users: ['LISI', 'ZHANGSAN'] },
      { nodeId: 'Archive', users: ['WANGWU'] }
    ])
    expect(variables).not.toHaveProperty('nextUser')
  })
})
