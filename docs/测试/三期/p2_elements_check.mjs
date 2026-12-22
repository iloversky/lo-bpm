/**
 * P2 图元与连线属性走查（M2 补充：泳道 + 网关 + 服务任务字段 + 顺序流条件表达式）。
 * 用法：node docs/测试/三期/p2_elements_check.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
setTimeout(() => {
  console.log('GLOBAL_TIMEOUT')
  process.exit(3)
}, 150000).unref()
const results = []
function check(name, ok, detail = '') {
  results.push({ name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
}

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
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  } else if (msg.method === 'Runtime.exceptionThrown') {
    pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 400))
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
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 800))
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
  await sleep(300)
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
async function apiJson(cookie, method, path, body) {
  const headers = { Cookie: cookie, 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined && body !== null) headers['Content-Type'] = 'application/json'
  const res = await fetch(API + path, { method, headers, body: body === undefined || body === null ? undefined : body })
  const text = await res.text()
  try {
    return JSON.parse(text)
  } catch {
    return { raw: text }
  }
}
async function loginUi() {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
  await evalJs(`(() => {
    const setV = (el, v) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, v); el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true }));
    };
    setV(document.querySelector('input[placeholder="请输入用户名"]'), 'ADMIN');
    setV(document.querySelector('input[placeholder="请输入密码"]'), 'admin');
  })()`)
  await sleep(200)
  await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => /登\\s*录/.test(x.innerText || '')); if (b) b.click() })()`)
  await sleep(2600)
  return (await evalJs('location.pathname')) === '/home'
}

const HELPERS = `(() => {
  window.__p2 = {
    section(title) { return Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText || '').includes(title)) || null; },
    expand(title) { const sec = this.section(title); if (!sec) return false; const btn = sec.querySelector('.prop-section__header'); if (btn.getAttribute('aria-expanded') !== 'true') btn.click(); return true; },
    setInput(title, placeholderPart, value, index = 0) {
      const sec = title ? this.section(title) : document;
      if (!sec) return 'no-section';
      const els = Array.from(sec.querySelectorAll('input, textarea')).filter(el => (el.getAttribute('placeholder') || '').includes(placeholderPart));
      const el = els[index]; if (!el) return 'no-input';
      const proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
      Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, value);
      el.dispatchEvent(new Event('input', { bubbles: true }));
      return 'ok';
    },
    expandGroup(id) { const h = document.querySelector('.designer-toolbox__group-header[data-toolbox-group="' + id + '"]'); if (!h) return false; if (h.getAttribute('aria-expanded') !== 'true') h.click(); return true; }
  };
  return true;
})()`

async function clickToolboxItem(id) {
  await sleep(350)
  const rect = await evalJs(`(() => { const el = document.querySelector('.designer-toolbox__item[data-toolbox-item="${id}"]'); if (!el) return null; el.scrollIntoView({block:'center', behavior:'instant'}); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2, visible: el.offsetParent !== null }; })()`)
  console.log('toolboxItem', id, JSON.stringify(rect))
  if (!rect || !rect.visible) return false
  await sleep(150)
  await clickAt(rect.x, rect.y)
  return true
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })

const logged = await loginUi()
check('E-01', 'UI 登录 ADMIN', logged)
const cookie = await login('ADMIN')
const stamp = Date.now()

// ===== 模型 A：泳道 + 服务任务 + 排他网关 =====
const createdA = await apiJson(cookie, 'POST', '/api/designer/models', JSON.stringify({ name: 'P2-元素验证-' + stamp, description: '泳道/服务任务/网关', systemId: 4 }))
const modelA = createdA.data
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelA}`)
await waitFor(`!!document.querySelector('.bpmn-canvas .djs-container') && !!document.querySelector('.prop-section')`, 20000)
await sleep(900)
await evalJs(HELPERS)
const canvasRect = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)

// 泳道（泳道组默认折叠，展开后放置）
await evalJs(`window.__p2.expandGroup('collaboration')`)
await sleep(250)
const clickedParticipant = await clickToolboxItem('participant')
await sleep(200)
await clickAt(canvasRect.left + 380, canvasRect.top + 260)
await sleep(600)
const participantTitle0 = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const participantShapes = await evalJs(`document.querySelectorAll('.bpmn-canvas .djs-shape').length`)
console.log('E02-DEBUG', JSON.stringify({ clickedParticipant, participantTitle0, participantShapes, canvasRect }))
const participantTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
// 泳道名称使用真实键盘输入（模拟用户输入，避免合成 input 事件与 naive-ui 内部状态不一致）
const pNameRect = await evalJs(`(() => { const el = Array.from(document.querySelectorAll('.prop-section input')).find(i => i.placeholder === '节点名称'); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + 40, y: r.top + r.height / 2 }; })()`)
let participantNameSet = 'no-input'
if (pNameRect) {
  await clickAt(pNameRect.x, pNameRect.y)
  await send('Input.insertText', { text: '申请泳道' })
  participantNameSet = 'ok'
}
await sleep(250)

// 服务任务（任务组默认展开）
const clickedService = await clickToolboxItem('service-task')
await sleep(200)
await clickAt(canvasRect.left + 640, canvasRect.top + 300)
await sleep(600)
const serviceTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const serviceInputSet = await evalJs(`window.__p2.setInput('服务任务', 'com.example.MyDelegate', 'com.test.Svc')`)
await sleep(200)
await evalJs(`(() => { const sec = window.__p2.section('服务任务'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加字段')); if (btn) btn.click(); })()`)
await sleep(250)
const sfName = await evalJs(`window.__p2.setInput('服务任务', '字段名', 'bizKey')`)
const sfValue = await evalJs(`window.__p2.setInput('服务任务', '字段值', 'abc')`)
await sleep(250)

// 排他网关（网关组默认折叠，展开后放置）
await evalJs(`window.__p2.expandGroup('gateway')`)
await sleep(250)
const clickedGateway = await clickToolboxItem('exclusive-gateway')
await sleep(200)
await clickAt(canvasRect.left + 520, canvasRect.top + 320)
await sleep(600)
const gatewayTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const gatewayNameSet = await evalJs(`window.__p2.setInput('通用', '节点名称', '金额判断')`)
await sleep(250)

const saveA = await evalJs(`(() => { const btn = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText||'').trim() === '保存'); if (!btn || btn.disabled) return false; btn.click(); return true; })()`)
await sleep(1500)
const saveATags = await evalJs(`Array.from(document.querySelectorAll('.n-tag')).map(t => t.innerText).join('|')`)
const saveAMsg = await evalJs(`Array.from(document.querySelectorAll('.n-message')).map(m => m.innerText).join('|')`)
console.log('E02-SAVE', JSON.stringify({ saveA, saveATags, saveAMsg, participantNameSet, serviceInputSet, sfName, sfValue, gatewayNameSet, gatewayTitle }))
await waitFor(`!Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`, 15000)
const xmlA = (await apiJson(cookie, 'GET', `/api/designer/models/${modelA}/xml`)).data.xml
const checksA = {
  participant: xmlA.includes('<bpmn:participant') || xmlA.includes('<participant'),
  participantName: xmlA.includes('申请泳道'),
  serviceTask: xmlA.includes('serviceTask') && xmlA.includes('activiti:class="com.test.Svc"'),
  serviceField: xmlA.includes('<activiti:field name="bizKey" stringValue="abc"') || (xmlA.includes('name="bizKey"') && xmlA.includes('stringValue="abc"')),
  gateway: xmlA.includes('exclusiveGateway') && xmlA.includes('金额判断')
}
check(
  'E-02',
  clickedParticipant && participantTitle.includes('Participant') && participantNameSet === 'ok' &&
    clickedService && serviceTitle.includes('ServiceTask') && serviceInputSet === 'ok' && sfName === 'ok' && sfValue === 'ok' &&
    clickedGateway && gatewayTitle.includes('ExclusiveGateway') && gatewayNameSet === 'ok' && saveA && Object.values(checksA).every(Boolean),
  JSON.stringify({ participantTitle, serviceTitle, gatewayTitle, checksA })
)

// ===== 模型 B：顺序流条件表达式 =====
const createdB = await apiJson(cookie, 'POST', '/api/designer/models', JSON.stringify({ name: 'P2-连线验证-' + stamp, description: '顺序流条件', systemId: 4 }))
const modelB = createdB.data
const procKey = 'FlowProc_' + modelB
const flowXml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${procKey}" name="连线验证" isExecutable="true">
    <startEvent id="Start" />
    <userTask id="A" name="申请" />
    <userTask id="B" name="审批" />
    <endEvent id="End" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="A" />
    <sequenceFlow id="F2" sourceRef="A" targetRef="B" />
    <sequenceFlow id="F3" sourceRef="B" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${procKey}">
    <bpmndi:BPMNPlane bpmnElement="${procKey}" id="P_${procKey}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S1"><omgdc:Bounds x="100" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="A" id="S2"><omgdc:Bounds x="200" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="B" id="S3"><omgdc:Bounds x="360" y="98" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S4"><omgdc:Bounds x="520" y="120" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="136" y="138" /><omgdi:waypoint x="200" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="300" y="138" /><omgdi:waypoint x="360" y="138" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="460" y="138" /><omgdi:waypoint x="520" y="138" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`
await apiJson(cookie, 'PUT', `/api/designer/models/${modelB}/xml`, JSON.stringify({ name: 'P2-连线验证-' + stamp, description: '顺序流条件', xml: flowXml }))
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelB}`)
await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-connection').length >= 1`, 20000)
await sleep(900)
await evalJs(HELPERS)
// 点击中间那条连接线（F2）中点
const edgePoint = await evalJs(`(() => {
  const conns = Array.from(document.querySelectorAll('.bpmn-canvas .djs-connection'));
  const target = conns.find(c => (c.getAttribute('data-element-id') || '') === 'F2') || conns[0];
  const r = target.getBoundingClientRect();
  return { x: r.left + r.width / 2, y: r.top + r.height / 2 };
})()`)
await clickAt(edgePoint.x, edgePoint.y)
await sleep(500)
const flowTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const flowCondSet = await evalJs(`window.__p2.setInput('流转条件', '如 ${'$'}{amount > 1000}', '${'$'}{approved == true}')`)
const flowNameSet = await evalJs(`window.__p2.setInput('通用', '节点名称', '同意')`)
await sleep(300)
const saveB = await evalJs(`(() => { const btn = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText||'').trim() === '保存'); if (!btn || btn.disabled) return false; btn.click(); return true; })()`)
await waitFor(`!Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`, 15000)
const xmlB = (await apiJson(cookie, 'GET', `/api/designer/models/${modelB}/xml`)).data.xml
const checksB = {
  condition: xmlB.includes('conditionExpression') && xmlB.includes('${approved == true}'),
  flowName: xmlB.includes('name="同意"')
}
check(
  'E-03',
  flowTitle.includes('SequenceFlow') && flowCondSet === 'ok' && flowNameSet === 'ok' && saveB && Object.values(checksB).every(Boolean),
  JSON.stringify({ flowTitle, flowCondSet, flowNameSet, saveB, checksB })
)

console.log('RESULT=' + JSON.stringify({ modelA, modelB }))
console.log('PAGE_ERRORS=' + (pageErrors.length ? pageErrors.join(' | ') : 'none'))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)