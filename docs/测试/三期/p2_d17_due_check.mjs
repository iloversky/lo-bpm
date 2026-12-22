/**
 * D-17 到期日期部署验证：
 * 新设计器保存 userTask activiti:dueDate="P1D" → 部署 → 启动走到节点 →
 * 待办任务 dueDate 有值（对应 ACT_RU_TASK.DUE_DATE_，约当前+1 天）。
 *
 * 用法：node docs/测试/三期/p2_d17_due_check.mjs
 */
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { execFileSync } from 'node:child_process'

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
  try {
    return JSON.parse(text)
  } catch {
    return { raw: text }
  }
}

const admin = await login('ADMIN')
const stamp = Date.now()
const modelName = 'P2-D17-验证-' + stamp
const created = await jsonCall(admin, 'POST', '/api/designer/models', JSON.stringify({ name: modelName, description: 'D-17 到期日期部署验证', systemId: 4 }))
const modelId = created.data
check('D17-01', '新建新版模型', created.code === 0 && Number.isInteger(modelId), 'modelId=' + modelId)

const procKey = 'D17Proc_' + modelId
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${procKey}" name="${modelName}" isExecutable="true">
    <startEvent id="Start" />
    <userTask id="Submit" name="提交" />
    <userTask id="Approve" name="到期审批" activiti:assignee="ADMIN" activiti:dueDate="P1D" />
    <endEvent id="End" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="F2" sourceRef="Submit" targetRef="Approve" />
    <sequenceFlow id="F3" sourceRef="Approve" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${procKey}">
    <bpmndi:BPMNPlane bpmnElement="${procKey}" id="P_${procKey}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S1"><omgdc:Bounds x="100" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S2"><omgdc:Bounds x="190" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S3"><omgdc:Bounds x="340" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S4"><omgdc:Bounds x="500" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="136" y="138" /><omgdi:waypoint x="190" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="290" y="138" /><omgdi:waypoint x="340" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="440" y="138" /><omgdi:waypoint x="500" y="138" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
const saved = await jsonCall(admin, 'PUT', `/api/designer/models/${modelId}/xml`, JSON.stringify({ name: modelName, description: 'D-17', xml }))
check('D17-02', '保存含 activiti:dueDate="P1D" 的 XML', saved.code === 0 && saved.data.xml.includes('activiti:dueDate="P1D"'), JSON.stringify({ code: saved.code }))

const deployed = await jsonCall(admin, 'POST', `/api/designer/models/${modelId}/deploy`)
check('D17-03', '部署流程', deployed.code === 0 && deployed.data.deploymentId, JSON.stringify(deployed.data || deployed))

const busKey = 'D17-BUS-' + stamp
const start = await jsonCall(admin, 'GET', `/restOperate/startProc?procDefId=${encodeURIComponent(procKey)}&busKey=${encodeURIComponent(busKey)}&userName=ADMIN&variables=${encodeURIComponent(JSON.stringify({ comment: '到期验证' }))}`)
check('D17-04', start.state === 'S', JSON.stringify(start).slice(0, 180))

await sleep(600)
const todo = await jsonCall(admin, 'GET', '/restOperate/queryToDoTasks?userName=ADMIN')
const tasks = Array.isArray(todo.data) ? todo.data : []
const task = tasks.find((t) => t && t.busKey === busKey)

// legacy queryToDoTasks 未透出 dueDate，直接查 ACT_RU_TASK.DUE_DATE_（MySQL 探针）
function queryDbDueDate(taskId) {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'due-probe-'))
  const src = `import java.sql.*;
public class DueProbe {
  public static void main(String[] a) throws Exception {
    Class.forName("com.mysql.jdbc.Driver");
    Connection c = DriverManager.getConnection("jdbc:mysql://127.0.0.1:3306/activiti?useUnicode=true&characterEncoding=utf8&useSSL=false", "root", "Root@123456");
    PreparedStatement ps = c.prepareStatement("SELECT DUE_DATE_ FROM ACT_RU_TASK WHERE ID_ = ?");
    ps.setString(1, a[0]);
    ResultSet rs = ps.executeQuery();
    if (rs.next()) {
      Timestamp ts = rs.getTimestamp(1);
      System.out.println(ts == null ? "NULL" : String.valueOf(ts.getTime()));
    } else {
      System.out.println("NOT_FOUND");
    }
    c.close();
  }
}`
  const javaFile = path.join(tmpDir, 'DueProbe.java')
  fs.writeFileSync(javaFile, src, 'utf8')
  const jar = path.join(os.homedir(), '.m2', 'repository', 'mysql', 'mysql-connector-java', '5.1.47', 'mysql-connector-java-5.1.47.jar')
  execFileSync('javac', ['-cp', jar, javaFile], { stdio: 'pipe' })
  const out = execFileSync('java', ['-cp', `${tmpDir}${path.delimiter}${jar}`, 'DueProbe', taskId], { stdio: 'pipe' }).toString().trim()
  return out === 'NULL' || out === 'NOT_FOUND' ? null : Number(out)
}
let dueMs = NaN
if (task) {
  try {
    const ms = queryDbDueDate(String(task.id))
    if (ms !== null) dueMs = ms
  } catch (error) {
    console.log('DB_PROBE_ERROR', error instanceof Error ? error.message : String(error))
  }
}
const diffHours = Number.isFinite(dueMs) ? (dueMs - Date.now()) / 3600000 : NaN
check(
  'D17-05',
  !!task && Number.isFinite(dueMs) && diffHours > 23 && diffHours < 25,
  JSON.stringify({
    taskId: task && task.id,
    dueDate: Number.isFinite(dueMs) ? new Date(dueMs).toISOString() : null,
    diffHours: Number.isFinite(diffHours) ? Number(diffHours.toFixed(2)) : null
  })
)

console.log('RESULT=' + JSON.stringify({ modelId, modelName, procKey, busKey, deploymentId: deployed.data && deployed.data.deploymentId }))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
process.exit(failed.length ? 1 : 0)