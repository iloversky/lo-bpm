/**
 * 前三期全流程测试 · 第 2 步：请假流程 API 全链路 E2E
 *
 * 覆盖：
 *   实例 A（短假 2 天，跳过人事，走并行）：启动 → 知会待阅（USER/STARTER）/已阅/KPI → 待办详情/历史 →
 *     条件分支预览 → 主管提交 → 并行双待办（部门交接/行政备案）→ 并行汇合等待 → 归档确认 → 结束 → 已办/发起
 *   实例 B（长假 5 天，走人事 + 并行）：分支预览 → 人事审批 → 知会（SUBMITTER/VAR）→ 委派/委派完成 →
 *     转办/转回 → 回退主管/重新提交（知会去重）→ 人事提交 → 并行期间转办 → 并行逐一提交 → 归档确认 → 结束
 *   实例 C（发起人=当前办理人）：STARTER 跳过本人知会 → 发起人撤回至填写请假单 → 终止 → 待办清空
 *   其它：无权限终止（仅发起人）、待办/已办/发起/首页 KPI、流程轨迹 API、新版模型导出已知缺口确认
 *
 * 前置：01_leave_designer_setup.mjs 已生成 leave_state.json；五账号 ADMIN/ZHANGSAN/LISI/WANGWU/TESTLEADER 口令 admin。
 * 用法：node docs/测试/前三期流程测试/02_leave_flow_api_e2e.mjs
 */
import fs from 'node:fs'

const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/前三期流程测试/'
const STATE = JSON.parse(fs.readFileSync(OUT_DIR + 'leave_state.json', 'utf8'))
const DEF_KEY = STATE.procKey || 'LeaveFlow'
const TS = Date.now()
const BUS_A = `LEAVE-A-${TS}`
const BUS_B = `LEAVE-B-${TS}`
const BUS_C = `LEAVE-C-${TS}`
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
const defects = []

function check(id, name, ok, detail = '', defTitle = '') {
  results.push({ id, name, ok: !!ok, detail })
  if (!ok && defTitle) defects.push({ id, name: defTitle, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`)
}

async function login(username, password = 'admin') {
  const res = await fetch(API + '/login', {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString()
  })
  const m = /JSESSIONID=([^;]+)/.exec((res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie') || '']).join(';'))
  if (res.status !== 302 || !m) throw new Error(`login failed: ${username} status=${res.status}`)
  return m[1]
}
function client(cookie) {
  async function request(p, { method = 'GET', form, json } = {}) {
    const headers = { Cookie: `JSESSIONID=${cookie}`, 'X-Requested-With': 'XMLHttpRequest' }
    let body
    if (form) {
      headers['Content-Type'] = 'application/x-www-form-urlencoded'
      body = new URLSearchParams(form).toString()
    } else if (json !== undefined) {
      headers['Content-Type'] = 'application/json'
      body = JSON.stringify(json)
    }
    const res = await fetch(API + p, { method, headers, body, redirect: 'manual' })
    const text = await res.text()
    let data = null
    try {
      data = JSON.parse(text)
    } catch {
      data = text
    }
    return { status: res.status, data, text, headers: res.headers }
  }
  return {
    get: (p) => request(p),
    post: (p, opts = {}) => request(p, { method: 'POST', ...opts }),
    put: (p, opts = {}) => request(p, { method: 'PUT', ...opts }),
    request
  }
}
function qs(params) {
  return Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null)
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`)
    .join('&')
}

const state = { ts: TS, defKey: DEF_KEY, defId: STATE.defId, modelId: STATE.modelId, instances: {} }
const summary = {}
let errorCount = 0

try {
  /* ==================== 0. 登录 ==================== */
  const admin = client(await login('ADMIN'))
  const zhangsan = client(await login('ZHANGSAN'))
  const lisi = client(await login('LISI'))
  const wangwu = client(await login('WANGWU'))
  const testleader = client(await login('TESTLEADER'))
  check('S-01', '五个测试账号（ADMIN/ZHANGSAN/LISI/WANGWU/TESTLEADER）登录成功', true)

  const defsRes = await admin.get('/api/process-defs')
  const defRow = (defsRes.data && defsRes.data.data ? defsRes.data.data : []).find((d) => d.key === DEF_KEY)
  const procDefId = defRow ? defRow.defId : STATE.defId
  check('S-02', '流程定义「常用请假流程」已部署并可查询', !!defRow, defRow ? `defId=${defRow.defId} version=${defRow.version}` : JSON.stringify(defsRes.data).slice(0, 200))
  if (!defRow) throw new Error('流程定义不存在，无法继续')

  /* ==================== 通用 API 封装 ==================== */
  const start = (starter, busKey, variables) =>
    starter.get(`/restOperate/startProc?${qs({ procDefId: DEF_KEY, busKey, userName: starter.userName, variables })}`)
  const makeClient = (cookie, userName) => Object.assign(client(cookie), { userName })
  const adminU = makeClient(admin.cookie || (await login('ADMIN')), 'ADMIN')
  const zs = makeClient(await login('ZHANGSAN'), 'ZHANGSAN')
  const ls = makeClient(await login('LISI'), 'LISI')
  const ww = makeClient(await login('WANGWU'), 'WANGWU')
  const tl = makeClient(await login('TESTLEADER'), 'TESTLEADER')
  // 上面的 admin 等是纯 client 没有 userName；重新建带用户名的客户端（复用已登录 cookie 由下面 refresh 获取）
  // 为简化：重新登录一轮带 userName 的客户端
  const A = Object.assign(client(await login('ADMIN')), { userName: 'ADMIN' })
  const Z = Object.assign(client(await login('ZHANGSAN')), { userName: 'ZHANGSAN' })
  const L = Object.assign(client(await login('LISI')), { userName: 'LISI' })
  const W = Object.assign(client(await login('WANGWU')), { userName: 'WANGWU' })
  const T = Object.assign(client(await login('TESTLEADER')), { userName: 'TESTLEADER' })

  async function todoOf(c, userName, busKey) {
    const r = await c.get(`/restOperate/todo?${qs({ userName, variables: { pageNo: 1, pageSize: 100, busKey } })}`)
    return { list: r.data && r.data.data ? r.data.data : [], count: r.data ? r.data.count : -1, raw: r.data }
  }
  async function todoAll(c, userName) {
    const r = await c.get(`/restOperate/todo?${qs({ userName, variables: { pageNo: 1, pageSize: 100 } })}`)
    return r.data && r.data.data ? r.data.data : []
  }
  async function readTodo(c, busKey) {
    const r = await c.get(`/api/my/read-todo?${qs({ busKey, pageNum: 1, pageSize: 50 })}`)
    return r.data && r.data.data ? r.data.data : { list: [], total: 0 }
  }
  async function readDone(c, busKey) {
    const r = await c.get(`/api/my/read-done?${qs({ busKey, pageNum: 1, pageSize: 50 })}`)
    return r.data && r.data.data ? r.data.data : { list: [], total: 0 }
  }
  async function markRead(c, ids) {
    return c.post('/api/my/read', { json: { ids } })
  }
  async function instInfo(c, procInstId) {
    const r = await c.get(`/restOperate/procInstInfo?${qs({ procInstId })}`)
    return r.data
  }
  async function historyOf(c, procInstId) {
    const r = await c.get(`/restOperate/findHistory?${qs({ procInstId })}`)
    return r.data && Array.isArray(r.data.data) ? r.data.data : []
  }
  async function submitNative(c, task, comment, extraVars = {}) {
    const r = await c.post('/restOperate/submit', {
      form: {
        userName: c.userName,
        taskId: String(task.taskId),
        actDefId: task.nodeId,
        variables: JSON.stringify({ action: 'Submit', comment, ...extraVars })
      }
    })
    return r.data
  }
  const nodesOf = (inst) => String(inst && inst.data && inst.data.curNodeId || (inst && inst.curNodeId) || '').split(',').filter(Boolean).sort()
  // client.get 返回 { status, data: <业务响应体 { state, data }>, ... }，需解两层
  const normalize = (r) => {
    const body = r && r.data !== undefined ? r.data : r
    return body && body.data !== undefined ? body.data : body
  }

  /* ==================== 1. 实例 A：短假 2 天（分支默认 → 并行 → 汇合 → 归档确认） ==================== */
  const varsA = {
    leaderUser: 'ZHANGSAN',
    hrUser: 'TESTLEADER',
    handoverUser: 'WANGWU',
    archiveUser: 'LISI',
    ccVarUser: 'WANGWU',
    leaveDays: 2,
    comment: '短假2天全流程测试'
  }
  const startA = await A.get(`/restOperate/startProc?${qs({ procDefId: DEF_KEY, busKey: BUS_A, userName: 'ADMIN', variables: varsA })}`)
  const instA = startA.data && startA.data.data
  const instAId = instA ? String(instA.procInstId) : null
  state.instances.A = { busKey: BUS_A, procInstId: instAId }
  check(
    'A-01',
    '启动短假实例 A：自动跳过填写请假单，到达主管审批（ZHANGSAN）',
    startA.data && startA.data.state === 'S' && instA && instA.curNodeId === 'Leader' && instA.currUser === 'ZHANGSAN' && instA.busKey === BUS_A,
    instA ? `procInstId=${instAId} curNode=${instA.curNode}(${instA.curNodeId}) currUser=${instA.currUser}` : startA.text.slice(0, 200)
  )
  if (!instA) throw new Error('实例 A 启动失败')

  // A-02 启动后历史应含自动完成的填写请假单
  const histA0 = await historyOf(A, instAId)
  check(
    'A-02',
    '启动后审批历史：填写请假单已自动完成（ADMIN）+ 主管审批待处理',
    histA0.some((h) => h.nodeId === 'Submit' && h.submitUser === 'ADMIN') && histA0.some((h) => h.nodeId === 'Leader' && !h.submitDate),
    `rows=${histA0.map((h) => `${h.nodeId}:${h.action || '待办'}`).join(',')}`
  )

  // A-03 知会（Leader：USER LISI + STARTER ADMIN；当前办理人 ZHANGSAN 不收；WANGWU 不越权）
  const lReadA1 = await readTodo(L, BUS_A)
  const aReadA1 = await readTodo(A, BUS_A)
  const wReadA1 = await readTodo(W, BUS_A)
  const zReadA1 = await readTodo(Z, BUS_A)
  const lRowA = lReadA1.list[0]
  const adminRowA = aReadA1.list[0]
  check(
    'A-03',
    '知会待阅生成：LISI 收到 USER 待阅、ADMIN 收到 STARTER 待阅（节点主管审批，未阅）',
    lReadA1.total === 1 && lRowA && lRowA.ccType === 'USER' && lRowA.receiver === 'LISI' && lRowA.nodeId === 'Leader' && lRowA.nodeName === '主管审批' && lRowA.readFlag === 'N' &&
      aReadA1.total === 1 && adminRowA && adminRowA.ccType === 'STARTER' && adminRowA.receiver === 'ADMIN' && adminRowA.nodeId === 'Leader' && adminRowA.readFlag === 'N',
    lRowA && adminRowA ? JSON.stringify({ lisi: { ccType: lRowA.ccType, node: lRowA.nodeName, title: lRowA.title }, admin: { ccType: adminRowA.ccType, node: adminRowA.nodeName } }) : `L=${lReadA1.total} A=${aReadA1.total}`
  )
  check(
    'A-04',
    '知会数据隔离与跳过本人：ZHANGSAN（当前办理人/也是 STARTER 之外）无待阅、WANGWU 无待阅',
    zReadA1.total === 0 && wReadA1.total === 0,
    `zhangsan=${zReadA1.total} wangwu=${wReadA1.total}`
  )

  // A-05 标记已阅 + 幂等 + KPI 回落
  const homeLBefore = normSafe(await L.get('/api/home/summary'), 'data.counts.readTodo')
  const markL1 = await markRead(L, [lRowA.id])
  const lReadA2 = await readTodo(L, BUS_A)
  const lDoneA1 = await readDone(L, BUS_A)
  const lDoneRow = lDoneA1.list[0]
  await sleep(1100)
  const markL2 = await markRead(L, [lRowA.id])
  const lDoneA2 = await readDone(L, BUS_A)
  const homeLAfter = normSafe(await L.get('/api/home/summary'), 'data.counts.readTodo')
  check(
    'A-05',
    'LISI 标记已阅：待阅清空、已阅出现且 readTime 非空、重复标记幂等且不改写 readTime、首页待阅 KPI 减 1',
    markL1.data && markL1.data.code === 0 && markL1.data.data === 1 && lReadA2.total === 0 && lDoneA1.total === 1 && lDoneRow && lDoneRow.readFlag === 'Y' && !!lDoneRow.readTime &&
      markL2.data && markL2.data.data === 0 && lDoneA2.list[0] && lDoneA2.list[0].readTime === lDoneRow.readTime && homeLBefore === homeLAfter + 1,
    JSON.stringify({ mark1: markL1.data, remaining: lReadA2.total, done: lDoneA1.total, readTime: lDoneRow ? lDoneRow.readTime : null, mark2: markL2.data, readTime2: lDoneA2.list[0] ? lDoneA2.list[0].readTime : null, kpi: `${homeLBefore}->${homeLAfter}` })
  )
  const markA1 = await markRead(A, [adminRowA.id])
  const aDoneA1 = await readDone(A, BUS_A)
  const aReadA2 = await readTodo(A, BUS_A)
  check('A-06', 'ADMIN 标记 STARTER 待阅已阅：待阅清空、已阅出现', markA1.data && markA1.data.data === 1 && aReadA2.total === 0 && aDoneA1.total === 1, `mark=${JSON.stringify(markA1.data)} done=${aDoneA1.total}`)

  // A-07 无权限终止（仅发起人可终止）
  const forbidTerm = await L.post('/api/my/terminate', { json: { procInstId: instAId, comment: '越权终止测试' } })
  const infoAfterForbid = await instInfo(A, instAId)
  check(
    'A-07',
    '无权限终止：LISI 终止 ADMIN 发起实例被拒（code=2001 仅发起人），实例仍运行在主管审批',
    forbidTerm.data && forbidTerm.data.code === 2001 && String(forbidTerm.data.message || '').includes('仅发起人') && infoAfterForbid && infoAfterForbid.data && infoAfterForbid.data.curNodeId === 'Leader',
    `code=${forbidTerm.data && forbidTerm.data.code} msg=${forbidTerm.data && forbidTerm.data.message}`
  )

  // A-08 待办列表 + 动态参与者
  const zTodoA = await todoOf(Z, 'ZHANGSAN', BUS_A)
  const wTodoA0 = await todoOf(W, 'WANGWU', BUS_A)
  const tTodoA0 = await todoOf(T, 'TESTLEADER', BUS_A)
  const lTodoA0 = await todoOf(L, 'LISI', BUS_A)
  const taskA1 = zTodoA.list[0]
  check(
    'A-08',
    '动态参与者：主管审批任务分配给 ${leaderUser}=ZHANGSAN；其它人员（含 HR/交接/备案）暂无待办',
    zTodoA.count === 1 && taskA1 && taskA1.nodeId === 'Leader' && taskA1.nodeName === '主管审批' && taskA1.assignee === 'ZHANGSAN' && taskA1.busKey === BUS_A &&
      wTodoA0.count === 0 && tTodoA0.count === 0 && lTodoA0.count === 0,
    taskA1 ? `taskId=${taskA1.taskId} assignee=${taskA1.assignee}` : zTodoA.raw && JSON.stringify(zTodoA.raw).slice(0, 160)
  )
  if (!taskA1) throw new Error('实例 A 主管待办为空')

  // A-09 待办详情 + 历史
  const infoByTaskA = await Z.get(`/restOperate/procInstInfo?${qs({ taskId: taskA1.taskId, userName: 'ZHANGSAN' })}`)
  const detailA = infoByTaskA.data && infoByTaskA.data.data
  const histA1 = await historyOf(Z, instAId)
  check(
    'A-09',
    '待办详情（procInstInfo?taskId）与审批历史：当前节点主管审批 / 处理人 ZHANGSAN / 历史 2 条',
    infoByTaskA.data && infoByTaskA.data.state === 'S' && detailA && detailA.curNodeId === 'Leader' && detailA.currUser === 'ZHANGSAN' && String(detailA.busKey) === BUS_A &&
      histA1.length >= 2 && histA1.some((h) => h.nodeId === 'Leader') && histA1.some((h) => h.nodeId === 'Submit'),
    detailA ? `curNode=${detailA.curNodeId} busKey=${detailA.busKey} hist=${histA1.length}` : infoByTaskA.text.slice(0, 160)
  )

  // A-10 条件分支预览（短假 2 天：应展示并行下游 Handover + Archive）
  const nextShort = normalize(await A.get(`/restOperate/getNextNodeInfo?${qs({ procDefId, actDefId: 'Leader', procInstId: instAId, variables: { leaveDays: 2, userName: 'ZHANGSAN' } })}`))
  const nextShortList = Array.isArray(nextShort) ? nextShort : []
  const nextShortIds = nextShortList.map((n) => n.nodeId).sort()
  const hNext = nextShortList.find((n) => n.nodeId === 'Handover')
  const arNext = nextShortList.find((n) => n.nodeId === 'Archive')
  check(
    'A-10',
    '短假分支预览（leaveDays=2）：下一节点为并行分支 Handover + Archive（parallel=true，动态参与人可解析）',
    nextShortIds.join(',') === 'Archive,Handover' && hNext && hNext.parallel === true && arNext && arNext.parallel === true &&
      (hNext.nextUserInfo || []).some((u) => u.username === 'WANGWU') && (arNext.nextUserInfo || []).some((u) => u.username === 'LISI'),
    JSON.stringify(nextShortList.map((n) => ({ node: n.nodeId, parallel: n.parallel, users: (n.nextUserInfo || []).map((u) => u.username) })))
  )

  // A-11 主管提交 → 排他默认分支 → 并行网关 → 双待办
  const submitA1 = await submitNative(Z, taskA1, '主管同意（短假2天）')
  const infoA2 = await instInfo(A, instAId)
  const zTodoA1 = await todoOf(Z, 'ZHANGSAN', BUS_A)
  const wTodoA1 = await todoOf(W, 'WANGWU', BUS_A)
  const lTodoA1 = await todoOf(L, 'LISI', BUS_A)
  const tTodoA1 = await todoOf(T, 'TESTLEADER', BUS_A)
  const taskH = wTodoA1.list[0]
  const taskAr = lTodoA1.list[0]
  check(
    'A-11',
    '主管提交 → 跳过人事审批（leaveDays=2<3）→ 并行网关生成双待办：部门交接 WANGWU + 行政备案 LISI',
    submitA1 && submitA1.state === 'S' && infoA2 && infoA2.data && nodesOf(infoA2).join(',') === 'Archive,Handover' && infoA2.data.currUser === 'LISI,WANGWU' &&
      zTodoA1.count === 0 && tTodoA1.count === 0 && wTodoA1.count === 1 && lTodoA1.count === 1 &&
      taskH && taskH.nodeId === 'Handover' && taskH.assignee === 'WANGWU' && taskH.nodeName === '部门交接' &&
      taskAr && taskAr.nodeId === 'Archive' && taskAr.assignee === 'LISI' && taskAr.nodeName === '行政备案' && String(taskH.taskId) !== String(taskAr.taskId),
    JSON.stringify({ submit: submitA1 && submitA1.state, curNodeId: infoA2 && infoA2.data && infoA2.data.curNodeId, currUser: infoA2 && infoA2.data && infoA2.data.currUser, zs: zTodoA1.count, tl: tTodoA1.count, ww: wTodoA1.count, ls: lTodoA1.count })
  )
  if (!taskH || !taskAr) throw new Error('实例 A 并行双待办未生成')

  // A-12 已办列表（ZHANGSAN）
  const zsApprovedA = await Z.get(`/api/my/approved?${qs({ busKey: BUS_A, pageNum: 1, pageSize: 10 })}`)
  const zsApprovedRowsA = zsApprovedA.data && zsApprovedA.data.data ? zsApprovedA.data.data.list : []
  check(
    'A-12',
    'ZHANGSAN 已办列表出现实例 A（主管审批已办）',
    zsApprovedRowsA.some((r) => String(r.procInstId) === instAId),
    `total=${zsApprovedA.data && zsApprovedA.data.data ? zsApprovedA.data.data.total : '?'} rows=${zsApprovedRowsA.map((r) => r.procInstId).join(',')}`
  )

  // A-13 并行只完成一个分支 → 汇合等待，不产生归档确认待办
  const submitH = await submitNative(W, taskH, '部门交接完成')
  const infoA3 = await instInfo(A, instAId)
  const zTodoA2 = await todoOf(Z, 'ZHANGSAN', BUS_A)
  const lTodoA2 = await todoOf(L, 'LISI', BUS_A)
  check(
    'A-13',
    '并行汇合等待：仅完成部门交接时，流程仍停留在行政备案（LISI），不生成归档确认待办',
    submitH && submitH.state === 'S' && infoA3 && infoA3.data && nodesOf(infoA3).join(',') === 'Archive' &&
      lTodoA2.count === 1 && zTodoA2.count === 0,
    JSON.stringify({ curNodeId: infoA3 && infoA3.data && infoA3.data.curNodeId, lisiTodo: lTodoA2.count, zhangsanTodo: zTodoA2.count })
  )

  // A-14 完成第二个并行分支 → 汇合 → 归档确认（动态参与者 ${leaderUser}=ZHANGSAN，formKey Node:Leader）
  const submitAr = await submitNative(L, taskAr, '行政备案完成')
  const infoA4 = await instInfo(A, instAId)
  const zTodoA3 = await todoOf(Z, 'ZHANGSAN', BUS_A)
  const taskConfirm = zTodoA3.list[0]
  const nextConfirm = normalize(await Z.get(`/restOperate/getNextNodeInfo?${qs({ procDefId, actDefId: 'Confirm', procInstId: instAId, variables: { userName: 'ZHANGSAN' } })}`))
  const nextConfirmList = Array.isArray(nextConfirm) ? nextConfirm : []
  check(
    'A-14',
    '完成行政备案 → 并行汇合 → 生成归档确认任务（动态参与者 ${leaderUser}=ZHANGSAN）；下一节点包含流程结束',
    submitAr && submitAr.state === 'S' && infoA4 && infoA4.data && infoA4.data.curNodeId === 'Confirm' && infoA4.data.currUser === 'ZHANGSAN' &&
      taskConfirm && taskConfirm.nodeId === 'Confirm' && taskConfirm.assignee === 'ZHANGSAN' &&
      nextConfirmList.some((n) => n.nodeId === 'End' && n.order === -1),
    JSON.stringify({ curNodeId: infoA4 && infoA4.data && infoA4.data.curNodeId, confirmAssignee: taskConfirm && taskConfirm.assignee, next: nextConfirmList.map((n) => `${n.nodeId}:${n.order}`) })
  )
  if (!taskConfirm) throw new Error('实例 A 归档确认待办未生成')

  // A-15 归档确认提交至结束 + 发起/已办/历史全链路
  const submitConfirm = await submitNative(Z, taskConfirm, '归档确认完成')
  const infoA5 = await instInfo(A, instAId)
  const zTodoA4 = await todoOf(Z, 'ZHANGSAN', BUS_A)
  const wTodoA2 = await todoOf(W, 'WANGWU', BUS_A)
  const lTodoA3 = await todoOf(L, 'LISI', BUS_A)
  const histAEnd = await historyOf(A, instAId)
  const histANodeIds = new Set(histAEnd.map((h) => h.nodeId))
  const startedA = await A.get(`/api/my/started?${qs({ busKey: BUS_A, pageNum: 1, pageSize: 10 })}`)
  const startedARow = startedA.data && startedA.data.data ? startedA.data.data.list.find((r) => String(r.procInstId) === instAId) : null
  const wApprovedA = await W.get(`/api/my/approved?${qs({ busKey: BUS_A, pageNum: 1, pageSize: 10 })}`)
  const lApprovedA = await L.get(`/api/my/approved?${qs({ busKey: BUS_A, pageNum: 1, pageSize: 10 })}`)
  const wAppA = wApprovedA.data && wApprovedA.data.data ? wApprovedA.data.data.list : []
  const lAppA = lApprovedA.data && lApprovedA.data.data ? lApprovedA.data.data.list : []
  check(
    'A-15',
    '归档确认提交至结束：实际路线 Submit→Leader→(跳过Hr)→Handover∥Archive→Confirm→End；各人待办清空',
    submitConfirm && submitConfirm.state === 'S' && infoA5 && infoA5.data && (infoA5.data.curNodeId === 'End' || String(infoA5.data.curNode).includes('已结束')) &&
      zTodoA4.count === 0 && wTodoA2.count === 0 && lTodoA3.count === 0,
    JSON.stringify({ state: submitConfirm && submitConfirm.state, curNode: infoA5 && infoA5.data && infoA5.data.curNode, curNodeId: infoA5 && infoA5.data && infoA5.data.curNodeId })
  )
  check(
    'A-16',
    '流程实例追踪历史完整：Submit/Leader/Handover/Archive/Confirm 全部有记录，且不含 HrApprove；主管与并行节点意见留存',
    ['Submit', 'Leader', 'Handover', 'Archive', 'Confirm'].every((n) => histANodeIds.has(n)) && !histANodeIds.has('HrApprove') &&
      histAEnd.some((h) => h.nodeId === 'Leader' && h.submitUser === 'ZHANGSAN' && h.action === 'Submit' && String(h.comments || '').includes('短假2天')) &&
      histAEnd.some((h) => h.nodeId === 'Handover' && String(h.comments || '').includes('部门交接完成')) &&
      histAEnd.some((h) => h.nodeId === 'Archive' && String(h.comments || '').includes('行政备案完成')),
    `count=${histAEnd.length} nodes=${[...histANodeIds].join(',')}`
  )
  check(
    'A-17',
    '我的发起显示已结束（runStat=0）；WANGWU/LISI 已办列表均出现实例 A',
    !!startedARow && String(startedARow.runStat) === '0' && wAppA.some((r) => String(r.procInstId) === instAId) && lAppA.some((r) => String(r.procInstId) === instAId),
    `runStat=${startedARow ? startedARow.runStat : '?'} wwApproved=${wAppA.length} lsApproved=${lAppA.length}`
  )

  /* ==================== 2. 实例 B：长假 5 天（分支走人事 → 动态参与者/知会/委派/转办/回退 → 并行 → 归档确认） ==================== */
  const varsB = {
    leaderUser: 'ZHANGSAN',
    hrUser: 'TESTLEADER',
    handoverUser: 'WANGWU',
    archiveUser: 'LISI',
    ccVarUser: 'WANGWU',
    leaveDays: 5,
    comment: '长假5天全流程测试'
  }
  const startB = await A.get(`/restOperate/startProc?${qs({ procDefId: DEF_KEY, busKey: BUS_B, userName: 'ADMIN', variables: varsB })}`)
  const instB = startB.data && startB.data.data
  const instBId = instB ? String(instB.procInstId) : null
  state.instances.B = { busKey: BUS_B, procInstId: instBId }
  check(
    'B-01',
    '启动长假实例 B（leaveDays=5）→ 到达主管审批 ZHANGSAN',
    startB.data && startB.data.state === 'S' && instB && instB.curNodeId === 'Leader' && instB.currUser === 'ZHANGSAN',
    instB ? `procInstId=${instBId} curNode=${instB.curNode}(${instB.curNodeId})` : startB.text.slice(0, 200)
  )
  if (!instB) throw new Error('实例 B 启动失败')

  // B-02/B-03 分支预览缺陷：长请假应展示 HrApprove；UI prepare 调 getNextNodeInfo 不传 variables
  const nextLongVars = normalize(await A.get(`/restOperate/getNextNodeInfo?${qs({ procDefId, actDefId: 'Leader', procInstId: instBId, variables: { leaveDays: 5, userName: 'ZHANGSAN' } })}`))
  const nextLongVarsList = Array.isArray(nextLongVars) ? nextLongVars : []
  const nextLongVarsIds = nextLongVarsList.map((n) => n.nodeId).sort()
  check(
    'B-02',
    '长假分支预览（leaveDays=5，带 variables）：下一节点应命中条件分支人事审批（HrApprove）',
    nextLongVarsIds.includes('HrApprove') && !nextLongVarsIds.includes('Handover') && !nextLongVarsIds.includes('Archive'),
    `实际返回=${JSON.stringify(nextLongVarsList.map((n) => ({ node: n.nodeId, name: n.nodeName, parallel: n.parallel })))}，期望首节点 HrApprove`,
    '待办「提交」弹窗的下一节点预览无法命中排他网关条件分支：getNextNodeInfo 对 ${leaveDays >= 3} 计算结果恒为 false，长假 5 天仍返回并行节点 Archive/Handover，缺失 HrApprove'
  )
  const nextLongNoVars = normalize(await A.get(`/restOperate/getNextNodeInfo?${qs({ procDefId, actDefId: 'Leader', procInstId: instBId })}`))
  const nextLongNoVarsList = Array.isArray(nextLongNoVars) ? nextLongNoVars : []
  const nextLongNoVarsIds = nextLongNoVarsList.map((n) => n.nodeId).sort()
  check(
    'B-03',
    '长假分支预览（不传 variables，等同前端 useTaskSubmit.prepare 实际请求）：应仍能读取实例变量命中 HrApprove',
    nextLongNoVarsIds.includes('HrApprove') && !nextLongNoVarsIds.includes('Handover') && !nextLongNoVarsIds.includes('Archive'),
    `实际返回=${JSON.stringify(nextLongNoVarsList.map((n) => ({ node: n.nodeId, name: n.nodeName, parallel: n.parallel })))}`,
    '前端 useTaskSubmit.prepare 调 getNextNodeInfo 未传 variables，后端也未从 procInstId 读取实例变量；长请假在 UI 提交时默认目标节点会变为 Archive（跳过人事审批与并行另一分支）'
  )

  // B-04 清理本实例 Leader 知会（并记录基线）
  const bLRead1 = await readTodo(L, BUS_B)
  const bARead1 = await readTodo(A, BUS_B)
  if (bLRead1.list[0]) await markRead(L, [bLRead1.list[0].id])
  if (bARead1.list[0]) await markRead(A, [bARead1.list[0].id])
  const bLDoneBefore = await readDone(L, BUS_B)
  const bADoneBefore = await readDone(A, BUS_B)

  const zTodoB1 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  const taskBLeader = zTodoB1.list[0]
  const submitBLeader1 = await submitNative(Z, taskBLeader, '主管同意（长假5天，转人事）')
  const infoB2 = await instInfo(A, instBId)
  const tTodoB1 = await todoOf(T, 'TESTLEADER', BUS_B)
  const wTodoB1 = await todoOf(W, 'WANGWU', BUS_B)
  const lTodoB1 = await todoOf(L, 'LISI', BUS_B)
  const taskB_Hr = tTodoB1.list[0]
  check(
    'B-04',
    '长假分支路由：主管提交后命中 ${leaveDays >= 3} → 人事审批（动态参与者 ${hrUser}=TESTLEADER），尚未进入并行分支',
    submitBLeader1 && submitBLeader1.state === 'S' && infoB2 && infoB2.data && infoB2.data.curNodeId === 'HrApprove' && infoB2.data.currUser === 'TESTLEADER' &&
      tTodoB1.count === 1 && taskB_Hr && taskB_Hr.nodeId === 'HrApprove' && taskB_Hr.assignee === 'TESTLEADER' &&
      wTodoB1.count === 0 && lTodoB1.count === 0 && zTodoB1.count === 1,
    JSON.stringify({ submit: submitBLeader1 && submitBLeader1.state, curNodeId: infoB2 && infoB2.data && infoB2.data.curNodeId, currUser: infoB2 && infoB2.data && infoB2.data.currUser, tl: tTodoB1.count, ww: wTodoB1.count, ls: lTodoB1.count, zs: zTodoB1.count })
  )
  if (!taskB_Hr) throw new Error('实例 B 人事审批待办未生成')

  // B-05 人事审批知会（SUBMITTER=ZHANGSAN + VAR=ccVarUser=WANGWU；当前办理人 TESTLEADER 不收）
  const zReadB = await readTodo(Z, BUS_B)
  const wReadB = await readTodo(W, BUS_B)
  const tReadB = await readTodo(T, BUS_B)
  const zHrRow = zReadB.list.find((r) => r.nodeId === 'HrApprove')
  const wHrRow = wReadB.list.find((r) => r.nodeId === 'HrApprove')
  check(
    'B-05',
    '人事审批知会：SUBMITTER 解析为上一节点办理人 ZHANGSAN、VAR 解析 ccVarUser=WANGWU；当前办理人 TESTLEADER 不给自己发待阅',
    !!zHrRow && zHrRow.ccType === 'SUBMITTER' && zHrRow.receiver === 'ZHANGSAN' && zHrRow.readFlag === 'N' &&
      !!wHrRow && wHrRow.ccType === 'VAR' && wHrRow.receiver === 'WANGWU' && wHrRow.readFlag === 'N' &&
      !tReadB.list.some((r) => r.nodeId === 'HrApprove'),
    JSON.stringify({ zhangsan: zHrRow ? { type: zHrRow.ccType, receiver: zHrRow.receiver } : null, wangwu: wHrRow ? { type: wHrRow.ccType, receiver: wHrRow.receiver } : null, testleaderHrCc: tReadB.list.filter((r) => r.nodeId === 'HrApprove').length })
  )
  if (zHrRow) await markRead(Z, [zHrRow.id])
  if (wHrRow) await markRead(W, [wHrRow.id])

  // B-06 委派 consult → consultResolve（TESTLEADER → LISI → TESTLEADER）
  const consultB = await T.post('/restOperate/consult', {
    form: { procInstId: instBId, taskId: String(taskB_Hr.taskId), userName: 'TESTLEADER', variables: JSON.stringify({ comment: '委派李四协审', nextUser: 'LISI' }) }
  })
  const tTodoB2 = await todoOf(T, 'TESTLEADER', BUS_B)
  const lTodoB2 = await todoOf(L, 'LISI', BUS_B)
  const lConsultTask = lTodoB2.list.find((t) => String(t.taskId) === String(taskB_Hr.taskId))
  const consultResolveB = await L.post('/restOperate/consultResolve', {
    form: { taskId: String(taskB_Hr.taskId), userName: 'LISI', variables: JSON.stringify({ comment: '委派意见：同意' }) }
  })
  const lTodoB3 = await todoOf(L, 'LISI', BUS_B)
  const tTodoB3 = await todoOf(T, 'TESTLEADER', BUS_B)
  check(
    'B-06',
    '委派（consult）与委派完成（consultResolve）：TESTLEADER→LISI（LISI 待办保留 owner=TESTLEADER）→交回 TESTLEADER',
    consultB.data && consultB.data.state === 'S' && tTodoB2.count === 0 && lConsultTask && lConsultTask.owner === 'TESTLEADER' &&
      consultResolveB.data && consultResolveB.data.state === 'S' && lTodoB3.count === 0 && tTodoB3.count === 1 && String(tTodoB3.list[0].taskId) === String(taskB_Hr.taskId),
    JSON.stringify({ consult: consultB.data && consultB.data.state, tBefore: tTodoB2.count, lConsultOwner: lConsultTask && lConsultTask.owner, resolve: consultResolveB.data && consultResolveB.data.state, lAfter: lTodoB3.count, tAfter: tTodoB3.count })
  )

  // B-07 转办 taskAssign（TESTLEADER → WANGWU → TESTLEADER）
  const transB1 = await T.post('/restOperate/taskAssign', { form: { procInstId: instBId, userToId: 'WANGWU' } })
  const tTodoB4 = await todoOf(T, 'TESTLEADER', BUS_B)
  const wTodoB2 = await todoOf(W, 'WANGWU', BUS_B)
  const transB2 = await W.post('/restOperate/taskAssign', { form: { procInstId: instBId, userToId: 'TESTLEADER' } })
  const wTodoB3 = await todoOf(W, 'WANGWU', BUS_B)
  const tTodoB5 = await todoOf(T, 'TESTLEADER', BUS_B)
  check(
    'B-07',
    '转办（taskAssign）：TESTLEADER→WANGWU→TESTLEADER，任务未丢失且待办随办理人切换',
    transB1.data && transB1.data.state === 'S' && tTodoB4.count === 0 && wTodoB2.count === 1 && String(wTodoB2.list[0].taskId) === String(taskB_Hr.taskId) &&
      transB2.data && transB2.data.state === 'S' && wTodoB3.count === 0 && tTodoB5.count === 1 && String(tTodoB5.list[0].taskId) === String(taskB_Hr.taskId),
    JSON.stringify({ t1: transB1.data && transB1.data.state, tBefore: tTodoB4.count, wMid: wTodoB2.count, w2: transB2.data && transB2.data.state, wAfter: wTodoB3.count, tAfter: tTodoB5.count })
  )

  // B-08 回退：人事审批 → 主管审批（回退后重新提交，验证知会不重复）
  const preNodesB = await T.get(`/restOperate/getPreNodeInfo?${qs({ taskId: taskB_Hr.taskId })}`)
  const preListB = preNodesB.data && Array.isArray(preNodesB.data.data) ? preNodesB.data.data : []
  const backB = await T.post('/restOperate/back', {
    form: { taskId: String(taskB_Hr.taskId), nextNodeId: 'Leader', userName: 'TESTLEADER', variables: JSON.stringify({ action: 'Recall', comment: '退回主管复核', nextUser: 'ZHANGSAN' }) }
  })
  const infoB3 = await instInfo(A, instBId)
  const tTodoB6 = await todoOf(T, 'TESTLEADER', BUS_B)
  const zTodoB2 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  const taskBLeader2 = zTodoB2.list.find((t) => t.nodeId === 'Leader')
  check(
    'B-08',
    '回退候选查询与执行：getPreNodeInfo 含 Leader；人事审批退回主管审批（TESTLEADER→ZHANGSAN）',
    preNodesB.data && preNodesB.data.state === 'S' && preListB.some((n) => (n.nodeId || n) === 'Leader') &&
      backB.data && backB.data.state === 'S' && infoB3 && infoB3.data && infoB3.data.curNodeId === 'Leader' && infoB3.data.currUser === 'ZHANGSAN' &&
      tTodoB6.count === 0 && !!taskBLeader2 && taskBLeader2.assignee === 'ZHANGSAN',
    JSON.stringify({ pre: preListB.map((n) => n.nodeId || n), back: backB.data && backB.data.state, msg: backB.data && backB.data.message, curNodeId: infoB3 && infoB3.data && infoB3.data.curNodeId, currUser: infoB3 && infoB3.data && infoB3.data.currUser, zs: zTodoB2.count, tl: tTodoB6.count }),
    '【真实缺陷】节点经过委派 consult/consultResolve 后，getPreNodeInfo 返回的可退回节点缺少直接前驱 Leader（仅返回 Submit）；回退 API 若前端只能从候选选择将无法退回到主管审批'
  )
  if (!taskBLeader2) throw new Error('实例 B 回退后主管待办未生成')

  // B-09 回退后重新提交 → 再次人事审批；验证已阅知会不重复生成
  const submitBLeader2 = await submitNative(Z, taskBLeader2, '主管复核同意（长假5天）')
  const infoB4 = await instInfo(A, instBId)
  const tTodoB7 = await todoOf(T, 'TESTLEADER', BUS_B)
  const taskB_Hr2 = tTodoB7.list[0]
  const lReadBAfterBack = await readTodo(L, BUS_B)
  const aReadBAfterBack = await readTodo(A, BUS_B)
  const lDoneBAfterBack = await readDone(L, BUS_B)
  const aDoneBAfterBack = await readDone(A, BUS_B)
  const zReadBAfterBack = await readTodo(Z, BUS_B)
  const wReadBAfterBack = await readTodo(W, BUS_B)
  check(
    'B-09',
    '回退后重新提交 → 再次进入人事审批 TESTLEADER；节点重复触发时待阅按 procInst+node+receiver 去重（已阅记录保持 1 条、不回退为未阅）',
    submitBLeader2 && submitBLeader2.state === 'S' && infoB4 && infoB4.data && infoB4.data.curNodeId === 'HrApprove' && infoB4.data.currUser === 'TESTLEADER' &&
      tTodoB7.count === 1 && taskB_Hr2 && taskB_Hr2.nodeId === 'HrApprove' &&
      lReadBAfterBack.total === 0 && aReadBAfterBack.total === 0 && lDoneBAfterBack.total === bLDoneBefore.total && aDoneBAfterBack.total === bADoneBefore.total &&
      zReadBAfterBack.list.every((r) => r.readFlag !== 'N') && wReadBAfterBack.list.every((r) => r.readFlag !== 'N'),
    JSON.stringify({ submit: submitBLeader2 && submitBLeader2.state, curNodeId: infoB4 && infoB4.data && infoB4.data.curNodeId, tl: tTodoB7.count, lisiDone: `${bLDoneBefore.total}->${lDoneBAfterBack.total}`, adminDone: `${bADoneBefore.total}->${aDoneBAfterBack.total}`, lisiTodo: lReadBAfterBack.total, adminTodo: aReadBAfterBack.total })
  )
  if (!taskB_Hr2) throw new Error('实例 B 回退后人事待办未生成')

  // B-10 人事提交 → 并行双待办
  const submitHrB = await submitNative(T, taskB_Hr2, '人事审批同意（长假5天）')
  const infoB5 = await instInfo(A, instBId)
  const wTodoB4 = await todoOf(W, 'WANGWU', BUS_B)
  const lTodoB4 = await todoOf(L, 'LISI', BUS_B)
  const taskBH = wTodoB4.list.find((t) => t.nodeId === 'Handover')
  const taskBAr = lTodoB4.list.find((t) => t.nodeId === 'Archive')
  check(
    'B-10',
    '人事审批提交 → 分支汇合后进入并行网关：部门交接 WANGWU + 行政备案 LISI 同时生成',
    submitHrB && submitHrB.state === 'S' && infoB5 && infoB5.data && nodesOf(infoB5).join(',') === 'Archive,Handover' &&
      wTodoB4.count === 1 && lTodoB4.count === 1 && !!taskBH && !!taskBAr && String(taskBH.taskId) !== String(taskBAr.taskId),
    JSON.stringify({ submit: submitHrB && submitHrB.state, curNodeId: infoB5 && infoB5.data && infoB5.data.curNodeId, ww: wTodoB4.count, ls: lTodoB4.count })
  )
  if (!taskBH || !taskBAr) throw new Error('实例 B 并行双待办未生成')

  // B-11 并行期间转办不影响另一分支（LISI 将 Archive 转给 ZHANGSAN，再转回 LISI；WANGWU 的 Handover 仍在）
  const transAr1 = await L.post('/restOperate/taskAssign', { form: { procInstId: instBId, taskId: String(taskBAr.taskId), userToId: 'ZHANGSAN' } })
  const wTodoB5 = await todoOf(W, 'WANGWU', BUS_B)
  const lTodoB5 = await todoOf(L, 'LISI', BUS_B)
  const zTodoB3 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  const zArchiveTask = zTodoB3.list.find((t) => t.nodeId === 'Archive')
  const transAr2 = await Z.post('/restOperate/taskAssign', { form: { procInstId: instBId, taskId: String(taskBAr.taskId), userToId: 'LISI' } })
  const lTodoB6 = await todoOf(L, 'LISI', BUS_B)
  const zTodoB4 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  check(
    'B-11',
    'D-04：并行多待办按 taskId 精确转办：LISI 的 Archive 转给 ZHANGSAN 再转回 LISI；WANGWU 的 Handover 不受影响',
    transAr1.data && transAr1.data.state === 'S' && wTodoB5.count === 1 && wTodoB5.list[0].nodeId === 'Handover' && lTodoB5.count === 0 &&
      zArchiveTask && zArchiveTask.nodeId === 'Archive' && transAr2.data && transAr2.data.state === 'S' &&
      lTodoB6.count === 1 && lTodoB6.list[0].nodeId === 'Archive' && zTodoB4.count === 0 && wTodoB5.list.length === 1,
    JSON.stringify({ transfer1: transAr1.data, wwMid: wTodoB5.count, lsMid: lTodoB5.count, zsMid: zTodoB3.list.map((t) => t.nodeId), transfer2: transAr2.data, lsAfter: lTodoB6.count, zsAfter: zTodoB4.count })
  )

  // B-12 完成并行双分支 → 归档确认 → 结束
  const taskBH2 = (await todoOf(W, 'WANGWU', BUS_B)).list.find((t) => t.nodeId === 'Handover')
  const taskBAr2 = (await todoOf(L, 'LISI', BUS_B)).list.find((t) => t.nodeId === 'Archive')
  const submitBH = await submitNative(W, taskBH2, '部门交接完成（长假）')
  const stillWait = await instInfo(A, instBId)
  const zTodoB5 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  const submitBAr = await submitNative(L, taskBAr2, '行政备案完成（长假）')
  const infoB6 = await instInfo(A, instBId)
  const zTodoB6 = await todoOf(Z, 'ZHANGSAN', BUS_B)
  const taskConfirmB = zTodoB6.list.find((t) => t.nodeId === 'Confirm')
  const waitOk = stillWait && stillWait.data && nodesOf(stillWait).join(',') === 'Archive' && zTodoB5.count === 0
  const joinOk = submitBAr && submitBAr.state === 'S' && infoB6 && infoB6.data && infoB6.data.curNodeId === 'Confirm' && infoB6.data.currUser === 'ZHANGSAN' && taskConfirmB && taskConfirmB.assignee === 'ZHANGSAN'
  check('B-12', '长假并行汇合：逐一完成 Handover/Archive 后进入归档确认（ZHANGSAN）', !!submitBH && waitOk && joinOk, JSON.stringify({ submitBH: submitBH && submitBH.state, waitNode: stillWait && stillWait.data && stillWait.data.curNodeId, confirm: infoB6 && infoB6.data && infoB6.data.curNodeId, confirmAssignee: taskConfirmB && taskConfirmB.assignee }))
  if (!taskConfirmB) throw new Error('实例 B 归档确认待办未生成')

  const submitConfirmB = await submitNative(Z, taskConfirmB, '归档确认完成（长假）')
  const infoBEnd = await instInfo(A, instBId)
  const histBEnd = await historyOf(A, instBId)
  const histBIds = histBEnd.map((h) => h.nodeId)
  const startedB = await A.get(`/api/my/started?${qs({ busKey: BUS_B, pageNum: 1, pageSize: 10 })}`)
  const startedBRow = startedB.data && startedB.data.data ? startedB.data.data.list.find((r) => String(r.procInstId) === instBId) : null
  check(
    'B-13',
    '长假走到了完整路线：Submit→Leader→HrApprove→(回退 Leader→HrApprove)→Handover∥Archive→Confirm→End；发起列表已结束',
    submitConfirmB && submitConfirmB.state === 'S' && infoBEnd && infoBEnd.data && (infoBEnd.data.curNodeId === 'End' || String(infoBEnd.data.curNode).includes('已结束')) &&
      ['Submit', 'Leader', 'HrApprove', 'Handover', 'Archive', 'Confirm'].every((n) => histBIds.includes(n)) &&
      histBIds.filter((n) => n === 'HrApprove').length >= 2 && histBIds.filter((n) => n === 'Leader').length >= 2 &&
      !!startedBRow && String(startedBRow.runStat) === '0',
    JSON.stringify({ end: infoBEnd && infoBEnd.data && infoBEnd.data.curNode, historyCount: histBEnd.length, leaders: histBIds.filter((n) => n === 'Leader').length, hrs: histBIds.filter((n) => n === 'HrApprove').length, runStat: startedBRow && startedBRow.runStat })
  )

  /* ==================== 3. 实例 C：发起人=当前办理人（STARTER 跳过本人 + 发起人撤回/终止） ==================== */
  const varsC = {
    leaderUser: 'ADMIN',
    hrUser: 'TESTLEADER',
    handoverUser: 'WANGWU',
    archiveUser: 'LISI',
    ccVarUser: 'WANGWU',
    leaveDays: 1,
    comment: '发起人撤回与终止测试'
  }
  const startC = await A.get(`/restOperate/startProc?${qs({ procDefId: DEF_KEY, busKey: BUS_C, userName: 'ADMIN', variables: varsC })}`)
  const instC = startC.data && startC.data.data
  const instCId = instC ? String(instC.procInstId) : null
  state.instances.C = { busKey: BUS_C, procInstId: instCId }
  const lReadC = await readTodo(L, BUS_C)
  const aReadC = await readTodo(A, BUS_C)
  check(
    'C-01',
    '启动实例 C（发起人 ADMIN = 主管办理人 ADMIN）：到达主管审批；STARTER 知会因与当前办理人相同自动跳过，LISI（USER）仍收到待阅',
    startC.data && startC.data.state === 'S' && instC && instC.curNodeId === 'Leader' && instC.currUser === 'ADMIN' &&
      lReadC.total === 1 && lReadC.list[0].ccType === 'USER' && lReadC.list[0].receiver === 'LISI' && aReadC.total === 0,
    JSON.stringify({ curNodeId: instC && instC.curNodeId, currUser: instC && instC.currUser, lisiRead: lReadC.total, adminRead: aReadC.total })
  )
  if (!instC) throw new Error('实例 C 启动失败')
  const cTodo = await todoOf(A, 'ADMIN', BUS_C)
  const taskC = cTodo.list.find((t) => t.nodeId === 'Leader')
  const preC = await A.get(`/restOperate/getPreNodeInfo?${qs({ taskId: taskC.taskId })}`)
  const preCList = preC.data && Array.isArray(preC.data.data) ? preC.data.data : []
  const recallC = await A.post('/restOperate/back', {
    form: { taskId: String(taskC.taskId), nextNodeId: 'Submit', userName: 'ADMIN', variables: JSON.stringify({ action: 'Recall', comment: '发起人撤回至填写请假单', nextUser: 'ADMIN' }) }
  })
  const infoC2 = await instInfo(A, instCId)
  const cTodo2 = await todoOf(A, 'ADMIN', BUS_C)
  check(
    'C-02',
    '发起人撤回（待办回退到填写请假单）：getPreNodeInfo 含 Submit；撤回后 curNodeId=Submit、当前处理人 ADMIN',
    preC.data && preC.data.state === 'S' && preCList.some((n) => (n.nodeId || n) === 'Submit') &&
      recallC.data && recallC.data.state === 'S' && infoC2 && infoC2.data && infoC2.data.curNodeId === 'Submit' && infoC2.data.currUser === 'ADMIN' &&
      cTodo2.count === 1 && cTodo2.list[0].nodeId === 'Submit',
    JSON.stringify({ pre: preCList.map((n) => n.nodeId || n), recall: recallC.data && recallC.data.state, curNodeId: infoC2 && infoC2.data && infoC2.data.curNodeId, adminTodo: cTodo2.list.map((t) => t.nodeId) })
  )

  const terminateC = await A.post('/api/my/terminate', { json: { procInstId: instCId, comment: '测试结束终止实例 C' } })
  const cTodoAfter = await todoOf(A, 'ADMIN', BUS_C)
  const startedC = await A.get(`/api/my/started?${qs({ busKey: BUS_C, pageNum: 1, pageSize: 10 })}`)
  const startedCRow = startedC.data && startedC.data.data ? startedC.data.data.list.find((r) => String(r.procInstId) === instCId) : null
  check(
    'C-03',
    '发起人终止实例 C：返回 true；我的发起 runStat=0；ADMIN 待办清空',
    terminateC.data && terminateC.data.code === 0 && terminateC.data.data === true && !!startedCRow && String(startedCRow.runStat) === '0' && cTodoAfter.count === 0,
    JSON.stringify({ terminate: terminateC.data, runStat: startedCRow && startedCRow.runStat, todo: cTodoAfter.count })
  )

  /* ==================== 4. 流程实例查询 / 新版追踪 API / 导出已知缺口 ==================== */
  // 4.1 流程实例管理（如有 API）：使用 /api/designer/trace/{procInstId}
  const traceA = await A.get(`/api/designer/trace/${instAId}`)
  const traceData = traceA.data && traceA.data.data ? traceA.data.data : traceA.data
  check(
    'T-01',
    '新版设计器流程追踪 API（/api/designer/trace/{procInstId}）返回已结束实例追踪数据',
    traceA.status === 200 && traceA.data && traceA.data.code === 0 && !!traceData,
    traceData ? JSON.stringify(Array.isArray(traceData) ? { count: traceData.length } : Object.keys(traceData).slice(0, 8)) : traceA.text.slice(0, 180)
  )
  const viewRes = await A.get(`/api/designer/models/${STATE.modelId}/xml`)
  check('T-02', '新版设计器模型 XML 可读取（模型查看态/追踪态基础）', viewRes.data && viewRes.data.code === 0 && String(viewRes.data.data.xml || '').includes('id="LeaveFlow"'), `xmlLen=${viewRes.data && viewRes.data.data && viewRes.data.data.xml ? viewRes.data.data.xml.length : 0}`)

  // 4.2 导出（已知缺口 G-02：新模型 bpmn2 走旧接口会按 Oryx JSON 解析失败）
  const exportRes = await A.request(`/procOperate/exportModel?${qs({ modelIdAndName: `${STATE.modelId}:${STATE.modelName}` })}`)
  const exportOk = exportRes.status === 200 && /\.bpmn20\.xml|<\?xml/i.test(exportRes.text || '')
  check(
    'T-03',
    '流程定义管理导出新版模型（/procOperate/exportModel）返回 BPMN XML',
    exportOk,
    `status=${exportRes.status} body=${(exportRes.text || '').slice(0, 140).replace(/\n/g, ' ')}`,
    '新版模型（category=bpmn2）导出仍走经典 Oryx JSON 解析，exportModel 失败（G-02）'
  )
} catch (err) {
  errorCount++
  check('ERR', '脚本执行异常', false, err && err.stack ? err.stack.split('\n').slice(0, 3).join(' | ') : String(err))
} finally {
  const passed = results.filter((r) => r.ok).length
  const failed = results.length - passed
  summary.total = results.length
  summary.passed = passed
  summary.failed = failed
  summary.defects = defects
  summary.instances = state.instances
  fs.writeFileSync(OUT_DIR + 'leave_api_results.json', JSON.stringify({ summary, results }, null, 2))
  console.log('\n--- DEFECTS ---')
  console.log(defects.length ? JSON.stringify(defects, null, 2) : '(none)')
  console.log(`\nSUMMARY | total=${results.length} passed=${passed} failed=${failed} errorCount=${errorCount}`)
  console.log('INSTANCES=' + JSON.stringify(state.instances))
  if (failed > 0) process.exitCode = 1
}

function normSafe(obj, expr) {
  try {
    const parts = expr.split('.')
    let cur = obj && obj.data
    for (const p of parts) cur = cur ? cur[p] : undefined
    return typeof cur === 'number' ? cur : -1
  } catch {
    return -1
  }
}