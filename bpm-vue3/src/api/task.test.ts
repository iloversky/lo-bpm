import { beforeEach, describe, expect, it, vi } from 'vitest'

/** mock 请求层：仅验证 task.ts 委托调用与参数构造，不真正发请求 */
vi.mock('@/utils/request', () => ({
  requestRaw: vi.fn()
}))

/** mock 登录态：验证 C-04 userName 取登录名 */
const mockedUsername = vi.fn(() => 'ADMIN')
vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ username: mockedUsername() })
}))

import { requestRaw } from '@/utils/request'
import {
  TASK_DEFAULT_ERROR,
  TASK_ENDPOINTS,
  assignTask,
  backTask,
  consultResolve,
  consultTask,
  findHistory,
  getNextNodeInfo,
  getPreNodeInfo,
  getProcInfo,
  listAgents,
  listApproved,
  listProcessDefs,
  listMyApproved,
  listMyReadDone,
  listMyReadTodo,
  listMyStarted,
  listTodo,
  listUsers,
  markRead,
  normalizeTaskResponse,
  queryTodo,
  recallTask,
  resetTaskUserNameProvider,
  setTaskUserNameProvider,
  startProc,
  stringifyVariables,
  submitTask,
  taskAssign,
  terminateProc,
  terminateStarted,
  toVariablesObject
} from './task'

const mockedRaw = vi.mocked(requestRaw)

/** 让 requestRaw 返回指定原始响应体 */
function mockResponse(data: unknown): void {
  mockedRaw.mockResolvedValueOnce({ data } as Awaited<ReturnType<typeof requestRaw>>)
}

/** 取出 GET 请求的 params */
function getParams(call = 0): Record<string, unknown> {
  const config = mockedRaw.mock.calls[call][0]
  expect(config.method).toBe('GET')
  return config.params as Record<string, unknown>
}

/** 取出 POST 请求的 JSON body */
function getBody(call = 0): Record<string, unknown> {
  const config = mockedRaw.mock.calls[call][0]
  expect(config.method).toBe('POST')
  expect(config.headers).toBeUndefined()
  return config.data as Record<string, unknown>
}

beforeEach(() => {
  vi.clearAllMocks()
  mockedUsername.mockReturnValue('ADMIN')
  resetTaskUserNameProvider()
})

describe('normalizeTaskResponse 响应归一化', () => {
  it('识别 state:S/F 并提取顶层 count 与中文 message', () => {
    const ok = normalizeTaskResponse<unknown[]>({
      state: 'S',
      count: '2',
      data: [{ id: 1 }, { id: 2 }],
      message: ''
    })
    expect(ok).toEqual({ ok: true, data: [{ id: 1 }, { id: 2 }], count: 2, message: '' })

    const fail = normalizeTaskResponse({ state: 'F', message: 'Recall Failed: 下一环节已处理' })
    expect(fail.ok).toBe(false)
    expect(fail.data).toBeNull()
    expect(fail.message).toBe('Recall Failed: 下一环节已处理')
    expect(fail.count).toBe(0)
  })

  it('兼容 success/error 与 success 布尔标记', () => {
    expect(normalizeTaskResponse({ state: 'success', data: 'ok' }).ok).toBe(true)
    expect(normalizeTaskResponse({ state: 'ERROR', data: null, msg: '出错啦' })).toEqual({
      ok: false,
      data: null,
      count: 0,
      message: '出错啦'
    })
    expect(normalizeTaskResponse({ success: true, data: 1 }).ok).toBe(true)
    expect(normalizeTaskResponse({ success: false, resMsg: '失败原因' }).ok).toBe(false)
  })

  it('识别新 Result code 与裸数据（数组取长度作为 count）', () => {
    expect(normalizeTaskResponse({ code: 0, data: { list: [1, 2], total: 9 }, message: '' })).toEqual({
      ok: true,
      data: { list: [1, 2], total: 9 },
      count: 9,
      message: ''
    })
    expect(normalizeTaskResponse({ code: 1, data: null, message: '参数校验失败' }).ok).toBe(false)
    expect(normalizeTaskResponse([1, 2, 3])).toEqual({ ok: true, data: [1, 2, 3], count: 3, message: '' })
    expect(normalizeTaskResponse('success')).toEqual({ ok: true, data: 'success', count: 0, message: '' })
  })

  it('null/undefined 视为空成功；未知 state 保守判失败并回填兜底文案', () => {
    expect(normalizeTaskResponse(null)).toEqual({ ok: true, data: null, count: 0, message: '' })
    expect(normalizeTaskResponse(undefined)).toEqual({ ok: true, data: null, count: 0, message: '' })
    const unknown = normalizeTaskResponse({ state: '???' })
    expect(unknown.ok).toBe(false)
    expect(unknown.message).toBe(TASK_DEFAULT_ERROR)
  })

  it('count 优先顶层、其次 data.total，非法值归零', () => {
    expect(normalizeTaskResponse({ state: 'S', count: 7, data: { total: 99 } }).count).toBe(7)
    expect(normalizeTaskResponse({ state: 'S', data: { total: '12' } }).count).toBe(12)
    expect(normalizeTaskResponse({ state: 'S', count: 'abc', data: [] }).count).toBe(0)
  })
})

describe('variables 工具', () => {
  it('对象序列化为 JSON 字符串', () => {
    expect(stringifyVariables({ pageNo: 1, pageSize: 10, busKey: 'B001' })).toBe(
      '{"pageNo":1,"pageSize":10,"busKey":"B001"}'
    )
  })

  it('字符串原样透传，空值回填 {}', () => {
    expect(stringifyVariables('{"comment":"同意"}')).toBe('{"comment":"同意"}')
    expect(stringifyVariables()).toBe('{}')
    expect(stringifyVariables('')).toBe('{}')
    expect(stringifyVariables({})).toBe('{}')
  })

  it('toVariablesObject 统一返回对象', () => {
    expect(toVariablesObject({ comment: '同意' })).toEqual({ comment: '同意' })
    expect(toVariablesObject('{"nextUser":"LISI"}')).toEqual({ nextUser: 'LISI' })
    expect(toVariablesObject('bad json')).toEqual({})
    expect(toVariablesObject()).toEqual({})
  })
})

describe('username 注入（当前处理人）', () => {
  it('默认取 authStore.username', async () => {
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listTodo({ pageNo: 1, pageSize: 10 })
    expect(getParams().username).toBe('ADMIN')
  })

  it('显式 userName 优先于默认值', async () => {
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listTodo({ userName: 'AGENT_X' })
    expect(getParams().username).toBe('AGENT_X')
  })

  it('可注入自定义 provider 并在 reset 后恢复默认', async () => {
    setTaskUserNameProvider(() => 'TEST_USER')
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listTodo()
    expect(getParams().username).toBe('TEST_USER')

    resetTaskUserNameProvider()
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listTodo()
    expect(getParams(1).username).toBe('ADMIN')
  })
})

describe('统一 /api/v1/flow/** 接口请求参数', () => {
  it('listTodo：GET /api/v1/flow/tasks，分页与筛选走 query', async () => {
    mockResponse({ code: 0, data: { list: [{ taskId: 't1' }], total: 1 } })
    const result = await listTodo({ procDefId: 'PD1', busKey: 'B001', pageNo: 2, pageSize: 20 })

    expect(getParams()).toMatchObject({
      username: 'ADMIN',
      procDefId: 'PD1',
      busKey: 'B001',
      pageNum: 2,
      pageSize: 20
    })
    expect(result).toEqual({
      ok: true,
      data: { list: [{ taskId: 't1' }], total: 1 },
      count: 1,
      message: ''
    })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.TODO)
  })

  it('queryTodo：GET /api/v1/flow/tasks/pending，仅传 username', async () => {
    mockResponse({ code: 0, data: [] })
    await queryTodo()
    expect(getParams()).toEqual({ username: 'ADMIN' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.QUERY_TODO)
  })

  it('getProcInfo：按 taskId 或 procInstId 选择 REST 路径', async () => {
    mockResponse({ code: 0, data: { procInstId: '5032' } })
    await getProcInfo({ taskId: 't9' })
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/tasks/t9')
    expect(getParams(0)).toEqual({ username: 'ADMIN' })

    mockResponse({ code: 0, data: { procInstId: '5032' } })
    await getProcInfo({ procInstId: '5032' })
    expect(mockedRaw.mock.calls[1][0].url).toBe('/api/v1/flow/process-instances/5032')
    expect(getParams(1)).toEqual({ username: 'ADMIN' })
  })

  it('startProc：POST JSON body，variables 直接为对象', async () => {
    mockResponse({ code: 0, data: { procInstId: '6001' } })
    await startProc({
      procDefId: 'PROC_DEMO:1:5004',
      busKey: 'B002',
      destActDefId: 'sid-start',
      variables: { amount: 100, applicant: 'ADMIN' }
    })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.START_PROC)
    expect(getBody()).toEqual({
      procDefId: 'PROC_DEMO:1:5004',
      busKey: 'B002',
      startNodeId: 'sid-start',
      username: 'ADMIN',
      variables: { amount: 100, applicant: 'ADMIN' }
    })
  })

  it('submitTask：POST /tasks/{id}/submit JSON body', async () => {
    mockResponse({ code: 0, data: null })
    await submitTask({
      taskId: 't1',
      actDefId: 'sid-1',
      destActDefId: 'sid-2',
      variables: { comment: '同意', nextUser: 'ZHANGSAN', action: '' }
    })
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/tasks/t1/submit')
    expect(getBody()).toEqual({
      actDefId: 'sid-1',
      destinationNodeId: 'sid-2',
      username: 'ADMIN',
      variables: { comment: '同意', nextUser: 'ZHANGSAN', action: '' }
    })
  })

  it('backTask：POST /tasks/{id}/back JSON body', async () => {
    mockResponse({ code: 0, data: null })
    await backTask({ taskId: 't1', nextNodeId: 'sid-prev', variables: { comment: '退回补充' } })
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/tasks/t1/back')
    expect(getBody()).toEqual({
      targetNodeId: 'sid-prev',
      username: 'ADMIN',
      variables: { comment: '退回补充' }
    })
  })

  it('getPreNodeInfo / getNextNodeInfo：新 REST 路径', async () => {
    mockResponse({ code: 0, data: [] })
    await getPreNodeInfo('t1')
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/tasks/t1/previous-nodes')

    mockResponse({ code: 0, data: [] })
    await getNextNodeInfo({ procDefId: 'PD1', actDefId: 'sid-1', procInstId: '5032' })
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.NEXT_NODE_INFO)
    expect(getBody(1)).toEqual({
      procDefId: 'PD1',
      actDefId: 'sid-1',
      procInstId: '5032',
      username: 'ADMIN',
      variables: {}
    })
  })

  it('assignTask / consultTask / consultResolve / taskAssign 参数各自正确', async () => {
    mockResponse({ code: 0, data: null })
    await assignTask({ procInstId: '5032', taskId: 't1', variables: { nextUser: 'LISI' } })
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/tasks/t1/assign')
    expect(getBody(0)).toEqual({
      procInstId: '5032',
      username: 'ADMIN',
      variables: { nextUser: 'LISI' }
    })

    mockResponse({ code: 0, data: null })
    await consultTask({ procInstId: '5032', taskId: 't1', variables: { nextUser: 'WANGWU' } })
    expect(mockedRaw.mock.calls[1][0].url).toBe('/api/v1/flow/tasks/t1/delegate')
    expect(getBody(1)).toEqual({
      procInstId: '5032',
      username: 'ADMIN',
      variables: { nextUser: 'WANGWU' }
    })

    mockResponse({ code: 0, data: null })
    await consultResolve({ taskId: 't1', variables: { comment: '已处理' } })
    expect(mockedRaw.mock.calls[2][0].url).toBe('/api/v1/flow/tasks/t1/delegate-complete')
    expect(getBody(2)).toEqual({ username: 'ADMIN', variables: { comment: '已处理' } })

    mockResponse({ code: 0, data: true })
    await taskAssign({ procInstId: '5032', taskId: 't1', userToId: 'ZHAOLIU' })
    expect(mockedRaw.mock.calls[3][0].url).toBe('/api/v1/flow/tasks/t1/transfer')
    expect(getBody(3)).toEqual({ procInstId: '5032', targetUserId: 'ZHAOLIU' })

    mockResponse({ code: 0, data: true })
    await taskAssign({ procInstId: '5032', userToId: 'ZHAOLIU' })
    expect(mockedRaw.mock.calls[4][0].url).toBe('/api/v1/flow/process-instances/5032/transfer')
  })

  it('terminateProc：POST /process-instances/{id}/terminate JSON body', async () => {
    mockResponse({ code: 0, data: null })
    await terminateProc({ procInstId: '5032', taskId: 't1', reason: '重复发起' })
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/process-instances/5032/terminate')
    expect(getBody()).toEqual({ taskId: 't1', reason: '重复发起', username: 'ADMIN' })
  })

  it('listApproved：GET /api/v1/flow/tasks/approved，分页与筛选走 query', async () => {
    mockResponse({ code: 0, data: { list: [], total: 5 } })
    await listApproved({ busKey: 'B003', flowStatus: '1', pageNo: 3, pageSize: 5 })
    expect(getParams()).toMatchObject({
      username: 'ADMIN',
      busKey: 'B003',
      flowStatus: '1',
      pageNum: 3,
      pageSize: 5
    })
  })

  it('findHistory / listAgents：GET 历史与代理人', async () => {
    mockResponse({ code: 0, data: [] })
    await findHistory('5032')
    expect(mockedRaw.mock.calls[0][0].url).toBe('/api/v1/flow/process-instances/5032/history')

    mockResponse({ code: 0, data: ['AGENT1'] })
    const agents = await listAgents()
    expect(getParams(1)).toEqual({ username: 'ADMIN' })
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.AGENTS)
    expect(agents.data).toEqual(['AGENT1'])
  })
})

describe('新增 /api/my/** 接口', () => {
  it('listMyStarted / listMyReadTodo / listMyReadDone：GET 透传分页参数', async () => {
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listMyStarted({ pageNum: 1, pageSize: 10 })
    expect(getParams(0)).toEqual({ pageNum: 1, pageSize: 10 })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.MY_STARTED)

    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listMyReadTodo()
    expect(getParams(1)).toEqual({})
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.MY_READ_TODO)

    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listMyReadDone({ pageNum: 2 })
    expect(getParams(2)).toEqual({ pageNum: 2 })
    expect(mockedRaw.mock.calls[2][0].url).toBe(TASK_ENDPOINTS.MY_READ_DONE)
  })

  it('listUsers：GET /api/my/users，keyword 去空格后透传，空关键字不传参数', async () => {
    mockResponse({ code: 0, data: [{ username: 'ZHANGSAN', realname: '张三' }], message: '' })
    const result = await listUsers('  张 ')
    expect(getParams(0)).toEqual({ keyword: '张' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.MY_USERS)
    expect(result.ok).toBe(true)
    expect(result.data).toEqual([{ username: 'ZHANGSAN', realname: '张三' }])

    mockResponse({ code: 0, data: [], message: '' })
    await listUsers()
    expect(getParams(1)).toEqual({})
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.MY_USERS)
  })

  it('markRead：POST /api/my/read，body 为 {ids}，单条批量共用', async () => {
    mockResponse({ code: 0, data: null, message: '' })
    await markRead([1, 2])
    const config = mockedRaw.mock.calls[0][0]
    expect(config.method).toBe('POST')
    expect(config.url).toBe(TASK_ENDPOINTS.MY_READ)
    expect(config.data).toEqual({ ids: [1, 2] })
  })
})

describe('错误分支', () => {
  it('网络异常由请求层抛出，task.ts 不吞错', async () => {
    mockedRaw.mockRejectedValueOnce(new Error('网络异常'))
    await expect(listTodo()).rejects.toThrow('网络异常')
  })

  it('业务失败以 ok:false 返回，中文错误原样透传给页面', async () => {
    mockResponse({ state: 'F', message: 'Recall Failed: 下一环节已处理' })
    const result = await backTask({ taskId: 't1', nextNodeId: 'sid', variables: {} })
    expect(result.ok).toBe(false)
    expect(result.message).toBe('Recall Failed: 下一环节已处理')
  })
})

describe('我的发起相关接口（U-11~U-14）', () => {
  it('listMyStarted 带状态与业务单号筛选时透传 query', async () => {
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listMyStarted({ pageNum: 1, pageSize: 10, status: '1', busKey: 'RECALL' })
    expect(getParams(0)).toEqual({ pageNum: 1, pageSize: 10, status: '1', busKey: 'RECALL' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.MY_STARTED)
  })

  it('listMyApproved：GET /api/my/approved，透传分页与 status/busKey 筛选', async () => {
    mockResponse({ code: 0, data: { list: [], total: 0 } })
    await listMyApproved({ pageNum: 2, pageSize: 5, status: '0', busKey: 'BX' })
    expect(getParams(0)).toEqual({ pageNum: 2, pageSize: 5, status: '0', busKey: 'BX' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.MY_APPROVED)
  })

  it('listProcessDefs：GET /api/process-defs，无参数，返回流程定义选项', async () => {
    mockResponse({
      code: 0,
      data: [{ key: 'PROC_DEMO', name: '测试流程demo', version: 1, defId: 'PROC_DEMO:1:10011', modelId: '2503' }],
      message: 'ok'
    })
    const result = await listProcessDefs()
    expect(mockedRaw.mock.calls[0][0].method).toBe('GET')
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.PROCESS_DEFS)
    expect(mockedRaw.mock.calls[0][0].params).toBeUndefined()
    expect(result.ok).toBe(true)
    expect(result.data?.[0].key).toBe('PROC_DEMO')
  })

  it('terminateStarted：POST /api/my/terminate，JSON body 为 {procInstId, comment}', async () => {
    mockResponse({ code: 0, data: true, message: 'ok' })
    const result = await terminateStarted('25099', '不再需要')
    const config = mockedRaw.mock.calls[0][0]
    expect(config.method).toBe('POST')
    expect(config.url).toBe(TASK_ENDPOINTS.MY_TERMINATE)
    expect(config.data).toEqual({ procInstId: '25099', comment: '不再需要' })
    expect(config.headers).toBeUndefined()
    expect(result.ok).toBe(true)
  })

  it('recallTask：POST /api/v1/flow/tasks/recall，JSON body 携带 taskIds/action 语义字段', async () => {
    mockResponse({ code: 0, data: null })
    await recallTask({
      taskIds: ['25173', '25174'],
      targetNodeId: 'First',
      comment: '发起人撤回',
      nextUser: 'ADMIN'
    })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.RECALL)
    expect(getBody(0)).toEqual({
      taskIds: ['25173', '25174'],
      targetNodeId: 'First',
      comment: '发起人撤回',
      nextUser: 'ADMIN',
      username: 'ADMIN'
    })

    mockResponse({ code: 0, data: null })
    await recallTask({ taskIds: ['T1'], targetNodeId: 'N1' })
    expect(getBody(1)).toEqual({
      taskIds: ['T1'],
      targetNodeId: 'N1',
      comment: '',
      username: 'ADMIN'
    })
  })
})