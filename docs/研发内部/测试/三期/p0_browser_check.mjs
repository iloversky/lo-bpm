/**
 * P0 新版设计器浏览器走查（三期 D-01/D-02/D-04 UI 验证）。
 *
 * 前置：Headless Chrome CDP :9222 已启动；前端 :5173、后端 :8889 已运行。
 * 覆盖：登录 → 通过真实接口新建空白模型 → 打开 /designer-v2 编辑态 →
 *       真实鼠标点击工具箱创建「开始→用户任务→结束」→ 保存带 DI 的 XML →
 *       查看态只读加载（工具箱隐藏）→ 旧模型（非 bpmn2）打开被拒绝提示。
 * 用法：node docs/测试/三期/p0_browser_check.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const OUT_DIR = 'D:/workspace/lo-activiti5/docs/测试/三期/screenshots/'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
function check(name, ok, detail = '') {
  results.push({ name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
}

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
if (!page) throw new Error('no page target')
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
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  } else if (msg.method === 'Runtime.exceptionThrown') {
    pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 400))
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
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    const p = OUT_DIR + name
    fs.writeFileSync(p, Buffer.from(data, 'base64'))
    return p
  } catch (e) {
    return 'screenshot failed: ' + e.message
  }
}
async function loginAs(username, password = 'admin') {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  const ready = await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
  if (!ready) throw new Error('login page not ready')
  await evalJs(`(() => {
    const setV = (el, v) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, v)
      el.dispatchEvent(new Event('input', { bubbles: true }))
      el.dispatchEvent(new Event('change', { bubbles: true }))
    }
    const u = document.querySelector('input[placeholder="请输入用户名"]')
    const p = document.querySelector('input[placeholder="请输入密码"]')
    if (u) setV(u, ${JSON.stringify(username)})
    if (p) setV(p, ${JSON.stringify(password)})
    return !!(u && p)
  })()`)
  await sleep(300)
  await evalJs(`(() => {
    const btns = Array.from(document.querySelectorAll('button'))
    const b = btns.find((x) => /登\\s*录/.test(x.innerText || ''))
    if (b) { b.click(); return true }
    return false
  })()`)
  await sleep(3000)
  return (await evalJs(`location.pathname`)) === '/home'
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(350)
}
/** 在页面内调用新增 /api/designer 接口（复用浏览器会话 Cookie 与 Vite 代理） */
async function api(method, path, body) {
  const expr = `(async () => {
    const res = await fetch(${JSON.stringify(path)}, {
      method: ${JSON.stringify(method)},
      headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
      body: ${JSON.stringify(body ? JSON.stringify(body) : null)}
    });
    return await res.json();
  })()`
  return evalJs(expr)
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1050, deviceScaleFactor: 1, mobile: false })

const loggedIn = await loginAs('ADMIN')
check('P0-01', 'ADMIN 登录成功进入首页', loggedIn)

/* ========== 准备：通过真实接口新建空白模型（后端生成带空 DI 平面的初始 XML） ========== */
const modelName = 'P0-UI验证-' + Date.now()
const created = await api('POST', '/api/designer/models', {
  name: modelName,
  description: 'P0 D-01/D-02/D-04 验证',
  systemId: 4
})
const modelId = created && created.data
check('P0-02', 'POST /api/designer/models 新建新版模型返回 modelId', created.code === 0 && Number.isInteger(modelId), JSON.stringify(created))

/* ========== 1) 编辑态：加载空白模型 XML + 三栏 + 工具箱 ========== */
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const canvasReady = await waitFor(
  `!!document.querySelector('.bpmn-canvas .djs-container') && !!document.querySelector('.djs-palette') && document.querySelector('.designer-v2__title')?.innerText.includes(${JSON.stringify(modelName)})`,
  20000
)
check('P0-03', '/designer-v2 空壳三栏与 bpmn-js 画布渲染，并成功读取新版模型 XML', !!canvasReady)
await sleep(1200)
const initial = await evalJs(`(() => {
  const actions = Array.from(document.querySelectorAll('.djs-palette .entry')).map(e => e.getAttribute('data-action'))
  const badge = Array.from(document.querySelectorAll('.n-tag')).map(e => e.innerText.trim())
  const shapes = Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).map(e => e.getAttribute('data-element-id'))
  const overlay = document.querySelector('.bpmn-canvas__error')?.innerText || ''
  const panel = document.querySelector('.designer-v2__panel-title')?.innerText?.trim() || ''
  return { actions, badge, shapes, overlay, panel }
})()`)
const hasEntries =
  initial.actions.includes('create.start-event') &&
  initial.actions.includes('create.user-task') &&
  initial.actions.includes('create.end-event')
check(
  'P0-04',
  '空壳/工具箱就绪：含开始、用户任务、结束入口，初始为空画布且无加载错误',
  hasEntries && initial.badge.includes('流程设计器') && initial.shapes.length === 0 && !initial.overlay && !!initial.panel,
  JSON.stringify({ badge: initial.badge, shapes: initial.shapes, overlay: initial.overlay })
)

/* ========== 2) 真实鼠标创建 开始 → 用户任务 → 结束 ========== */
const rect = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)
const entryRects = await evalJs(`(() => {
  const out = {};
  document.querySelectorAll('.djs-palette .entry').forEach(e => {
    const a = e.getAttribute('data-action'); const r = e.getBoundingClientRect();
    out[a] = { x: r.left + r.width / 2, y: r.top + r.height / 2 };
  });
  return out;
})()`)
async function place(action, dx, dy) {
  const p = entryRects[action]
  if (!p) return false
  await clickAt(p.x, p.y)
  await sleep(200)
  await clickAt(rect.left + dx, rect.top + dy)
  await sleep(300)
  return true
}
await place('create.start-event', 260, 300)
await place('create.user-task', 520, 300)
await place('create.end-event', 800, 300)
const shapes = await evalJs(`Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).map(e => e.getAttribute('data-element-id'))`)
check('P0-05', '从工具箱真实点击创建 3 个图元（开始→用户任务→结束）', shapes.length === 3, JSON.stringify(shapes))

// 点击中间的用户任务，确认属性面板识别为 UserTask
await clickAt(rect.left + 520, rect.top + 300)
await sleep(300)
const selectedInfo = await evalJs(`(() => {
  const title = document.querySelector('.designer-v2__panel-title')?.innerText?.trim() || ''
  const values = Array.from(document.querySelectorAll('.designer-v2__value')).map(e => e.innerText.trim())
  return { title, values }
})()`)
check('P0-06', '点击用户任务后右侧属性面板显示节点类型与 ID', selectedInfo.title.includes('UserTask') && selectedInfo.values.length >= 2, JSON.stringify(selectedInfo))
await screenshot('P0-编辑态创建开始-用户任务-结束.png')

/* ========== 3) 保存带 DI 的 XML，再以查看态只读加载 ========== */
const pid = `process_${modelId}`
const diXml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" typeLanguage="http://www.w3.org/2001/XMLSchema" expressionLanguage="http://www.w3.org/1999/XPath" targetNamespace="http://www.activiti.org/processdef">
  <process id="${pid}" name="${modelName}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Task_1" name="审批" activiti:assignee="\${nextUser}" activiti:formKey="Role:Leader">
      <extensionElements>
        <activiti:ccConfig ccType="USER" ccValue="LISI" />
      </extensionElements>
    </userTask>
    <endEvent id="End" name="结束" />
    <sequenceFlow id="Flow_1" sourceRef="Start" targetRef="Task_1" />
    <sequenceFlow id="Flow_2" sourceRef="Task_1" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_${pid}">
    <bpmndi:BPMNPlane bpmnElement="${pid}" id="BPMNPlane_${pid}">
      <bpmndi:BPMNShape bpmnElement="Start" id="BPMNShape_Start"><omgdc:Bounds x="180" y="200" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Task_1" id="BPMNShape_Task_1"><omgdc:Bounds x="300" y="160" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="BPMNShape_End"><omgdc:Bounds x="480" y="200" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="Flow_1" id="BPMNEdge_Flow_1"><omgdi:waypoint x="216" y="218" /><omgdi:waypoint x="300" y="200" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="Flow_2" id="BPMNEdge_Flow_2"><omgdi:waypoint x="400" y="200" /><omgdi:waypoint x="480" y="218" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
const saved = await api('PUT', `/api/designer/models/${modelId}/xml`, {
  name: modelName,
  description: 'P0 D-01/D-02/D-04 验证（已保存）',
  xml: diXml
})
check(
  'P0-07',
  'PUT /api/designer/models/{id}/xml 保存含 activiti 扩展的 XML 并回显',
  saved.code === 0 && saved.data && saved.data.xml.includes('ccValue="LISI"') && saved.data.description === 'P0 D-01/D-02/D-04 验证（已保存）',
  JSON.stringify({ code: saved.code, name: saved.data && saved.data.name })
)

await navigate(`${BASE}/designer-v2?mode=view&modelId=${modelId}`)
const viewReady = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 3`, 20000)
await sleep(700)
const viewState = await evalJs(`(() => {
  const title = document.querySelector('.designer-v2__title')?.innerText?.trim() || ''
  const badge = Array.from(document.querySelectorAll('.n-tag')).map(e => e.innerText.trim())
  const shapes = Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).map(e => e.getAttribute('data-element-id'))
  const palette = document.querySelector('.djs-palette')
  const paletteDisplay = palette ? getComputedStyle(palette).display : 'none'
  const readonlyClass = !!document.querySelector('.bpmn-canvas--readonly')
  const overlay = document.querySelector('.bpmn-canvas__error')?.innerText || ''
  return { title, badge, shapes, paletteDisplay, readonlyClass, overlay }
})()`)
check(
  'P0-08',
  '查看态只读加载新版模型：标题/3 个节点/只读隐藏工具箱/无错误',
  !!viewReady &&
    viewState.title === modelName &&
    viewState.badge.includes('查看流程图（只读）') &&
    viewState.shapes.length === 3 &&
    viewState.paletteDisplay === 'none' &&
    viewState.readonlyClass &&
    !viewState.overlay,
  JSON.stringify(viewState)
)
await screenshot('P0-查看态加载新版模型.png')

/* ========== 4) 旧模型（CATEGORY_ 非 bpmn2）打开被拒绝并提示 ========== */
await navigate(`${BASE}/designer-v2?mode=edit&modelId=2503`)
const oldError = await waitFor(
  `document.querySelector('.designer-v2__overlay--error')?.innerText?.includes('不是新版设计器格式')`,
  15000
)
check('P0-09', '旧设计器模型在新版入口被拒绝并给出提示', !!oldError, oldError ? '含「不是新版设计器格式」' : '未出现错误提示')
await screenshot('P0-旧模型拒绝提示.png')

console.log('MODEL_ID=' + modelId)
console.log('--- pageErrors ---')
console.log(pageErrors.length ? pageErrors.join('\n') : '(none)')
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)