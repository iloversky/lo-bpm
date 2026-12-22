/**
 * P4 D-27 冷门图元属性补齐浏览器走查：
 * 消息开始事件（消息定义+messageRef）、事件子流程（triggeredByEvent+信号开始）、
 * 数据存储引用（新建数据存储定义并引用）、补偿中间抛出事件（waitForCompletion）。
 *
 * 前置：前端 :5173；后端 :8889；Headless Chrome CDP :9222。
 * 用法：node docs/测试/三期/p4_cold_check.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-activiti5/docs/测试/三期/screenshots/'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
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

const admin = await login('ADMIN')
const stamp = Date.now()
const created = await apiJson(admin, 'POST', '/api/designer/models', JSON.stringify({ name: 'P4-冷门验证-' + stamp, description: 'D-27 冷门图元', systemId: 4 }))
const modelId = created.data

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
  if (msg.method === 'Page.javascriptDialogOpening') send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {})
  if (msg.method === 'Runtime.exceptionThrown') pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 300))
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
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 700))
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
async function expandGroup(id) {
  const ok = await evalJs(`(() => { const h = document.querySelector('.designer-toolbox__group-header[data-toolbox-group="${id}"]'); if (!h) return false; if (h.getAttribute('aria-expanded') !== 'true') h.click(); return true; })()`)
  await sleep(450)
  return ok
}
async function clickToolboxItem(id) {
  const rect = await evalJs(`(() => { const el = document.querySelector('.designer-toolbox__item[data-toolbox-item="${id}"]'); if (!el) return null; el.scrollIntoView({block:'center', behavior:'instant'}); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
  if (!rect) return false
  await sleep(120)
  await clickAt(rect.x, rect.y)
  return true
}
async function sectionExists(title) {
  return evalJs(`Array.from(document.querySelectorAll('.prop-section__header')).some(h => (h.innerText||'').includes(${JSON.stringify(title)}))`)
}
async function expandSection(title) {
  await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes(${JSON.stringify(title)})); if (!sec) return false; const h = sec.querySelector('.prop-section__header'); if (h.getAttribute('aria-expanded') !== 'true') h.click(); return true; })()`)
  await sleep(300)
}
async function selectOptionIn(sectionTitle, index, optionText) {
  const clicked = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes(${JSON.stringify(sectionTitle)})); const el = sec && sec.querySelectorAll('.n-base-selection')[${index}]; if (!el) return false; el.click(); return true; })()`)
  if (!clicked) return false
  await sleep(350)
  const picked = await evalJs(`(() => { const opts = Array.from(document.querySelectorAll('.n-base-select-option')); const t = opts.find(o => (o.innerText||'').trim().includes(${JSON.stringify(optionText)})); if (!t) return false; t.click(); return true; })()`)
  await sleep(350)
  return picked
}
async function clickShapeById(id) {
  const rect = await evalJs(`(() => { const el = document.querySelector('.bpmn-canvas .djs-element[data-element-id="${id}"]'); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
  if (!rect) return false
  await clickAt(rect.x, rect.y)
  await sleep(400)
  return true
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })
const loggedIn = await loginUi()
check('P4-01', 'UI 登录 ADMIN', loggedIn)

await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
await waitFor(`!!document.querySelector('.bpmn-canvas .djs-container') && !!document.querySelector('.prop-section')`, 20000)
await sleep(900)
const canvas = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)

/* ---------- 1. 消息开始事件：创建 + 流程级消息定义 + messageRef ---------- */
await expandGroup('extended-event')
const clickedMsgEvent = await clickToolboxItem('message-start-event')
await clickAt(canvas.left + 220, canvas.top + 260)
await sleep(600)
const msgEventTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const msgEventSection = await sectionExists('事件定义')
const msgHintBefore = await evalJs(`(Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义'))?.innerText||'')`)
check(
  'P4-02',
  clickedMsgEvent && msgEventTitle.includes('StartEvent') && msgEventSection && msgHintBefore.includes('消息事件定义') && msgHintBefore.includes('暂无消息定义'),
  JSON.stringify({ msgEventTitle, msgEventSection, hint: msgHintBefore.slice(0, 120) })
)

// 取消选中显示流程属性，展开消息/信号/数据存储定义，添加消息定义并命名
await clickAt(canvas.left + 720, canvas.top + 620)
await sleep(500)
const rootTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
await expandSection('消息 / 信号 / 数据存储定义')
const addMsgClicked = await evalJs(`(() => {
  const cols = Array.from(document.querySelectorAll('.prop-list__col'));
  const col = cols.find(c => (c.innerText||'').includes('消息定义'));
  if (!col) return false;
  const btn = Array.from(col.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加'));
  if (!btn) return false;
  btn.click();
  return true;
})()`)
await sleep(400)
const msgNameSet = await evalJs(`(() => {
  const cols = Array.from(document.querySelectorAll('.prop-list__col'));
  const col = cols.find(c => (c.innerText||'').includes('消息定义'));
  if (!col) return 'no-col';
  const inputs = Array.from(col.querySelectorAll('input')).filter(i => i.offsetParent !== null);
  if (inputs.length < 2) return 'no-input:' + inputs.length;
  const setV = (el, v) => { Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set.call(el, v); el.dispatchEvent(new Event('input', { bubbles: true })); };
  setV(inputs[0], 'Message_1');
  setV(inputs[1], '订单消息');
  return 'ok';
})()`)
await sleep(400)
check('P4-03', rootTitle.includes('流程属性') && addMsgClicked && msgNameSet === 'ok', JSON.stringify({ rootTitle, addMsgClicked, msgNameSet }))

// 选中消息开始事件，选择 messageRef
const selectedMsgEvent = await clickShapeById('Event_')
// 事件 id 为自动生成，直接点第一个 .djs-shape（唯一事件）
if (!selectedMsgEvent) {
  const r = await evalJs(`(() => { const el = document.querySelector('.bpmn-canvas .djs-shape'); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
  await clickAt(r.x, r.y)
  await sleep(400)
}
const msgRefSelected = await selectOptionIn('事件定义', 0, 'Message_1')
await sleep(300)
const msgRefText = await evalJs(`(Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义'))?.innerText||'')`)
check('P4-04', msgRefSelected && msgRefText.includes('Message_1'), JSON.stringify({ msgRefSelected, text: msgRefText.slice(0, 160) }))

/* ---------- 2. 事件子流程（triggeredByEvent） ---------- */
await expandGroup('collaboration')
const clickedEventSub = await clickToolboxItem('event-subprocess')
await clickAt(canvas.left + 430, canvas.top + 300)
await sleep(700)
const subTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const subGeneralText = await evalJs(`(Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('通用'))?.innerText||'')`)
const subCheckboxChecked = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('通用')); const cb = sec && Array.from(sec.querySelectorAll('.n-checkbox')).find(l => (l.innerText||'').includes('事件子流程')); return cb ? cb.getAttribute('aria-checked') === 'true' : null; })()`)
check(
  'P4-05',
  clickedEventSub && subTitle.includes('SubProcess') && subGeneralText.includes('事件子流程（triggeredByEvent）') && subCheckboxChecked === true,
  JSON.stringify({ subTitle, subCheckboxChecked, text: subGeneralText.slice(0, 160) })
)

/* ---------- 3. 数据存储引用 + 新建 DataStore 定义 ---------- */
await expandGroup('data')
const clickedDataStore = await clickToolboxItem('data-store')
await clickAt(canvas.left + 680, canvas.top + 420)
await sleep(700)
const dataTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const dataRefSection = await sectionExists('数据引用')
const createStoreClicked = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('数据引用')); if (!sec) return false; const b = Array.from(sec.querySelectorAll('button')).find(x => (x.innerText||'').includes('新建数据存储定义并引用')); if (!b) return false; b.click(); return true; })()`)
await sleep(400)
const dataRefText = await evalJs(`(Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('数据引用'))?.innerText||'')`)
check(
  'P4-06',
  clickedDataStore && dataTitle.includes('DataStoreReference') && dataRefSection && createStoreClicked && dataRefText.includes('DataStore'),
  JSON.stringify({ dataTitle, dataRefSection, createStoreClicked, text: dataRefText.slice(0, 160) })
)

/* ---------- 4. 补偿中间抛出事件：waitForCompletion ---------- */
await expandGroup('extended-event')
const clickedComp = await clickToolboxItem('compensation-intermediate-event')
await clickAt(canvas.left + 300, canvas.top + 500)
await sleep(700)
const compTitle = await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)
const compSectionText = await evalJs(`(Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义'))?.innerText||'')`)
const compCheckboxRect = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义')); const cb = sec && Array.from(sec.querySelectorAll('.n-checkbox')).find(l => (l.innerText||'').includes('补偿完成后继续')); if (!cb) return null; const r = cb.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
const compCheckedBefore = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义')); const cb = sec && Array.from(sec.querySelectorAll('.n-checkbox')).find(l => (l.innerText||'').includes('补偿完成后继续')); return cb ? cb.getAttribute('aria-checked') === 'true' : null; })()`)
if (compCheckboxRect) await clickAt(compCheckboxRect.x, compCheckboxRect.y)
await sleep(400)
let compCheckedAfter = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义')); const cb = sec && Array.from(sec.querySelectorAll('.n-checkbox')).find(l => (l.innerText||'').includes('补偿完成后继续')); return cb ? cb.getAttribute('aria-checked') === 'true' : null; })()`)
// 验证可切换后，让最终状态保持 waitForCompletion=true 以便 XML 断言
if (compCheckedAfter !== true && compCheckboxRect) {
  await clickAt(compCheckboxRect.x, compCheckboxRect.y)
  await sleep(400)
  compCheckedAfter = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义')); const cb = sec && Array.from(sec.querySelectorAll('.n-checkbox')).find(l => (l.innerText||'').includes('补偿完成后继续')); return cb ? cb.getAttribute('aria-checked') === 'true' : null; })()`)
}
const compRefSet = await evalJs(`(() => { const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText||'').includes('事件定义')); const el = sec && sec.querySelector('input[placeholder*="Activity_1"]'); if (!el) return 'no-input'; Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set.call(el, 'Activity_1'); el.dispatchEvent(new Event('input', { bubbles: true })); return 'ok'; })()`)
await sleep(400)
check(
  'P4-07',
  clickedComp && compTitle.includes('IntermediateThrowEvent') && compSectionText.includes('补偿事件定义') && compCheckboxRect && compCheckedBefore !== null && compCheckedAfter === true && compRefSet === 'ok',
  JSON.stringify({ compTitle, compSectionText: compSectionText.slice(0, 140), compCheckedBefore, compCheckedAfter, compRefSet })
)
await screenshot('P4-冷门图元属性.png')

/* ---------- 保存并验证 XML ---------- */
const saveClicked = await evalJs(`(() => { const b = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(x => (x.innerText||'').trim() === '保存'); if (!b || b.disabled) return false; b.click(); return true; })()`)
await sleep(1800)
const saveMsg = await evalJs(`Array.from(document.querySelectorAll('.n-message')).map(m => m.innerText).join('|')`)
const saveTags = await evalJs(`Array.from(document.querySelectorAll('.n-tag')).map(t => t.innerText).join('|')`)
const savedXml = ((await apiJson(admin, 'GET', `/api/designer/models/${modelId}/xml`)).data || {}).xml || ''
const xmlChecks = {
  messageDef: savedXml.includes('Message_1') && savedXml.includes('订单消息'),
  messageEvent: savedXml.includes('messageEventDefinition') && savedXml.includes('messageRef="Message_1"'),
  eventSubprocess: savedXml.includes('triggeredByEvent="true"') && savedXml.includes('signalEventDefinition'),
  dataStore: savedXml.includes('id="DataStore_1"') && savedXml.includes('dataStoreRef="DataStore_1"'),
  compensation: savedXml.includes('compensateEventDefinition') && !savedXml.includes('waitForCompletion="false"')
}
check(
  'P4-08',
  saveClicked && saveMsg.includes('保存成功') && !saveTags.includes('未保存') && Object.values(xmlChecks).every(Boolean),
  JSON.stringify({ saveClicked, saveMsg, saveTags, xmlChecks })
)

console.log('RESULT=' + JSON.stringify({ modelId }))
console.log('PAGE_ERRORS=' + (pageErrors.length ? pageErrors.join(' | ') : 'none'))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)