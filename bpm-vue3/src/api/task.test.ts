import { beforeEach, describe, expect, it, vi } from 'vitest'

/** mock 请求层：仅验证 task.ts 委托调用与参数构造，不真正发请求 */
vi.mock('@/utils/request', () => ({
  requestRaw: vi.fn(),
  // task.ts 仅 type 引用 RawRequestConfig，运行时无需真实导出；保留以兼容潜在 import
  RESULT_SUCCESS_CODE: 0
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
  terminateStarted
} from './task'

const mockedRaw = vi.mocked(requestRaw)

/** 让 requestRaw 返回指定原始响应体 */
function mockResponse(data: unknown): void {
  mockedRaw.mockResolvedValueOnce({ data } as Awaited<ReturnType<typeof requestRaw>>)
}

/** 取出 GET 请求的 params（已过滤空值） */
function getParams(call = 0): Record<string, string> {
  const config = mockedRaw.mock.calls[call][0]
  expect(config.method).toBe('GET')
  return config.params as Record<string, string>
}

/** 取出 POST 请求的 form-urlencoded 字段 */
function getForm(call = 0): URLSearchParams {
  const config = mockedRaw.mock.calls[call][0]
  expect(config.method).toBe('POST')
  expect(config.headers).toEqual({ 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' })
  return config.data as URLSearchParams
}

beforeEach(() => {
  vi.clearAllMocks()
  mockedUsername.mockReturnValue('ADMIN')
  resetTaskUserNameProvider()
})

describe('normalizeTaskResponse 响应归一化', () => {
  it('识别 state:S/F（大小写不敏感）并提取顶层 count 与中文 message', () => {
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

describe('stringifyVariables variables 序列化', () => {
  it('对象序列化为 JSON 字符串', () => {
    expect(stringifyVariables({ pageNo: 1, pageSize: 10, busKey: 'B001' })).toBe(
      '{"pageNo":1,"pageSize":10,"busKey":"B001"}'
    )
  })

  it('字符串原样透传，空值回填 {}（后端直接 parseObject）', () => {
    expect(stringifyVariables('{"comment":"同意"}')).toBe('{"comment":"同意"}')
    expect(stringifyVariables()).toBe('{}')
    expect(stringifyVariables('')).toBe('{}')
    expect(stringifyVariables({})).toBe('{}')
  })
})

describe('userName 注入（C-04 登录名）', () => {
  it('默认取 authStore.username', async () => {
    mockResponse({ state: 'S', data: [] })
    await listTodo({ pageNo: 1, pageSize: 10 })
    expect(getParams().userName).toBe('ADMIN')
  })

  it('显式 userName 优先于默认值', async () => {
    mockResponse({ state: 'S', data: [] })
    await listTodo({ userName: 'AGENT_X' })
    expect(getParams().userName).toBe('AGENT_X')
  })

  it('可注入自定义 provider 并在 reset 后恢复默认', async () => {
    setTaskUserNameProvider(() => 'TEST_USER')
    mockResponse({ state: 'S', data: [] })
    await listTodo()
    expect(getParams().userName).toBe('TEST_USER')

    resetTaskUserNameProvider()
    mockResponse({ state: 'S', data: [] })
    await listTodo()
    expect(getParams(1).userName).toBe('ADMIN')
  })
})

describe('存量 /restOperate/** 接口请求参数', () => {
  it('listTodo：GET todo，variables 内嵌分页与业务单号', async () => {
    mockResponse({ state: 'S', count: 1, data: [{ taskId: 't1' }] })
    const result = await listTodo({ procDefId: 'PD1', busKey: 'B001', pageNo: 2, pageSize: 20 })

    const params = getParams()
    expect(params).toMatchObject({ userName: 'ADMIN', procDefId: 'PD1' })
    expect(JSON.parse(params.variables)).toEqual({ pageNo: 2, pageSize: 20, busKey: 'B001' })
    expect(result).toEqual({ ok: true, data: [{ taskId: 't1' }], count: 1, message: '' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.TODO)
  })

  it('listTodo：未传业务单号时 variables 不含 busKey 字段', async () => {
    mockResponse({ state: 'S', data: [] })
    await listTodo()
    expect(JSON.parse(getParams().variables)).toEqual({ pageNo: 1, pageSize: 10 })
  })

  it('queryTodo：GET queryToDoTasks，仅传 userName', async () => {
    mockResponse({ state: 'S', data: [] })
    await queryTodo()
    expect(getParams()).toEqual({ userName: 'ADMIN' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.QUERY_TODO)
  })

  it('getProcInfo：GET procInstInfo，透传 procInstId 与 taskId', async () => {
    mockResponse({ state: 'S', data: { procInstId: '5032' } })
    await getProcInfo({ procInstId: '5032', taskId: 't9' })
    expect(getParams()).toEqual({ userName: 'ADMIN', procInstId: '5032', taskId: 't9' })
  })

  it('startProc：GET startProc，variables 序列化后注入', async () => {
    mockResponse({ state: 'S', data: { procInstId: '6001' } })
    await startProc({
      procDefId: 'PROC_DEMO:1:5004',
      busKey: 'B002',
      destActDefId: 'sid-start',
      variables: { amount: 100, applicant: 'ADMIN' }
    })
    const params = getParams()
    expect(params).toMatchObject({
      procDefId: 'PROC_DEMO:1:5004',
      busKey: 'B002',
      userName: 'ADMIN',
      destActDefId: 'sid-start'
    })
    expect(JSON.parse(params.variables)).toEqual({ amount: 100, applicant: 'ADMIN' })
  })

  it('submitTask：POST submit（form-urlencoded），variables 含意见/处理人/动作', async () => {
    mockResponse({ state: 'S', data: null })
    await submitTask({
      taskId: 't1',
      actDefId: 'sid-1',
      destActDefId: 'sid-2',
      variables: { comment: '同意', nextUser: 'ZHANGSAN', action: '' }
    })
    const form = getForm()
    expect(form.get('taskId')).toBe('t1')
    expect(form.get('actDefId')).toBe('sid-1')
    expect(form.get('userName')).toBe('ADMIN')
    expect(JSON.parse(form.get('variables') as string)).toEqual({
      comment: '同意',
      nextUser: 'ZHANGSAN',
      action: ''
    })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.SUBMIT)
  })

  it('backTask：POST back，带 taskId/nextNodeId 与意见', async () => {
    mockResponse({ state: 'S', data: null })
    await backTask({ taskId: 't1', nextNodeId: 'sid-prev', variables: { comment: '退回补充' } })
    const form = getForm()
    expect(form.get('taskId')).toBe('t1')
    expect(form.get('nextNodeId')).toBe('sid-prev')
    expect(JSON.parse(form.get('variables') as string)).toEqual({ comment: '退回补充' })
  })

  it('getPreNodeInfo / getNextNodeInfo：GET 查询节点信息', async () => {
    mockResponse({ state: 'S', data: [] })
    await getPreNodeInfo('t1')
    expect(getParams(0)).toEqual({ taskId: 't1' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.PRE_NODE_INFO)

    mockResponse({ state: 'S', data: [] })
    await getNextNodeInfo({ procDefId: 'PD1', actDefId: 'sid-1', procInstId: '5032' })
    const params = getParams(1)
    expect(params).toMatchObject({ procDefId: 'PD1', actDefId: 'sid-1', procInstId: '5032' })
    expect(JSON.parse(params.variables)).toEqual({ userName: 'ADMIN' })
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.NEXT_NODE_INFO)
  })

  it('assignTask / consultTask / taskAssign：三种加签方式参数各自正确', async () => {
    mockResponse({ state: 'S', data: null })
    await assignTask({ procInstId: '5032', taskId: 't1', variables: { nextUser: 'LISI' } })
    const assignForm = getForm(0)
    expect(assignForm.get('procInstId')).toBe('5032')
    expect(assignForm.get('taskId')).toBe('t1')
    expect(JSON.parse(assignForm.get('variables') as string)).toEqual({ nextUser: 'LISI' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.ASSIGN)

    mockResponse({ state: 'S', data: null })
    await consultTask({ procInstId: '5032', taskId: 't1', variables: { nextUser: 'WANGWU' } })
    expect(getForm(1).get('taskId')).toBe('t1')
    expect(mockedRaw.mock.calls[1][0].url).toBe(TASK_ENDPOINTS.CONSULT)

    mockResponse({ state: 'S', data: null })
    await taskAssign({ procInstId: '5032', userToId: 'ZHAOLIU' })
    const transferForm = getForm(2)
    expect(transferForm.get('procInstId')).toBe('5032')
    expect(transferForm.get('userToId')).toBe('ZHAOLIU')
    expect(mockedRaw.mock.calls[2][0].url).toBe(TASK_ENDPOINTS.TASK_ASSIGN)
  })

  it('terminateProc：POST delete，variables 固定带 action=Delete 与原因', async () => {
    mockResponse({ state: 'S', data: null })
    await terminateProc({ procInstId: '5032', taskId: 't1', reason: '重复发起' })
    const form = getForm()
    expect(form.get('procInstId')).toBe('5032')
    expect(JSON.parse(form.get('variables') as string)).toEqual({ action: 'Delete', comment: '重复发起' })
  })

  it('listApproved：GET approved，variables 内嵌 flowStatus/分页', async () => {
    mockResponse({ state: 'S', count: 5, data: [] })
    await listApproved({ busKey: 'B003', flowStatus: '1', pageNo: 3, pageSize: 5 })
    const params = getParams()
    expect(JSON.parse(params.variables)).toEqual({
      pageNo: 3,
      pageSize: 5,
      flowStatus: '1',
      busKey: 'B003'
    })
  })

  it('findHistory / listAgents：GET 历史与代理人', async () => {
    mockResponse({ state: 'S', data: [] })
    await findHistory('5032')
    expect(getParams(0)).toEqual({ procInstId: '5032' })
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.FIND_HISTORY)

    mockResponse({ state: 'S', data: ['AGENT1'] })
    const agents = await listAgents()
    expect(getParams(1)).toEqual({ userName: 'ADMIN' })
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

  it('recallTask：POST back，taskId 逗号拼接、action=Recall、nextUser 可选', async () => {
    mockResponse({ state: 'S', data: null })
    await recallTask({
      taskIds: ['25173', '25174'],
      targetNodeId: 'First',
      comment: '发起人撤回',
      nextUser: 'ADMIN'
    })
    const form = getForm(0)
    expect(mockedRaw.mock.calls[0][0].url).toBe(TASK_ENDPOINTS.BACK)
    expect(form.get('taskId')).toBe('25173,25174')
    expect(form.get('nextNodeId')).toBe('First')
    expect(form.get('userName')).toBe('ADMIN')
    expect(JSON.parse(form.get('variables') || '{}')).toEqual({
      action: 'Recall',
      comment: '发起人撤回',
      nextUser: 'ADMIN'
    })

    mockResponse({ state: 'S', data: null })
    await recallTask({ taskIds: ['T1'], targetNodeId: 'N1' })
    const form2 = getForm(1)
    expect(JSON.parse(form2.get('variables') || '{}')).toEqual({ action: 'Recall', comment: '' })
  })
})
