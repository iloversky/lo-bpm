/**
 * 四期 Q-18 Flowable 7.2 升级端到端回归（Headless Chrome CDP + 真实后端）
 *
 * 覆盖：登录 → 新建模型（flowable: 命名空间）→ 保存 → 设计器编辑态与 logo 隐藏 →
 *      部署 → 启动流程 → 待办生成 → 追踪查询 → 流程实例列表。
 *
 * 前置：后端 :8889（Q-18 打包 JAR）、前端 :5173（Vite dev）、Chrome CDP :9222。
 * 用法：node docs/测试/四期/08-Q18-升级端到端回归.mjs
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

const api = async (method, path, body) => {
  const bodyExpr = body !== undefined ? 'JSON.stringify(' + JSON.stringify(body) + ')' : 'undefined'
  const expr = `(async () => {
    const method = ${JSON.stringify(method)};
    const path = ${JSON.stringify(path)};
    if (method === 'GET') { await fetch('/api/designer/dict', {credentials:'include'}); }
    const token = document.cookie.split(';').map(s => s.trim()).find(s => s.startsWith('XSRF-TOKEN='));
    const xsrf = token ? decodeURIComponent(token.slice('XSRF-TOKEN='.length)) : '';
    const headers = {'X-Requested-With':'XMLHttpRequest'};
    if (${body !== undefined}) headers['Content-Type'] = 'application/json';
    if (xsrf) headers['X-XSRF-TOKEN'] = xsrf;
    const res = await fetch(path, {
      method, credentials: 'include', headers,
      body: ${bodyExpr}
    });
    const text = await res.text();
    let json = null; try { json = JSON.parse(text) } catch {}
    return { status: res.status, text: text.slice(0, 500), json };
  })()`
  return evalJs(expr)
}

const dict = await api('GET', '/api/designer/dict')
check('Q18-01', '登录并获取设计器字典', dict.status === 200 && dict.json && dict.json.code === 0, `status=${dict.status}`)
const systemId = dict.json?.data?.systems?.[0]?.id ?? 1
const ts = Date.now()
const name = `Q18-E2E-${ts}`
const busKey = `Q18-BUS-${ts}`

const created = await api('POST', '/api/designer/models', { name, description: 'Q18 Flowable7 E2E', systemId })
const modelId = created.json?.data
check('Q18-02', '新建 bpmn2 模型', created.status === 200 && created.json?.code === 0 && !!modelId, `modelId=${modelId}`)

// flowable: 命名空间 XML（验证新引擎扩展命名空间与设计器/后端往返）
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:dc="http://www.omg.org/spec/DD/20100524/DC" xmlns:di="http://www.omg.org/spec/DD/20100524/DI" xmlns:flowable="http://flowable.org/bpmn" targetNamespace="http://q18">
  <process id="Q18Flow${ts}" name="${name}" isExecutable="true">
    <startEvent id="startEvent1" name="开始"/>
    <userTask id="userTask1" name="提交" flowable:assignee="ADMIN"/>
    <userTask id="userTask2" name="审批" flowable:assignee="ADMIN"/>
    <endEvent id="endEvent1" name="结束"/>
    <sequenceFlow id="flow1" sourceRef="startEvent1" targetRef="userTask1"/>
    <sequenceFlow id="flow2" sourceRef="userTask1" targetRef="userTask2"/>
    <sequenceFlow id="flow3" sourceRef="userTask2" targetRef="endEvent1"/>
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_1"><bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="Q18Flow${ts}">
    <bpmndi:BPMNShape id="startEvent1_di" bpmnElement="startEvent1"><dc:Bounds x="100" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask1_di" bpmnElement="userTask1"><dc:Bounds x="200" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask2_di" bpmnElement="userTask2"><dc:Bounds x="340" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="endEvent1_di" bpmnElement="endEvent1"><dc:Bounds x="500" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNEdge id="flow1_di" bpmnElement="flow1"><di:waypoint x="136" y="118"/><di:waypoint x="200" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow2_di" bpmnElement="flow2"><di:waypoint x="300" y="120"/><di:waypoint x="340" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow3_di" bpmnElement="flow3"><di:waypoint x="440" y="120"/><di:waypoint x="500" y="118"/></bpmndi:BPMNEdge>
  </bpmndi:BPMNPlane></bpmndi:BPMNDiagram>
</definitions>`

const saved = await api('PUT', `/api/designer/models/${modelId}/xml`, { name, description: 'Q18 Flowable7 E2E', xml })
check('Q18-03', '保存 flowable: 命名空间模型 XML', saved.status === 200 && saved.json?.code === 0, `status=${saved.status}`)

const exported = await evalJs(`(async () => { const r = await fetch('/api/designer/models/${modelId}/export', {credentials:'include'}); return await r.text() })()`)
check('Q18-04', '导出 XML 保留 flowable 命名空间', exported.includes('http://flowable.org/bpmn') && exported.includes('flowable:assignee="ADMIN"'), `len=${exported.length}`)

await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const toolbarReady = await waitFor(`!!document.querySelector('.designer-v2__toolbar')`, 30000)
check('Q18-05', '新版设计器编辑态打开', !!toolbarReady)
const canvasOk = await evalJs(`!!document.querySelector('.djs-container')`)
check('Q18-06', 'bpmn-js 画布渲染', !!canvasOk)
const logoHidden = await evalJs(`(() => { const el = document.querySelector('.bjs-powered-by'); if (!el) return true; const cs = getComputedStyle(el); return cs.display === 'none' || cs.visibility === 'hidden' || cs.opacity === '0' || el.getBoundingClientRect().width === 0 })()`)
check('Q18-07', '右下角 bpmn.io 标识已隐藏', !!logoHidden)
await screenshot('08-q18-designer-v2.png')

const deployed = await api('POST', `/api/designer/models/${modelId}/deploy`, {})
const deployData = deployed.json?.data || {}
const procDefKey = deployData.processDefinitionKey
const deployOk = deployed.status === 200 && deployed.json?.code === 0 && !!procDefKey
check('Q18-08', '部署 flowable 流程定义', deployOk, `defId=${deployData.processDefinitionId} key=${procDefKey}`)

let procInstId = null
if (deployOk) {
  const startUrl = `/restOperate/startProc?procDefId=${encodeURIComponent(procDefKey)}&userName=ADMIN&busKey=${encodeURIComponent(busKey)}&variables=${encodeURIComponent('{}')}`
  const started = await api('GET', startUrl)
  procInstId = started.json?.data?.procInstId
  check('Q18-09', '启动流程实例并生成首节点待办', started.status === 200 && started.json?.state === 'S' && !!procInstId, `procInstId=${procInstId} ${started.text.slice(0, 120)}`)
  const trace = await api('GET', `/api/designer/trace/${encodeURIComponent(procInstId)}`)
  const traceData = trace.json?.data || {}
  check('Q18-10', '追踪态接口返回当前节点与 XML', trace.status === 200 && (traceData.activeNodeIds || []).includes('userTask2') && !!traceData.xml, `active=${JSON.stringify(traceData.activeNodeIds)}`)
  const todo = await api('GET', `/restOperate/todo?userName=ADMIN&pageNo=1&pageSize=20`)
  check('Q18-11', 'ADMIN 待办列表可见新任务', todo.status === 200 && todo.text.includes(busKey), `status=${todo.status}`)
}

await navigate(`${BASE}/task/todo`)
await sleep(1200)
await screenshot('08-q18-task-todo.png')
check('Q18-12', '待办页面渲染正常', (await evalJs(`document.body.innerText`)).length > 0)

await navigate(`${BASE}/proc-inst-manage`)
await sleep(1200)
await screenshot('08-q18-proc-inst.png')
check('Q18-13', '流程实例管理页面渲染正常', (await evalJs(`document.body.innerText`)).length > 0)

fs.writeFileSync(OUT_DIR + 'q18-results.json', JSON.stringify({ results, modelId, procDefKey, procInstId, busKey, ts }, null, 2))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} passed=${results.length - failed.length} failed=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)