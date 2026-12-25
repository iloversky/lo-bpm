/**
 * P1 D-07 / D-08 真实链路验证：
 *  - D-07：新设计器保存 XML+SVG → 后端 Batik 生成 PNG 缩略图 → 缩略图接口可读 + 列表分类为 bpmn2
 *  - D-08：部署新设计器流程 → ADMIN 启动（自动完成首个提交节点）→ LISI 待办 → LISI 提交审批 →
 *          流程结束进入历史（追踪接口 activeNodeIds 为空）
 *
 * 前置：后端 :8889 运行中；ADMIN/LISI 口令 admin。
 * 用法：node docs/测试/三期/p1_d07_d08_check.mjs
 */
const BASE = 'http://127.0.0.1:8889'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
function check(name, ok, detail = '') {
  results.push({ name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
}

async function login(username, password = 'admin') {
  const res = await fetch(BASE + '/login', {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `username=${encodeURIComponent(username)}&password=${encodeURIComponent(password)}`
  })
  return (res.headers.get('set-cookie') || '').split(';')[0]
}
async function call(cookie, method, path, body, contentType = 'application/json') {
  const headers = { Cookie: cookie, 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined && body !== null) headers['Content-Type'] = contentType
  const res = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined || body === null ? undefined : body
  })
  return res
}
async function jsonCall(cookie, method, path, body, contentType) {
  const res = await call(cookie, method, path, body, contentType)
  const text = await res.text()
  let json
  try {
    json = JSON.parse(text)
  } catch {
    json = { raw: text }
  }
  return { status: res.status, json, headers: res.headers }
}

const adminCookie = await login('ADMIN')
const lisiCookie = await login('LISI')
check('D7D8-01', 'ADMIN / LISI 登录获取会话', !!adminCookie && !!lisiCookie)

const stamp = Date.now()
const modelName = 'D7D8-验证-' + stamp
const created = await jsonCall(adminCookie, 'POST', '/api/designer/models', JSON.stringify({
  name: modelName,
  description: 'D-07/D-08 端到端验证',
  systemId: 4
}))
const modelId = created.json.data
check('D7D8-02', '新建新版模型成功', created.json.code === 0 && Number.isInteger(modelId), `modelId=${modelId}`)

const procKey = 'D8Proc_' + modelId
const pid = 'process_' + modelId
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" typeLanguage="http://www.w3.org/2001/XMLSchema" expressionLanguage="http://www.w3.org/1999/XPath" targetNamespace="http://www.activiti.org/processdef">
  <process id="${procKey}" name="${modelName}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Submit" name="提交申请" />
    <userTask id="Approve" name="审批" activiti:assignee="LISI" />
    <endEvent id="End" name="结束" />
    <sequenceFlow id="Flow_1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="Flow_2" sourceRef="Submit" targetRef="Approve" />
    <sequenceFlow id="Flow_3" sourceRef="Approve" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_${pid}">
    <bpmndi:BPMNPlane bpmnElement="${procKey}" id="BPMNPlane_${pid}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S_Start"><omgdc:Bounds x="120" y="160" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S_Submit"><omgdc:Bounds x="220" y="138" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S_Approve"><omgdc:Bounds x="380" y="138" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S_End"><omgdc:Bounds x="540" y="160" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="Flow_1" id="E_1"><omgdi:waypoint x="156" y="178" /><omgdi:waypoint x="220" y="178" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="Flow_2" id="E_2"><omgdi:waypoint x="320" y="178" /><omgdi:waypoint x="380" y="178" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="Flow_3" id="E_3"><omgdi:waypoint x="480" y="178" /><omgdi:waypoint x="540" y="178" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
const svg = `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="620" height="360" viewBox="0 0 620 360">
  <rect x="0" y="0" width="620" height="360" fill="#ffffff" />
  <circle cx="138" cy="178" r="18" fill="none" stroke="#222" stroke-width="2" />
  <rect x="220" y="138" width="100" height="80" rx="10" fill="#fff" stroke="#222" stroke-width="2" />
  <rect x="380" y="138" width="100" height="80" rx="10" fill="#f1f5ff" stroke="#4f46e5" stroke-width="2" />
  <circle cx="558" cy="178" r="18" fill="none" stroke="#222" stroke-width="4" />
  <line x1="156" y1="178" x2="220" y2="178" stroke="#222" stroke-width="2" />
  <line x1="320" y1="178" x2="380" y2="178" stroke="#222" stroke-width="2" />
  <line x1="480" y1="178" x2="540" y2="178" stroke="#222" stroke-width="2" />
</svg>`

const saved = await jsonCall(adminCookie, 'PUT', `/api/designer/models/${modelId}/xml`, JSON.stringify({
  name: modelName,
  description: 'D-07/D-08 端到端验证（已保存）',
  xml,
  svg
}))
check('D7D8-03', '保存 XML + SVG 成功', saved.json.code === 0 && saved.json.data.xml.includes('D8Proc_'), JSON.stringify({ code: saved.json.code }))

const thumbRes = await call(adminCookie, 'GET', `/api/designer/models/${modelId}/thumbnail`)
const thumbBuf = Buffer.from(await thumbRes.arrayBuffer())
const isPng = thumbBuf.length > 8 && thumbBuf[0] === 0x89 && thumbBuf[1] === 0x50 && thumbBuf[2] === 0x4e && thumbBuf[3] === 0x47
check(
  'D7D8-04',
  'D-07 缩略图：保存后 GET /thumbnail 返回 200 image/png 且为 PNG 字节',
  thumbRes.status === 200 && (thumbRes.headers.get('content-type') || '').includes('image/png') && isPng,
  JSON.stringify({ status: thumbRes.status, contentType: thumbRes.headers.get('content-type'), bytes: thumbBuf.length })
)

const listRes = await jsonCall(adminCookie, 'GET', `/api/models?pageNum=1&pageSize=50&modelName=${encodeURIComponent(modelName)}`)
const row = (listRes.json.data.list || []).find((m) => m.modelId === modelId)
check('D7D8-05', 'D-07 列表返回该新版模型且 category=bpmn2', !!row && row.category === 'bpmn2', JSON.stringify(row))

const deployed = await jsonCall(adminCookie, 'POST', `/api/designer/models/${modelId}/deploy`)
const deployInfo = deployed.json.data || {}
check(
  'D7D8-06',
  '新版设计器部署成功，生成流程定义版本',
  deployed.json.code === 0 && deployInfo.processDefinitionKey === procKey && deployInfo.version === 1,
  JSON.stringify(deployInfo)
)

const busKey = 'D8-BUS-' + stamp
const startRes = await jsonCall(
  adminCookie,
  'GET',
  `/restOperate/startProc?procDefId=${encodeURIComponent(procKey)}&busKey=${encodeURIComponent(busKey)}&userName=ADMIN&variables=${encodeURIComponent(JSON.stringify({ comment: '提交申请' }))}`
)
const startData = startRes.json.data || {}
const instId = startData.id || startData.procInstId
check('D7D8-07', 'D-08 启动流程成功（首个提交节点自动完成，进入审批节点）', startRes.json.state === 'S' && !!instId, JSON.stringify(startRes.json).slice(0, 220))

await sleep(500)
const lisiTodos = await jsonCall(lisiCookie, 'GET', '/restOperate/queryToDoTasks?userName=LISI')
const lisiTask = (lisiTodos.json.data || []).find((t) => String(t.procInstId) === String(instId))
check(
  'D7D8-08',
  'D-08 LISI 待办中出现该实例的审批任务',
  lisiTodos.json.state === 'S' && !!lisiTask && lisiTask.nodeId === 'Approve',
  JSON.stringify(lisiTask || null)
)

let submitRes = { json: { state: 'SKIP' } }
if (lisiTask) {
  const form = new URLSearchParams({
    userName: 'LISI',
    taskId: String(lisiTask.id),
    actDefId: 'Approve',
    variables: JSON.stringify({ comment: '同意' })
  })
  submitRes = await jsonCall(lisiCookie, 'POST', '/restOperate/submit', form.toString(), 'application/x-www-form-urlencoded')
}
check('D7D8-09', 'D-08 LISI 提交审批成功', submitRes.json.state === 'S', JSON.stringify(submitRes.json).slice(0, 200))

await sleep(500)
const trace = await jsonCall(adminCookie, 'GET', `/api/designer/trace/${instId}`)
const traceData = trace.json.data || {}
check(
  'D7D8-10',
  'D-08 流程结束进入历史：追踪接口返回 XML，活动节点为空，历史可查',
  trace.json.code === 0 &&
    !!traceData.xml &&
    traceData.procDefId &&
    Array.isArray(traceData.activeNodeIds) &&
    traceData.activeNodeIds.length === 0,
  JSON.stringify({ procInstId: instId, procDefId: traceData.procDefId, activeNodeIds: traceData.activeNodeIds, comments: (traceData.comments || []).length })
)

console.log('RESULT=' + JSON.stringify({ modelId, modelName, procKey, instId, busKey, deploymentId: deployInfo.deploymentId }))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
process.exit(failed.length ? 1 : 0)