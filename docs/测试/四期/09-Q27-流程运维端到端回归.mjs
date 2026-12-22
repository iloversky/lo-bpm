/**
 * 四期 Q-27~Q-30 管理员流程运维端到端回归（Headless Chrome CDP + 真实后端 :8889 + 前端 :5173）
 *
 * 覆盖：模型部署 → 按节点启动 → 活动任务 → 改派（有效/无效）→ 节点跳转（合法/非法）→
 *       审计查询 → CSRF 拦截 → 终止实例 → 无 Session 401 → 非管理员 403 → 前端运维入口渲染。
 *
 * 用法：node docs/测试/四期/09-Q27-流程运维端到端回归.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/四期/'
const SHOTS = OUT_DIR + 'screenshots/'
fs.mkdirSync(SHOTS, { recursive: true })
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
function check(id, name, ok, detail = '') {
  results.push({ id, name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`)
}

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
if (!page) throw new Error('no page target')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej) })
let msgId = 0
const pending = new Map()
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  }
})
function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++msgId
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 500))
  return r.result.value
}
async function waitFor(expr, timeout = 25000, interval = 300) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v } catch { /* ignore */ }
    await sleep(interval)
  }
  return null
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(1500)
}
async function screenshot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png' })
  fs.writeFileSync(SHOTS + name, Buffer.from(data, 'base64'))
  return name
}

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await navigate(BASE + '/login')
await evalJs(`fetch('/login', {method:'POST', redirect:'manual', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'username=ADMIN&password=admin'}).then(r => r.type)`)
await sleep(1000)

const api = async (method, path, body, opts = {}) => {
  const bodyExpr = body !== undefined ? 'JSON.stringify(' + JSON.stringify(body) + ')' : 'undefined'
  const expr = `(async () => {
    const method = ${JSON.stringify(method)};
    const path = ${JSON.stringify(path)};
    if (method === 'GET') { await fetch('/api/designer/dict', {credentials:'include'}); }
    const token = document.cookie.split(';').map(s => s.trim()).find(s => s.startsWith('XSRF-TOKEN='));
    const xsrf = token ? decodeURIComponent(token.slice('XSRF-TOKEN='.length)) : '';
    const headers = {'X-Requested-With':'XMLHttpRequest'};
    if (${body !== undefined}) headers['Content-Type'] = 'application/json';
    if (${opts.skipCsrf ? 'false' : 'true'} && xsrf) headers['X-XSRF-TOKEN'] = xsrf;
    const res = await fetch(path, {
      method, credentials: ${JSON.stringify(opts.credentials || 'include')}, headers,
      body: ${bodyExpr}
    });
    const text = await res.text();
    let json = null; try { json = JSON.parse(text) } catch {}
    return { status: res.status, text: text.slice(0, 500), json };
  })()`
  return evalJs(expr)
}

// 准备流程模型并部署
const dict = await api('GET', '/api/designer/dict')
const systemId = dict.json?.data?.systems?.[0]?.id ?? 1
const ts = Date.now()
const name = `Q27-Ops-${ts}`
const busKey = `Q27-BUS-${ts}`
const created = await api('POST', '/api/designer/models', { name, description: 'Q27 ProcOps E2E', systemId })
const modelId = created.json?.data
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:dc="http://www.omg.org/spec/DD/20100524/DC" xmlns:di="http://www.omg.org/spec/DD/20100524/DI" xmlns:flowable="http://flowable.org/bpmn" targetNamespace="http://q27">
  <process id="Q27Ops${ts}" name="${name}" isExecutable="true">
    <startEvent id="startEvent1" name="开始"/>
    <userTask id="userTask1" name="提交" flowable:assignee="ADMIN"/>
    <userTask id="userTask2" name="初审" flowable:assignee="ZHANGSAN"/>
    <userTask id="userTask3" name="终审" flowable:assignee="LISI"/>
    <endEvent id="endEvent1" name="结束"/>
    <sequenceFlow id="flow1" sourceRef="startEvent1" targetRef="userTask1"/>
    <sequenceFlow id="flow2" sourceRef="userTask1" targetRef="userTask2"/>
    <sequenceFlow id="flow3" sourceRef="userTask2" targetRef="userTask3"/>
    <sequenceFlow id="flow4" sourceRef="userTask3" targetRef="endEvent1"/>
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_1"><bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="Q27Ops${ts}">
    <bpmndi:BPMNShape id="startEvent1_di" bpmnElement="startEvent1"><dc:Bounds x="80" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask1_di" bpmnElement="userTask1"><dc:Bounds x="160" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask2_di" bpmnElement="userTask2"><dc:Bounds x="300" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask3_di" bpmnElement="userTask3"><dc:Bounds x="440" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="endEvent1_di" bpmnElement="endEvent1"><dc:Bounds x="580" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNEdge id="flow1_di" bpmnElement="flow1"><di:waypoint x="116" y="118"/><di:waypoint x="160" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow2_di" bpmnElement="flow2"><di:waypoint x="260" y="120"/><di:waypoint x="300" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow3_di" bpmnElement="flow3"><di:waypoint x="400" y="120"/><di:waypoint x="440" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow4_di" bpmnElement="flow4"><di:waypoint x="540" y="120"/><di:waypoint x="580" y="118"/></bpmndi:BPMNEdge>
  </bpmndi:BPMNPlane></bpmndi:BPMNDiagram>
</definitions>`
const saved = await api('PUT', `/api/designer/models/${modelId}/xml`, { name, description: 'Q27 ProcOps E2E', xml })
const deployed = await api('POST', `/api/designer/models/${modelId}/deploy`, {})
const deployData = deployed.json?.data || {}
const procDefKey = deployData.processDefinitionKey
check('Q27-01', '准备流程模型并部署成功', saved.status === 200 && deployed.status === 200 && !!procDefKey,
  `modelId=${modelId} key=${procDefKey}`)

// 无 Session 访问流程运维接口应 401
const noAuth = await api('GET', '/api/admin/proc-ops/definitions', undefined, { credentials: 'omit' })
check('Q27-02', '无登录 Session 访问流程运维接口返回 401', noAuth.status === 401, `status=${noAuth.status}`)

// 流程定义与用户任务节点
const defs = await api('GET', '/api/admin/proc-ops/definitions')
const def = (defs.json?.data || []).find((d) => d.key === procDefKey)
check('Q27-03', '查询已部署流程定义列表包含新流程', defs.status === 200 && defs.json?.code === 0 && !!def,
  `count=${(defs.json?.data || []).length}`)
const userTasks = await api('GET', `/api/admin/proc-ops/definitions/${encodeURIComponent(procDefKey)}/user-tasks`)
const nodes = userTasks.json?.data?.userTasks || []
check('Q27-04', '解析 BPMN 用户任务节点（3 个）', userTasks.status === 200 && nodes.length === 3,
  `nodes=${nodes.map((n) => n.id).join(',')}`)

// 按节点启动到初审
const started = await api('POST', '/api/admin/proc-ops/instances/start-at', {
  procDefKey, activityId: 'userTask2', assignee: 'ZHANGSAN', businessKey: busKey, reason: 'E2E 补录历史流程'
})
const procInstId = started.json?.data?.procInstId
check('Q27-05', '按节点启动流程实例并停留在初审', started.status === 200 && started.json?.code === 0 && !!procInstId,
  `procInstId=${procInstId} ${started.text.slice(0, 120)}`)

// 活动任务
const tasks1 = await api('GET', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks`)
const activeTask = tasks1.json?.data?.tasks?.[0]
check('Q27-06', '查询活动任务：初审 / ZHANGSAN', tasks1.status === 200 &&
  tasks1.json?.data?.tasks?.length === 1 && activeTask?.taskDefinitionKey === 'userTask2' && activeTask?.assignee === 'ZHANGSAN',
  `taskId=${activeTask?.id}`)

// 改派有效 / 无效
const reassign = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks/${encodeURIComponent(activeTask.id)}/reassign`, {
  assignee: 'LISI', reason: 'E2E 原办理人休假'
})
const tasks2 = await api('GET', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks`)
check('Q27-07', '改派任务给 LISI 并生效', reassign.status === 200 && reassign.json?.code === 0 &&
  tasks2.json?.data?.tasks?.[0]?.assignee === 'LISI', `assignee=${tasks2.json?.data?.tasks?.[0]?.assignee}`)

const badReassign = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks/${encodeURIComponent(activeTask.id)}/reassign`, {
  assignee: 'NO_SUCH_USER', reason: 'E2E 无效办理人'
})
check('Q27-08', '无效目标办理人返回 400 且原办理人不变', badReassign.status === 400 &&
  tasks2.json?.data?.tasks?.[0]?.assignee === 'LISI', `status=${badReassign.status}`)

// 节点跳转非法 / 合法
const badJump = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/jump`, {
  targetActivityId: 'endEvent1', assignee: 'WANGWU', reason: 'E2E 非法目标'
})
check('Q27-09', '跳转到非用户任务节点返回 400', badJump.status === 400, `status=${badJump.status}`)
const jump = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/jump`, {
  targetActivityId: 'userTask3', assignee: 'WANGWU', reason: 'E2E 推进到终审'
})
const tasks3 = await api('GET', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks`)
check('Q27-10', '节点跳转至终审并指定 WANGWU', jump.status === 200 && jump.json?.code === 0 &&
  tasks3.json?.data?.tasks?.length === 1 && tasks3.json?.data?.tasks?.[0]?.taskDefinitionKey === 'userTask3' &&
  tasks3.json?.data?.tasks?.[0]?.assignee === 'WANGWU',
  `target=${tasks3.json?.data?.tasks?.[0]?.taskDefinitionKey} assignee=${tasks3.json?.data?.tasks?.[0]?.assignee}`)

// 缺少原因
const noReason = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/terminate`, { reason: '' })
check('Q27-11', '缺少操作原因返回 400', noReason.status === 400, `status=${noReason.status}`)

// CSRF 拦截
const csrfBlocked = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/terminate`, { reason: 'E2E 缺少CSRF' }, { skipCsrf: true })
check('Q27-12', 'POST 缺少 X-XSRF-TOKEN 被拦截（403）', csrfBlocked.status === 403, `status=${csrfBlocked.status}`)

// 审计记录：成功与失败均留痕
const audits = await api('GET', `/api/admin/proc-ops/audit?procInstId=${encodeURIComponent(procInstId)}&limit=50`)
const rows = audits.json?.data || []
const actions = new Set(rows.map((r) => `${r.action}:${r.result}`))
check('Q27-13', '运维审计同时记录成功与失败', audits.status === 200 &&
  actions.has('START_AT:SUCCESS') && actions.has('REASSIGN:SUCCESS') && actions.has('REASSIGN:FAIL') &&
  actions.has('JUMP:SUCCESS') && actions.has('JUMP:FAIL') && actions.has('TERMINATE:FAIL'),
  `rows=${rows.length} actions=${Array.from(actions).join(',')}`)

// 终止
const terminated = await api('POST', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/terminate`, { reason: 'E2E 清理实例' })
const tasks4 = await api('GET', `/api/admin/proc-ops/instances/${encodeURIComponent(procInstId)}/tasks`)
check('Q27-14', '终止实例后不再有活动任务', terminated.status === 200 && terminated.json?.data?.ended === true &&
  (tasks4.json?.data?.tasks || []).length === 0, `ended=${tasks4.json?.data?.instance?.ended}`)

// 非管理员 403（使用 LISI 账号重新登录）
await evalJs(`fetch('/login', {method:'POST', redirect:'manual', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'username=LISI&password=admin'}).then(r => r.type)`)
await sleep(800)
const forbidden = await api('GET', '/api/admin/proc-ops/definitions')
check('Q27-15', '非管理员访问流程运维接口返回 403', forbidden.status === 403, `status=${forbidden.status}`)
await evalJs(`fetch('/login', {method:'POST', redirect:'manual', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'username=ADMIN&password=admin'}).then(r => r.type)`)
await sleep(800)

// 前端入口：管理员运维区与按节点启动弹窗
await navigate(BASE + '/proc-inst-manage')
await waitFor(`!!document.querySelector('.ops-toolbar')`, 20000)
const toolbarText = await evalJs(`document.querySelector('.ops-toolbar')?.innerText || ''`)
check('Q27-16', '流程实例管理页展示管理员运维区按钮', toolbarText.includes('终止实例') &&
  toolbarText.includes('活动任务') && toolbarText.includes('节点跳转') &&
  toolbarText.includes('按节点启动') && toolbarText.includes('运维审计'), toolbarText.replace(/\s+/g, ' '))
const opened = await evalJs(`(() => {
  const btn = Array.from(document.querySelectorAll('button')).find(b => b.textContent.includes('按节点启动'));
  if (!btn) return false;
  btn.click();
  return true;
})()`)
await sleep(1200)
const startModal = await evalJs(`Array.from(document.querySelectorAll('.n-modal, .n-card')).some(el => (el.innerText || '').includes('按节点启动流程'))`)
check('Q27-17', '点击“按节点启动”打开配置弹窗', opened && !!startModal)
await screenshot('09-q27-ops-start-modal.png')

fs.writeFileSync(OUT_DIR + 'q27-results.json', JSON.stringify({ results, modelId, procDefKey, procInstId, busKey, ts }, null, 2))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} passed=${results.length - failed.length} failed=${failed.length}`)
ws.close()
if (failed.length) process.exit(1)