/**
 * D-28 知会设置运行时联调：
 * 新设计器保存含 <activiti:ccConfig ccType="USER" ccValue="LISI"/> + STARTER 的 UserTask →
 * 部署 → ADMIN 启动（首节点自动完成，进入审批节点，审批人 ADMIN）→
 * TASK_CREATED 读取 extensionElements → LISI 待阅生成 → 标记已阅 → 已阅可查。
 *
 * 前置：后端 :8889；ADMIN/LISI 口令 admin。
 * 用法：node docs/测试/三期/p2_d28_cc_check.mjs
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
async function jsonCall(cookie, method, path, body) {
  const headers = { Cookie: cookie, 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined && body !== null) headers['Content-Type'] = 'application/json'
  const res = await fetch(BASE + path, { method, headers, body: body === undefined || body === null ? undefined : body })
  const text = await res.text()
  let json
  try {
    json = JSON.parse(text)
  } catch {
    json = { raw: text }
  }
  return json
}

const admin = await login('ADMIN')
const lisi = await login('LISI')
check('D28-01', 'ADMIN / LISI 登录', !!admin && !!lisi)

const stamp = Date.now()
const modelName = 'P2-D28-验证-' + stamp
const created = await jsonCall(admin, 'POST', '/api/designer/models', JSON.stringify({ name: modelName, description: 'D-28 知会联调', systemId: 4 }))
const modelId = created.data
check('D28-02', '新建新版模型', created.code === 0 && Number.isInteger(modelId), 'modelId=' + modelId)

const procKey = 'D28Proc_' + modelId
const pid = 'process_' + modelId
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${procKey}" name="${modelName}" isExecutable="true">
    <startEvent id="Start" />
    <userTask id="Submit" name="提交" />
    <userTask id="Approve" name="审批" activiti:assignee="ADMIN">
      <extensionElements>
        <activiti:ccConfig ccType="USER" ccValue="LISI" />
        <activiti:ccConfig ccType="STARTER" ccValue="" />
      </extensionElements>
    </userTask>
    <endEvent id="End" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="F2" sourceRef="Submit" targetRef="Approve" />
    <sequenceFlow id="F3" sourceRef="Approve" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${pid}">
    <bpmndi:BPMNPlane bpmnElement="${procKey}" id="P_${pid}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S1"><omgdc:Bounds x="100" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S2"><omgdc:Bounds x="200" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S3"><omgdc:Bounds x="360" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S4"><omgdc:Bounds x="520" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="136" y="138" /><omgdi:waypoint x="200" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="300" y="138" /><omgdi:waypoint x="360" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="460" y="138" /><omgdi:waypoint x="520" y="138" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
const saved = await jsonCall(admin, 'PUT', `/api/designer/models/${modelId}/xml`, JSON.stringify({ name: modelName, description: 'D-28', xml }))
check('D28-03', '保存含 activiti:ccConfig 的 XML', saved.code === 0 && saved.data.xml.includes('ccConfig ccType="USER" ccValue="LISI"'), JSON.stringify({ code: saved.code }))

const deployed = await jsonCall(admin, 'POST', `/api/designer/models/${modelId}/deploy`)
check('D28-04', '部署新版设计器流程', deployed.code === 0 && deployed.data.deploymentId, JSON.stringify(deployed.data || deployed))

const busKey = 'D28-BUS-' + stamp
const start = await jsonCall(admin, 'GET', `/restOperate/startProc?procDefId=${encodeURIComponent(procKey)}&busKey=${encodeURIComponent(busKey)}&userName=ADMIN&variables=${encodeURIComponent(JSON.stringify({ comment: '提交知会验证' }))}`)
check('D28-05', 'ADMIN 启动流程进入审批节点（审批人 ADMIN）', start.state === 'S', JSON.stringify(start).slice(0, 200))

await sleep(600)
const todo = await jsonCall(lisi, 'GET', `/api/my/read-todo?pageNum=1&pageSize=20&busKey=${encodeURIComponent(busKey)}`)
const records = (todo.data && todo.data.list) || []
check(
  'D28-06',
  'D-28 TASK_CREATED 生成待阅：LISI 待阅列表出现该实例记录（USER LISI）',
  todo.code === 0 && records.length === 1 && records[0].ccType === 'USER' && records[0].ccValue === 'LISI' && records[0].readFlag !== '1',
  JSON.stringify(records.map((r) => ({ id: r.id, ccType: r.ccType, ccValue: r.ccValue, title: r.title })))
)
const readRecordId = records[0] && records[0].id
let markResult = { code: -1 }
if (readRecordId) {
  markResult = await jsonCall(lisi, 'POST', '/api/my/read', JSON.stringify({ ids: [String(readRecordId)] }))
}
check('D28-07', 'LISI 标记已阅成功', markResult.code === 0, JSON.stringify(markResult))
const done = await jsonCall(lisi, 'GET', `/api/my/read-done?pageNum=1&pageSize=20&busKey=${encodeURIComponent(busKey)}`)
const doneRecords = (done.data && done.data.list) || []
check('D28-08', '已阅列表可查到该记录', done.code === 0 && doneRecords.length === 1 && doneRecords[0].ccValue === 'LISI', JSON.stringify(doneRecords.map((r) => ({ id: r.id, ccValue: r.ccValue }))))

// 审批节点任务仍归属 ADMIN（知会与办理人不混用）
const adminTodos = await jsonCall(admin, 'GET', '/restOperate/queryToDoTasks?userName=ADMIN')
const approveTask = (adminTodos.data || []).find((t) => t.busKey === busKey)
check('D28-09', '知会配置不影响办理人：审批任务仍在 ADMIN 待办', !!approveTask && approveTask.nodeId === 'Approve', JSON.stringify(approveTask || null))

console.log('RESULT=' + JSON.stringify({ modelId, modelName, busKey, readRecordId, deploymentId: deployed.data && deployed.data.deploymentId }))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
process.exit(failed.length ? 1 : 0)