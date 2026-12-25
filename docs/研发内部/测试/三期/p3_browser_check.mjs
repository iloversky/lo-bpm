/**
 * P3 追踪态/只读查看/列表分流/旧模型策略 浏览器走查（D-18~D-22 + D-26 退场开关）。
 *
 * 前置：前端 :5173；后端 :8889；Headless Chrome CDP :9222。
 * 用法：node docs/测试/三期/p3_browser_check.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-activiti5/docs/测试/三期/screenshots/'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
let fatal = false
function check(name, ok, detail = '') {
  results.push({ name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
}
async function login(username, password = 'admin') {
  const res = await fetch(API + '/login', {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `username=${encodeURIComponent(username)}&password=${encodeURIComponent(password)}`
  })
  return (res.headers.get('set-cookie') || '').split(';')[0]
}
async function apiJson(cookie, method, path, body, contentType = 'application/json') {
  const headers = { Cookie: cookie, 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined && body !== null) headers['Content-Type'] = contentType
  const res = await fetch(API + path, { method, headers, body: body === undefined || body === null ? undefined : body })
  const text = await res.text()
  try {
    return JSON.parse(text)
  } catch {
    return { raw: text }
  }
}

/* ==================== 1. API 准备追踪实例 ==================== */
const admin = await login('ADMIN')
const stamp = Date.now()
const modelName = 'P3-追踪验证-' + stamp
const created = await apiJson(admin, 'POST', '/api/designer/models', JSON.stringify({ name: modelName, description: 'P3 追踪验证', systemId: 4 }))
const modelId = created.data
const procKey = 'P3Proc_' + modelId
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${procKey}" name="${modelName}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Submit" name="提交申请" />
    <userTask id="Approve" name="经理审批" activiti:assignee="ADMIN" />
    <userTask id="Legal" name="法务复核" activiti:assignee="ADMIN" />
    <endEvent id="End" name="结束" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="F2" sourceRef="Submit" targetRef="Approve" />
    <sequenceFlow id="F3" sourceRef="Approve" targetRef="Legal" />
    <sequenceFlow id="F4" sourceRef="Legal" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${procKey}">
    <bpmndi:BPMNPlane bpmnElement="${procKey}" id="P_${procKey}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S1"><omgdc:Bounds x="80" y="122" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S2"><omgdc:Bounds x="160" y="100" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S3"><omgdc:Bounds x="310" y="100" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Legal" id="S4"><omgdc:Bounds x="460" y="100" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S5"><omgdc:Bounds x="610" y="122" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="116" y="140" /><omgdi:waypoint x="160" y="140" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="260" y="140" /><omgdi:waypoint x="310" y="140" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="410" y="140" /><omgdi:waypoint x="460" y="140" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F4" id="E4"><omgdi:waypoint x="560" y="140" /><omgdi:waypoint x="610" y="140" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
const saved = await apiJson(admin, 'PUT', `/api/designer/models/${modelId}/xml`, JSON.stringify({ name: modelName, description: 'P3 追踪验证', xml }))
const deployed = await apiJson(admin, 'POST', `/api/designer/models/${modelId}/deploy`)
const busKey = 'P3-BUS-' + stamp
const start = await apiJson(admin, 'GET', `/restOperate/startProc?procDefId=${encodeURIComponent(procKey)}&busKey=${encodeURIComponent(busKey)}&userName=ADMIN&variables=${encodeURIComponent(JSON.stringify({ comment: '提交申请' }))}`)
const instId = start.data && (start.data.id || start.data.procInstId)
let activeApprove = false
let submitApprove = false
let traceApi = {}
if (instId) {
  await sleep(400)
  const todos = await apiJson(admin, 'GET', '/restOperate/queryToDoTasks?userName=ADMIN')
  const approveTask = (todos.data || []).find((t) => String(t.procInstId) === String(instId) && t.nodeId === 'Approve')
  activeApprove = !!approveTask
  if (approveTask) {
    const form = new URLSearchParams({
      userName: 'ADMIN',
      taskId: String(approveTask.id),
      actDefId: 'Approve',
      variables: JSON.stringify({ comment: '同意-审批意见' })
    }).toString()
    const submitRes = await apiJson(admin, 'POST', '/restOperate/submit', form, 'application/x-www-form-urlencoded')
    submitApprove = submitRes.state === 'S'
  }
  await sleep(400)
  traceApi = (await apiJson(admin, 'GET', `/api/designer/trace/${instId}`)).data || {}
}
const apiHistory = traceApi.historyNodeIds || []
const apiComments = traceApi.comments || []
check(
  'P3-API-01',
  saved.code === 0 && deployed.code === 0 && !!instId && activeApprove && submitApprove,
  JSON.stringify({ modelId, instId, deploymentId: deployed.data && deployed.data.deploymentId, activeApprove, submitApprove })
)
check(
  'P3-API-02',
  Array.isArray(traceApi.activeNodeIds) && traceApi.activeNodeIds.includes('Legal') &&
    apiHistory.includes('Start') && apiHistory.includes('Submit') && apiHistory.includes('Approve'),
  JSON.stringify({ active: traceApi.activeNodeIds, history: apiHistory })
)
check(
  'P3-API-03',
  apiComments.some((c) => c.nodeId === 'Approve' && String(c.fullMessage || c.message || '').includes('同意-审批意见')),
  JSON.stringify(apiComments.map((c) => ({ taskId: c.taskId, nodeId: c.nodeId, msg: c.fullMessage || c.message })))
)

/* ==================== 2. 浏览器 ==================== */
const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => {
  ws.addEventListener('open', res)
  ws.addEventListener('error', rej)
})
let msgId = 0
const pending = new Map()
const pageErrors = []
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.method === 'Page.javascriptDialogOpening') {
    send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {})
  }
  if (msg.method === 'Runtime.exceptionThrown') {
    pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 300))
  }
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  }
})
function send(method, params = {}, timeout = 10000) {
  return new Promise((resolve, reject) => {
    const id = ++msgId
    const timer = setTimeout(() => {
      pending.delete(id)
      reject(new Error('CDP TIMEOUT ' + method))
    }, timeout)
    pending.set(id, {
      resolve: (v) => {
        clearTimeout(timer)
        resolve(v)
      },
      reject: (e) => {
        clearTimeout(timer)
        reject(e)
      }
    })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 600))
  return r.result.value
}
async function waitFor(expr, timeout = 15000, interval = 250) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try {
      const v = await evalJs(expr)
      if (v) return v
    } catch {
      // ignore
    }
    await sleep(interval)
  }
  return null
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(800)
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(350)
}
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(OUT_DIR + name, Buffer.from(data, 'base64'))
  } catch {
    // ignore
  }
}
async function loginUi() {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
  await evalJs(`(() => {
    const setV = (el, v) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, v); el.dispatchEvent(new Event('input', { bubbles: true }));
    };
    setV(document.querySelector('input[placeholder="请输入用户名"]'), 'ADMIN');
    setV(document.querySelector('input[placeholder="请输入密码"]'), 'admin');
  })()`)
  await sleep(200)
  await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => /登\\s*录/.test(x.innerText || '')); if (b) b.click() })()`)
  await sleep(2600)
  return (await evalJs('location.pathname')) === '/home'
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })
const loggedIn = await loginUi()
check('P3-01', 'UI 登录 ADMIN', loggedIn)

/* ---------- D-18 只读查看态（不走 iframe） ---------- */
await navigate(`${BASE}/designer-v2?mode=view&modelId=${modelId}`)
const viewReady = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 5 && !!document.querySelector('.designer-v2__panel--info')`, 20000)
await sleep(600)
const viewInfo = await evalJs(`(() => ({
  hasIframe: !!document.querySelector('iframe'),
  shapeCount: document.querySelectorAll('.bpmn-canvas .djs-shape').length,
  hasToolbox: !!document.querySelector('.designer-toolbox'),
  hasPropSection: !!document.querySelector('.prop-section'),
  panelText: document.querySelector('.designer-v2__panel--info')?.innerText || '',
  title: document.querySelector('.designer-v2__title')?.innerText || '',
  hasPalette: !!document.querySelector('.bpmn-canvas .djs-palette'),
  hasContextPad: !!document.querySelector('.bpmn-canvas .djs-context-pad')
}))()`)
check(
  'P3-02',
  !!viewReady && !viewInfo.hasIframe && viewInfo.shapeCount >= 5 && !viewInfo.hasToolbox && !viewInfo.hasPropSection &&
    viewInfo.panelText.includes('流程信息') && viewInfo.panelText.includes('只读查看态') && viewInfo.title === modelName,
  JSON.stringify(viewInfo)
)
await screenshot('P3-只读查看态.png')

/* ---------- D-20 追踪态高亮 + 意见气泡 ---------- */
await navigate(`${BASE}/designer-v2?mode=trace&modelId=${modelId}&procInstId=${instId}`)
const traceReady = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-element.trace-active').length >= 1 && document.querySelectorAll('.bpmn-canvas .djs-element.trace-history').length >= 3`, 20000)
await sleep(700)
const traceDom = await evalJs(`(() => ({
  activeIds: Array.from(document.querySelectorAll('.bpmn-canvas .djs-element.trace-active')).map(e => e.getAttribute('data-element-id')),
  historyIds: Array.from(document.querySelectorAll('.bpmn-canvas .djs-element.trace-history')).map(e => e.getAttribute('data-element-id')),
  panelText: document.querySelector('.designer-v2__panel--info')?.innerText || '',
  hasLegend: !!document.querySelector('.trace-legend')
}))()`)
check(
  'P3-03',
  !!traceReady && traceDom.activeIds.includes('Legal') && ['Start', 'Submit', 'Approve'].every((id) => traceDom.historyIds.includes(id)) &&
    traceDom.hasLegend && traceDom.panelText.includes('同意-审批意见'),
  JSON.stringify(traceDom)
)

// 点击已流转节点 Approve 弹出该节点审批意见气泡
const approveRect = await evalJs(`(() => { const el = document.querySelector('.bpmn-canvas .djs-element[data-element-id="Approve"]'); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2, top: r.top, left: r.left, width: r.width, height: r.height }; })()`)
if (approveRect) await clickAt(approveRect.x, approveRect.y)
await sleep(500)
const bubbleInfo = await evalJs(`(() => { const b = document.querySelector('.trace-comment-bubble'); if (!b) return null; const r = b.getBoundingClientRect(); return { text: b.innerText, rect: { left: r.left, top: r.top, width: r.width, height: r.height } }; })()`)
check(
  'P3-04',
  !!bubbleInfo && bubbleInfo.text.includes('同意-审批意见') && bubbleInfo.text.includes('审批意见（1）'),
  JSON.stringify(bubbleInfo)
)
await screenshot('P3-追踪态与意见气泡.png')
// 再次点击同一节点关闭气泡
if (approveRect) await clickAt(approveRect.x, approveRect.y)
await sleep(400)
const bubbleGone = await evalJs(`!document.querySelector('.trace-comment-bubble')`)
check('P3-05', 'D-20 再次点击同一节点关闭意见气泡', bubbleGone)

/* ---------- D-21 列表“新版/经典版”标识 + 菜单融合 ---------- */
await navigate(`${BASE}/model-manage`)
await waitFor(`document.querySelectorAll('.n-data-table tbody tr').length >= 1`, 15000)
await sleep(800)
const listInfo = await evalJs(`(() => ({
  body: document.body.innerText,
  menuText: document.querySelector('.app-sider')?.innerText || '',
  stats: Array.from(document.querySelectorAll('.n-data-table tbody tr')).map(tr => tr.innerText.replace(/\\s+/g, ' ').slice(0, 120))
}))()`)
check(
  'P3-06',
  listInfo.menuText.includes('流程定义管理') && !listInfo.menuText.includes('流程设计器（新版）') &&
    listInfo.body.includes(modelName) && listInfo.body.includes('新版') && listInfo.body.includes('经典版'),
  JSON.stringify({ stats: listInfo.stats, menuText: listInfo.menuText.slice(0, 100) })
)

/* ---------- D-22 旧模型打开策略：新版打开旧模型显式提示 + 跳经典版只读 ---------- */
await navigate(`${BASE}/designer-v2?mode=view&modelId=2503`)
const legacyErrorShown = await waitFor(`!!document.querySelector('.designer-v2__overlay--error')`, 15000)
await sleep(400)
const legacyError = await evalJs(`(() => ({ text: document.querySelector('.designer-v2__overlay--error')?.innerText || '', buttons: Array.from(document.querySelectorAll('.designer-v2__overlay--error button')).map(b => b.innerText.trim()) }))()`)
check(
  'P3-07',
  !!legacyErrorShown && legacyError.text.includes('不是新版设计器格式') && legacyError.buttons.some((t) => t.includes('只读方式用经典版打开')),
  JSON.stringify(legacyError)
)
const legacyBtnRect = await evalJs(`(() => { const b = Array.from(document.querySelectorAll('.designer-v2__overlay--error button')).find(x => (x.innerText||'').includes('经典版')); if (!b) return null; const r = b.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
if (legacyBtnRect) await clickAt(legacyBtnRect.x, legacyBtnRect.y)
await sleep(1200)
const afterLegacy = await evalJs(`(() => ({ url: location.pathname + location.search, classicTag: document.querySelector('.designer-classic-tag')?.innerText || '', iframeSrc: document.querySelector('iframe')?.getAttribute('src') || '' }))()`)
check(
  'P3-08',
  afterLegacy.url.includes('/designer') && afterLegacy.url.includes('mode=view') && afterLegacy.url.includes('modelId=2503') &&
    afterLegacy.classicTag.includes('经典版设计器') && afterLegacy.iframeSrc === '/modeler2?modelId=2503',
  JSON.stringify(afterLegacy)
)

/* ---------- D-26 经典版默认只读拦截 + 退场开关回滚可编辑 ---------- */
await navigate(`${BASE}/designer?modelId=2503`)
await sleep(1000)
const blockedInfo = await evalJs(`(() => ({ blocked: !!document.querySelector('.designer-classic-blocked'), iframe: !!document.querySelector('iframe'), text: document.querySelector('.designer-classic-banner')?.innerText || '' }))()`)
check(
  'P3-09',
  blockedInfo.blocked && !blockedInfo.iframe && blockedInfo.text.includes('只读'),
  JSON.stringify(blockedInfo)
)
// 退场开关回滚 legacy 后经典版恢复可编辑
await evalJs(`localStorage.setItem('bpmwf.designer.rollout','legacy')`)
await navigate(`${BASE}/designer?modelId=2503`)
await sleep(1200)
const rollbackInfo = await evalJs(`(() => ({ blocked: !!document.querySelector('.designer-classic-blocked'), iframeSrc: document.querySelector('iframe')?.getAttribute('src') || '', banner: document.querySelector('.designer-classic-banner')?.innerText || '' }))()`)
check(
  'P3-10',
  !rollbackInfo.blocked && rollbackInfo.iframeSrc === '/modeler?modelId=2503' && rollbackInfo.banner.includes('回滚'),
  JSON.stringify(rollbackInfo)
)
await evalJs(`localStorage.removeItem('bpmwf.designer.rollout')`)

/* ---------- D-21 新建默认走新版（列表新增 → /designer-v2） ---------- */
await navigate(`${BASE}/model-manage`)
await waitFor(`!!Array.from(document.querySelectorAll('button')).find(b => b.innerText.trim() === '新增')`, 15000)
await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => x.innerText.trim() === '新增'); b.click() })()`)
await waitFor(`!!document.querySelector('.n-modal input[placeholder="请输入流程名称"]')`, 8000)
const newModelName = 'P3-新建验证-' + stamp
await evalJs(`(() => {
  const setV = (el, v) => {
    const proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  setV(document.querySelector('.n-modal input[placeholder="请输入流程名称"]'), ${JSON.stringify(newModelName)});
  const d = document.querySelector('.n-modal textarea');
  if (d) setV(d, '新建默认新版验证');
})()`)
// 选择系统别（点击弹层内第一个下拉并选第一项）
await evalJs(`(() => { const s = document.querySelector('.n-modal .n-base-selection'); if (s) s.click() })()`)
await sleep(400)
await evalJs(`(() => { const opts = Array.from(document.querySelectorAll('.n-base-select-option')); if (opts.length) opts[0].click() })()`)
await sleep(300)
await evalJs(`(() => { const b = Array.from(document.querySelectorAll('.n-modal button')).find(x => (x.innerText||'').trim() === '创建'); if (b) b.click() })()`)
await waitFor(`location.pathname === '/designer-v2' && location.search.includes('mode=edit') && location.search.includes('modelId=')`, 15000)
await sleep(1000)
const createRoute = await evalJs(`location.pathname + location.search`)
const matchId = /modelId=(\d+)/.exec(createRoute)
const newModelId = matchId ? matchId[1] : null
let newModelXmlOk = false
if (newModelId) {
  const detail = await apiJson(admin, 'GET', `/api/designer/models/${newModelId}/xml`)
  newModelXmlOk = detail.code === 0 && detail.data && detail.data.category === 'bpmn2'
}
check(
  'P3-11',
  createRoute.startsWith('/designer-v2') && createRoute.includes('mode=edit') && !!newModelId && newModelXmlOk,
  JSON.stringify({ createRoute, newModelId, newModelXmlOk })
)

console.log('RESULT=' + JSON.stringify({ modelId, procKey, instId, busKey, deploymentId: deployed.data && deployed.data.deploymentId, newModelId }))
console.log('PAGE_ERRORS=' + (pageErrors.length ? pageErrors.join(' | ') : 'none'))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)