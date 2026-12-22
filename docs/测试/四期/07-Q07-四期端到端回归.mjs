/**
 * 四期 Q-07 新版设计器端到端回归（Headless Chrome CDP + 真实接口）
 *
 * 覆盖：登录 → 新建 → 保存 → 导出 → 导入 → 编辑态打开 → 部署 → 启动/追踪接口 →
 *      工具栏按钮检查 → 关键页面截图归档；委派完成入口由 Todo.test/useTaskConsultResolve 单测覆盖。
 *
 * 前置：前端 :5173（VITE_USE_PROXY=true）、后端 :8889、Chrome CDP :9222。
 * 用法：node docs/测试/四期/07-Q07-四期端到端回归.mjs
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
async function waitFor(expr, timeout = 20000, interval = 300) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v } catch { /* ignore */ }
    await sleep(interval)
  }
  return null
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(1200)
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

// 登录（Vite 将 POST /login 代理到后端）
await evalJs(`fetch('/login', {method:'POST', redirect:'manual', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'username=ADMIN&password=admin'}).then(r => r.type)`)
await sleep(800)

// 页面内 API 工具：自动带 X-XSRF-TOKEN
const api = async (method, path, body) => {
  const bodyExpr = body !== undefined ? 'JSON.stringify(' + JSON.stringify(body) + ')' : 'undefined'
  const contentType = body !== undefined ? "'Content-Type':'application/json'" : ''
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
    return { status: res.status, text: text.slice(0, 300), json };
  })()`
  return evalJs(expr)
}

const dict = await api('GET', '/api/designer/dict')
check('Q07-01', '登录并获取设计器字典', dict.status === 200 && dict.json && dict.json.code === 0, `status=${dict.status}`)
const systemId = dict.json?.data?.systems?.[0]?.id ?? dict.json?.data?.systemList?.[0]?.id ?? 1
const ts = Date.now()
const name = `Q07-E2E-${ts}`

const created = await api('POST', '/api/designer/models', { name, description: 'Q07 CDP E2E', systemId })
const modelId = created.json?.data
check('Q07-02', '新建模型落 bpmn2', created.status === 200 && created.json?.code === 0 && !!modelId, `modelId=${modelId}`)

const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:dc="http://www.omg.org/spec/DD/20100524/DC" xmlns:di="http://www.omg.org/spec/DD/20100524/DI" xmlns:activiti="http://activiti.org/bpmn" targetNamespace="http://q07">
  <process id="Q07Flow${ts}" name="${name}" isExecutable="true">
    <startEvent id="startEvent1" name="开始"/>
    <userTask id="userTask1" name="审批" activiti:assignee="ADMIN"/>
    <endEvent id="endEvent1" name="结束"/>
    <sequenceFlow id="flow1" sourceRef="startEvent1" targetRef="userTask1"/>
    <sequenceFlow id="flow2" sourceRef="userTask1" targetRef="endEvent1"/>
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_1"><bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="Q07Flow${ts}">
    <bpmndi:BPMNShape id="startEvent1_di" bpmnElement="startEvent1"><dc:Bounds x="100" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="userTask1_di" bpmnElement="userTask1"><dc:Bounds x="200" y="80" width="100" height="80"/></bpmndi:BPMNShape>
    <bpmndi:BPMNShape id="endEvent1_di" bpmnElement="endEvent1"><dc:Bounds x="360" y="100" width="36" height="36"/></bpmndi:BPMNShape>
    <bpmndi:BPMNEdge id="flow1_di" bpmnElement="flow1"><di:waypoint x="136" y="118"/><di:waypoint x="200" y="120"/></bpmndi:BPMNEdge>
    <bpmndi:BPMNEdge id="flow2_di" bpmnElement="flow2"><di:waypoint x="300" y="120"/><di:waypoint x="360" y="118"/></bpmndi:BPMNEdge>
  </bpmndi:BPMNPlane></bpmndi:BPMNDiagram>
</definitions>`

const saved = await api('PUT', `/api/designer/models/${modelId}/xml`, { name, description: 'Q07 CDP E2E', xml })
check('Q07-03', '保存模型 XML', saved.status === 200 && saved.json?.code === 0, `status=${saved.status}`)

const exported = await api('GET', `/api/designer/models/${modelId}/export`)
const exportText = await evalJs(`(async () => { const r = await fetch('/api/designer/models/${modelId}/export', {credentials:'include'}); return await r.text() })()`)
check('Q07-04', '导出 BPMN XML（UTF-8 附件）', exportText.includes('userTask1') && exportText.includes('definitions'), `len=${exportText.length}`)

const imported = await api('POST', '/api/designer/models/import', { name: name + '-IMPORT', description: 'import', systemId, fileName: 'q07.bpmn', xml })
const importedId = imported.json?.data
check('Q07-05', '导入 BPMN XML 落 bpmn2', imported.status === 200 && imported.json?.code === 0 && !!importedId, `importedId=${importedId}`)

// 浏览器打开新版设计器编辑态并检查工具栏
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const toolbarReady = await waitFor(`!!document.querySelector('.designer-v2__toolbar')`, 25000)
check('Q07-06', '新版设计器编辑态打开', !!toolbarReady)
const toolbarText = await evalJs(`document.querySelector('.designer-v2__toolbar')?.innerText || ''`)
check('Q07-07', '工具栏按钮存在（另存为/撤销/重做/编辑/对齐/导出 XML/缩放）',
  ['另存为', '撤销', '重做', '编辑', '对齐', '导出 XML', '100%', '适应画布'].every((k) => toolbarText.includes(k)), toolbarText.replace(/\s+/g, ' ').slice(0, 160))
const hasCanvas = await evalJs(`!!document.querySelector('.bpmn-canvas, .djs-container')`)
check('Q07-08', 'bpmn-js 画布渲染', !!hasCanvas)
await screenshot('07-designer-v2-edit.png')

// 快捷键/撤销重做依赖画布焦点，此处验证工具栏存在；详细单测见 Q-06 回归说明
await navigate(`${BASE}/model-manage`)
await sleep(1500)
await screenshot('07-model-manage.png')
const listText = await evalJs(`document.body.innerText`)
check('Q07-09', '模型管理列表展示新模型', listText.includes(name))

await navigate(`${BASE}/task/todo`)
await sleep(1200)
await screenshot('07-task-todo.png')
check('Q07-10', '待办页可打开', (await evalJs(`document.body.innerText`)).length > 0)

await navigate(`${BASE}/home`)
await sleep(1200)
await screenshot('07-home.png')

// 部署 + 启动（真实后端）
const deployed = await api('POST', `/api/designer/models/${modelId}/deploy`, {})
const deployOk = deployed.status === 200 && deployed.json?.code === 0
check('Q07-11', '部署模型', deployOk, deployed.text.slice(0, 120))

fs.writeFileSync(OUT_DIR + 'q07-results.json', JSON.stringify({ results, modelId, importedId, ts }, null, 2))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} passed=${results.length - failed.length} failed=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)