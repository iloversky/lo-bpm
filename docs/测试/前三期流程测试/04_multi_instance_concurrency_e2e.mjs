/**
 * 多实例提交选人 + 并发安全 API 验证
 *
 * 流程 MultiInstanceDemo：
 *   Start → Leader(主管审批, ${leaderUser}) →
 *   Fork → ReviewMI(并行会审, 并行多实例 collection=${reviewers}, elementVariable=reviewer, assignee=${reviewer})
 *        → Approve(归档审批, ${approver})
 *   → Join → SeqMI(顺序复核, 顺序多实例 collection=${seqReviewers}, elementVariable=seqReviewer, assignee=${seqReviewer}) → End
 *
 * 覆盖：
 *   1. getNextNodeInfo 返回并行分支及多实例元数据（multi / multiInstanceType / collectionVariable / elementVariable）
 *   2. Leader 提交按节点选人：ReviewMI 3 人 → 生成 3 个并行多实例任务且分别派给 3 人；Approve 单人
 *   3. 并发提交同一流程实例的两个不同任务（并行最后一条会审 + 归档审批）→ 行锁串行，不串派、不丢任务
 *   4. 顺序多实例自动依次派给第 1/2/3 人并正常结束
 *   5. 并发重复提交同一任务 → 仅一次成功，另一次提示任务已处理
 *   6. 归档审批提交时给下游顺序多实例重新选人 → 覆盖集合变量并按新顺序派发
 *
 * 前置：后端 :8889 已启动，测试账号 ADMIN/ZHANGSAN/LISI/WANGWU/TESTLEADER/LILY 口令 admin。
 * 用法：node docs/测试/前三期流程测试/04_multi_instance_concurrency_e2e.mjs
 */
const API = 'http://127.0.0.1:8889'
const TS = Date.now()
const MODEL_NAME = `多实例并发验证-${TS}`
const PROC_KEY = `MultiInstanceDemo${TS}`
const results = []

function check(id, name, ok, detail = '') {
  results.push({ id, name, ok: !!ok, detail })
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
function client(cookie, userName) {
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
    return { status: res.status, data, text }
  }
  return {
    userName,
    get: (p) => request(p),
    post: (p, opts = {}) => request(p, { method: 'POST', ...opts }),
    put: (p, opts = {}) => request(p, { method: 'PUT', ...opts })
  }
}
function qs(params) {
  return Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null && v !== '')
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`)
    .join('&')
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const XML = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${PROC_KEY}" name="${MODEL_NAME}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Submit" name="填写申请" />
    <userTask id="Leader" name="主管审批" activiti:assignee="\${leaderUser}" />
    <parallelGateway id="Fork" name="并行处理" />
    <userTask id="ReviewMI" name="并行会审" activiti:assignee="\${reviewer}">
      <multiInstanceLoopCharacteristics isSequential="false" activiti:collection="\${reviewers}" activiti:elementVariable="reviewer" />
    </userTask>
    <userTask id="Approve" name="归档审批" activiti:assignee="\${approver}" />
    <parallelGateway id="Join" name="并行汇合" />
    <userTask id="SeqMI" name="顺序复核" activiti:assignee="\${seqReviewer}">
      <multiInstanceLoopCharacteristics isSequential="true" activiti:collection="\${seqReviewers}" activiti:elementVariable="seqReviewer" />
    </userTask>
    <endEvent id="End" name="结束" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="F1b" sourceRef="Submit" targetRef="Leader" />
    <sequenceFlow id="F2" sourceRef="Leader" targetRef="Fork" />
    <sequenceFlow id="F3" sourceRef="Fork" targetRef="ReviewMI" />
    <sequenceFlow id="F4" sourceRef="Fork" targetRef="Approve" />
    <sequenceFlow id="F5" sourceRef="ReviewMI" targetRef="Join" />
    <sequenceFlow id="F6" sourceRef="Approve" targetRef="Join" />
    <sequenceFlow id="F7" sourceRef="Join" targetRef="SeqMI" />
    <sequenceFlow id="F8" sourceRef="SeqMI" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${PROC_KEY}">
    <bpmndi:BPMNPlane bpmnElement="${PROC_KEY}" id="P_${PROC_KEY}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S_Start"><omgdc:Bounds x="40" y="202" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S_Submit"><omgdc:Bounds x="100" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Leader" id="S_Leader"><omgdc:Bounds x="230" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Fork" id="S_Fork"><omgdc:Bounds x="370" y="195" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="ReviewMI" id="S_ReviewMI"><omgdc:Bounds x="470" y="90" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S_Approve"><omgdc:Bounds x="470" y="250" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Join" id="S_Join"><omgdc:Bounds x="620" y="195" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="SeqMI" id="S_SeqMI"><omgdc:Bounds x="720" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S_End"><omgdc:Bounds x="870" y="202" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="76" y="220" /><omgdi:waypoint x="100" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F1b" id="E1b"><omgdi:waypoint x="200" y="220" /><omgdi:waypoint x="230" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="330" y="220" /><omgdi:waypoint x="370" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="395" y="195" /><omgdi:waypoint x="395" y="130" /><omgdi:waypoint x="470" y="130" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F4" id="E4"><omgdi:waypoint x="395" y="245" /><omgdi:waypoint x="395" y="290" /><omgdi:waypoint x="470" y="290" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F5" id="E5"><omgdi:waypoint x="570" y="130" /><omgdi:waypoint x="645" y="130" /><omgdi:waypoint x="645" y="195" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F6" id="E6"><omgdi:waypoint x="570" y="290" /><omgdi:waypoint x="645" y="290" /><omgdi:waypoint x="645" y="245" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F7" id="E7"><omgdi:waypoint x="670" y="220" /><omgdi:waypoint x="720" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F8" id="E8"><omgdi:waypoint x="820" y="220" /><omgdi:waypoint x="870" y="220" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`

const A = client(await login('ADMIN'), 'ADMIN')
const Z = client(await login('ZHANGSAN'), 'ZHANGSAN')
const L = client(await login('LISI'), 'LISI')
const W = client(await login('WANGWU'), 'WANGWU')
const T = client(await login('TESTLEADER'), 'TESTLEADER')
check('M-00', '测试账号登录成功', true)

async function createAndDeploy() {
  const created = await A.post('/api/designer/models', {
    json: { name: MODEL_NAME, description: '多实例与并发验证', systemId: 4 }
  })
  const modelId = created.data && created.data.data
  check('M-01', '创建验证模型', created.data?.code === 0 && Number.isInteger(modelId), `modelId=${modelId}`)
  if (!Number.isInteger(modelId)) throw new Error('创建模型失败: ' + created.text.slice(0, 300))
  const saved = await A.put(`/api/designer/models/${modelId}/xml`, {
    json: { name: MODEL_NAME, description: '多实例与并发验证', xml: XML }
  })
  check('M-02', '保存多实例流程 XML', saved.data?.code === 0, `code=${saved.data?.code} msg=${saved.data?.message || ''}`)
  const deployed = await A.post(`/api/designer/models/${modelId}/deploy`)
  check('M-03', '部署多实例流程', deployed.data?.code === 0, `code=${deployed.data?.code} msg=${deployed.data?.message || ''}`)
  if (deployed.data?.code !== 0) throw new Error('部署失败: ' + deployed.text.slice(0, 500))
  return modelId
}

async function todoList(c, busKey) {
  const r = await c.get(`/restOperate/todo?${qs({ userName: c.userName, variables: { pageNo: 1, pageSize: 100, busKey } })}`)
  return r.data && Array.isArray(r.data.data) ? r.data.data : []
}
async function startProc(busKey, vars) {
  const r = await A.get(`/restOperate/startProc?${qs({ procDefId: PROC_KEY, busKey, userName: 'ADMIN', variables: vars })}`)
  return { raw: r.data, inst: r.data?.data }
}
async function submitTask(c, task, extraVars = {}) {
  const r = await c.post('/restOperate/submit', {
    form: {
      userName: c.userName,
      taskId: String(task.taskId),
      actDefId: task.nodeId,
      variables: JSON.stringify({ action: 'Submit', comment: '多实例测试提交', ...extraVars })
    }
  })
  return r.data
}
const byNode = (tasks, nodeId) => tasks.filter((t) => t.nodeId === nodeId)
const usersOf = (tasks) => tasks.map((t) => t.assignee).sort().join(',')
const ids = (tasks) => tasks.map((t) => String(t.taskId)).sort().join(',')

try {
  const modelId = await createAndDeploy()
  const procDefs = await A.get('/api/process-defs')
  const def = (procDefs.data?.data || []).find((d) => d.key === PROC_KEY)
  check('M-04', '流程定义已部署并可查询', !!def, def ? `defId=${def.defId} version=${def.version}` : '')

  /* ==================== 实例 1：并行多实例 + 顺序多实例 + 并发提交 ==================== */
  const BUS1 = `MI-1-${TS}`
  const st1 = await startProc(BUS1, {
    leaderUser: 'ADMIN',
    approver: 'TESTLEADER',
    reviewers: ['ZHANGSAN'],
    seqReviewers: ['LISI', 'WANGWU']
  })
  const inst1 = st1.inst
  check('M-05', '启动实例 1 并到达主管审批(ADMIN)', st1.raw?.state === 'S' && inst1?.curNodeId === 'Leader' && inst1?.currUser === 'ADMIN', `procInstId=${inst1?.procInstId} curNode=${inst1?.curNodeId} user=${inst1?.currUser}`)
  if (!inst1) throw new Error('实例 1 启动失败')

  const leaderTasks = byNode(await todoList(A, BUS1), 'Leader')
  check('M-06', '主管审批待办唯一且处理人为 ADMIN', leaderTasks.length === 1 && leaderTasks[0].assignee === 'ADMIN', `tasks=${leaderTasks.map((t) => `${t.taskId}:${t.assignee}`).join(',')}`)
  const leaderTask = leaderTasks[0]

  const preview = await A.get(`/restOperate/getNextNodeInfo?${qs({
    procDefId: PROC_KEY,
    actDefId: 'Leader',
    procInstId: inst1.procInstId,
    variables: { userName: 'ADMIN' }
  })}`)
  const nodes = Array.isArray(preview.data?.data) ? preview.data.data : []
  const reviewNode = nodes.find((n) => n.nodeId === 'ReviewMI')
  const approveNode = nodes.find((n) => n.nodeId === 'Approve')
  check(
    'M-07',
    '下一节点接口返回并行分支及多实例元数据',
    preview.data?.state === 'S' && nodes.length === 2 && reviewNode?.parallel === true && reviewNode?.multi === true &&
      reviewNode?.multiInstanceType === 'parallel' && reviewNode?.collectionVariable === 'reviewers' && reviewNode?.elementVariable === 'reviewer' &&
      approveNode?.parallel === true && approveNode?.multi === false,
    JSON.stringify(nodes.map((n) => ({ id: n.nodeId, parallel: n.parallel, multi: n.multi, type: n.multiInstanceType, collection: n.collectionVariable, element: n.elementVariable })))
  )

  // 非多实例节点选 2 人应被后端拦截
  const badApprove = await submitTask(A, leaderTask, {
    nextAssignments: [
      { nodeId: 'ReviewMI', users: ['ZHANGSAN', 'LISI', 'WANGWU'] },
      { nodeId: 'Approve', users: ['TESTLEADER', 'LISI'] }
    ]
  })
  check('M-08', '普通节点提交 2 人被后端拦截且任务保留', badApprove?.state === 'F' && /只能选择一名处理人/.test(badApprove?.message || '') && byNode(await todoList(A, BUS1), 'Leader').length === 1, `state=${badApprove?.state} msg=${badApprove?.message}`)

  // 正常提交：ReviewMI 3 人，Approve TESTLEADER
  const leaderSubmit = await submitTask(A, leaderTask, {
    nextAssignments: [
      { nodeId: 'ReviewMI', users: ['ZHANGSAN', 'LISI', 'WANGWU'] },
      { nodeId: 'Approve', users: ['TESTLEADER'] }
    ]
  })
  const zT1 = await todoList(Z, BUS1)
  const lT1 = await todoList(L, BUS1)
  const wT1 = await todoList(W, BUS1)
  const tT1 = await todoList(T, BUS1)
  const zReview = byNode(zT1, 'ReviewMI')
  const lReview = byNode(lT1, 'ReviewMI')
  const wReview = byNode(wT1, 'ReviewMI')
  const approveTasks = byNode(tT1, 'Approve')
  check(
    'M-09',
    '提交后并行多实例生成 3 个任务并按所选 3 人一一分配，普通节点生成 1 个任务',
    leaderSubmit?.state === 'S' && zReview.length === 1 && lReview.length === 1 && wReview.length === 1 &&
      zReview[0].assignee === 'ZHANGSAN' && lReview[0].assignee === 'LISI' && wReview[0].assignee === 'WANGWU' &&
      approveTasks.length === 1 && approveTasks[0].assignee === 'TESTLEADER' &&
      new Set([zReview[0].taskId, lReview[0].taskId, wReview[0].taskId, approveTasks[0].taskId].map(String)).size === 4,
    JSON.stringify({ submit: leaderSubmit?.state, z: zReview.map((t) => `${t.taskId}:${t.assignee}`), l: lReview.map((t) => `${t.taskId}:${t.assignee}`), w: wReview.map((t) => `${t.taskId}:${t.assignee}`), t: approveTasks.map((t) => `${t.taskId}:${t.assignee}`) })
  )
  if (!zReview[0] || !lReview[0] || !wReview[0] || !approveTasks[0]) throw new Error('实例 1 并行任务缺失，后续测试中止')

  // 依次完成前两个并行会审任务
  const sZ = await submitTask(Z, zReview[0])
  const sL = await submitTask(L, lReview[0])
  check('M-10', '并行多实例前 2 个任务可独立完成，不提前离开汇合点', sZ?.state === 'S' && sL?.state === 'S' && byNode(await todoList(W, BUS1), 'ReviewMI').length === 1 && byNode(await todoList(T, BUS1), 'Approve').length === 1, `z=${sZ?.state} l=${sL?.state}`)

  // 并发提交：最后一个并行会审任务(WANGWU) + 归档审批任务(TESTLEADER)
  const [cW, cT] = await Promise.all([submitTask(W, wReview[0]), submitTask(T, approveTasks[0])])
  await sleep(300)
  const lT2 = await todoList(L, BUS1)
  const wT2 = await todoList(W, BUS1)
  const seqByL = byNode(lT2, 'SeqMI')
  const reviewLeft = [...byNode(await todoList(Z, BUS1), 'ReviewMI'), ...byNode(await todoList(L, BUS1), 'ReviewMI'), ...byNode(await todoList(W, BUS1), 'ReviewMI')]
  check(
    'M-11',
    '并发提交并行最后任务与归档审批：均成功，汇合后进入顺序多实例并派给第 1 人 LISI',
    cW?.state === 'S' && cT?.state === 'S' && reviewLeft.length === 0 && byNode(await todoList(T, BUS1), 'Approve').length === 0 &&
      seqByL.length === 1 && seqByL[0].assignee === 'LISI',
    JSON.stringify({ w: { state: cW?.state, msg: cW?.message }, t: { state: cT?.state, msg: cT?.message }, seqL: seqByL.map((x) => `${x.taskId}:${x.assignee}`), left: reviewLeft.length })
  )
  if (!seqByL[0]) throw new Error('实例 1 顺序多实例首个任务未生成')

  // 顺序多实例第 1 人完成 → 自动派给第 2 人 WANGWU
  const sSeq1 = await submitTask(L, seqByL[0])
  const seqByW = byNode(await todoList(W, BUS1), 'SeqMI')
  check('M-12', '顺序多实例第 1 人完成后自动派给第 2 人 WANGWU', sSeq1?.state === 'S' && seqByW.length === 1 && seqByW[0].assignee === 'WANGWU' && byNode(await todoList(L, BUS1), 'SeqMI').length === 0, JSON.stringify(seqByW.map((x) => `${x.taskId}:${x.assignee}`)))
  if (!seqByW[0]) throw new Error('实例 1 顺序多实例第 2 个任务未生成')
  const sSeq2 = await submitTask(W, seqByW[0])
  const ended1 = sSeq2?.state === 'S' && !byNode(await todoList(L, BUS1), 'SeqMI').length && !byNode(await todoList(W, BUS1), 'SeqMI').length
  check('M-13', '顺序多实例第 2 人完成后流程正常结束，无残留待办', ended1, `state=${sSeq2?.state} msg=${sSeq2?.message || ''}`)

  /* ==================== 实例 2：归档审批提交时给下游顺序多实例重新选人 ==================== */
  const BUS2 = `MI-2-${TS}`
  const st2 = await startProc(BUS2, {
    leaderUser: 'ADMIN',
    approver: 'LISI',
    reviewers: ['ZHANGSAN'],
    seqReviewers: ['LISI', 'WANGWU']
  })
  const inst2 = st2.inst
  const leader2 = byNode(await todoList(A, BUS2), 'Leader')[0]
  const ls2 = await submitTask(A, leader2, {
    nextAssignments: [
      { nodeId: 'ReviewMI', users: ['ZHANGSAN'] },
      { nodeId: 'Approve', users: ['LISI'] }
    ]
  })
  const zReview2 = byNode(await todoList(Z, BUS2), 'ReviewMI')[0]
  const lApprove2 = byNode(await todoList(L, BUS2), 'Approve')[0]
  const sz2 = await submitTask(Z, zReview2)
  const overrideSubmit = await submitTask(L, lApprove2, {
    nextAssignments: [{ nodeId: 'SeqMI', users: ['TESTLEADER', 'ZHANGSAN'] }]
  })
  const seqT2 = byNode(await todoList(T, BUS2), 'SeqMI')
  check(
    'M-14',
    '归档审批提交时重新选择顺序多实例人员：覆盖集合变量并派给新的第 1 人 TESTLEADER',
    inst2 && leader2 && ls2?.state === 'S' && zReview2 && lApprove2 && sz2?.state === 'S' && overrideSubmit?.state === 'S' &&
      seqT2.length === 1 && seqT2[0].assignee === 'TESTLEADER' && byNode(await todoList(L, BUS2), 'SeqMI').length === 0 && byNode(await todoList(W, BUS2), 'SeqMI').length === 0,
    JSON.stringify({ override: overrideSubmit?.state, msg: overrideSubmit?.message, seqT: seqT2.map((x) => `${x.taskId}:${x.assignee}`) })
  )
  if (seqT2[0]) {
    const sT2 = await submitTask(T, seqT2[0])
    const seqZ2 = byNode(await todoList(Z, BUS2), 'SeqMI')
    check('M-15', '重新选人后的顺序多实例第 2 人派给 ZHANGSAN', sT2?.state === 'S' && seqZ2.length === 1 && seqZ2[0].assignee === 'ZHANGSAN', JSON.stringify(seqZ2.map((x) => `${x.taskId}:${x.assignee}`)))
    if (seqZ2[0]) await submitTask(Z, seqZ2[0])
  }

  /* ==================== 实例 3：并发重复提交同一任务 ==================== */
  const BUS3 = `MI-3-${TS}`
  const st3 = await startProc(BUS3, {
    leaderUser: 'ADMIN',
    approver: 'LISI',
    reviewers: ['ZHANGSAN'],
    seqReviewers: ['WANGWU']
  })
  const leader3 = byNode(await todoList(A, BUS3), 'Leader')[0]
  const [d1, d2] = await Promise.all([submitTask(A, leader3), submitTask(A, leader3)])
  const dupSuccess = [d1, d2].filter((r) => r?.state === 'S').length
  const dupFail = [d1, d2].filter((r) => r?.state === 'F').length
  const dupZ = byNode(await todoList(Z, BUS3), 'ReviewMI')
  const dupL = byNode(await todoList(L, BUS3), 'Approve')
  check(
    'M-16',
    '并发重复提交同一任务：仅 1 次成功、另 1 次被任务已处理拦截，下游不重复生成任务',
    st3.inst && leader3 && dupSuccess === 1 && dupFail === 1 && dupZ.length === 1 && dupL.length === 1 &&
      [d1, d2].some((r) => /任务已处理或不存在/.test(r?.message || '')),
    JSON.stringify({ success: dupSuccess, fail: dupFail, messages: [d1?.message, d2?.message], z: dupZ.length, l: dupL.length })
  )

  /* ==================== 实例 4：集合型多实例无候选人拦截 ==================== */
  const BUS4 = `MI-4-${TS}`
  await startProc(BUS4, { leaderUser: 'ADMIN', approver: 'LISI', reviewers: ['ZHANGSAN'], seqReviewers: ['WANGWU'] })
  const leader4 = byNode(await todoList(A, BUS4), 'Leader')[0]
  const emptyAssign = await submitTask(A, leader4, { nextAssignments: [{ nodeId: 'ReviewMI', users: [] }, { nodeId: 'Approve', users: ['LISI'] }] })
  check('M-17', '多实例节点提交空候选人被后端拦截', emptyAssign?.state === 'F' && /不完整/.test(emptyAssign?.message || '') && byNode(await todoList(A, BUS4), 'Leader').length === 1, `state=${emptyAssign?.state} msg=${emptyAssign?.message}`)

  const passed = results.filter((r) => r.ok).length
  console.log(`\nSUMMARY ${passed}/${results.length} passed | modelId=${modelId} | procKey=${PROC_KEY}`)
  if (passed !== results.length) process.exitCode = 1
} catch (e) {
  console.error('FATAL', e)
  process.exitCode = 1
}