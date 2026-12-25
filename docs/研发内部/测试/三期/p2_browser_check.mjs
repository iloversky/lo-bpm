/**
 * P2 属性面板浏览器走查（D-10~D-17 + D-28）：
 * 新建模型 → 拖出用户任务 → 逐组编辑（通用/分配 formKey/到期/表单/多实例/监听器/知会）→ 保存 → 校验 XML → 刷新回显。
 *
 * 前置：Headless Chrome CDP :9222；前端 :5173；后端 :8889。
 * 用法：node docs/测试/三期/p2_browser_check.mjs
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
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(OUT_DIR + name, Buffer.from(data, 'base64'))
  } catch {
    // ignore
  }
}
async function loginAs(username, password = 'admin') {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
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
  })()`)
  await sleep(250)
  await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => /登\\s*录/.test(x.innerText || '')); if (b) b.click() })()`)
  await sleep(2800)
  return (await evalJs('location.pathname')) === '/home'
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(300)
}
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

/** 页面内 helper：按分组标题找 section、展开、设置输入、选择下拉 */
const PAGE_HELPERS = `(() => {
  window.__p2 = {
    section(title) {
      return Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText || '').includes(title)) || null;
    },
    expand(title) {
      const sec = this.section(title);
      if (!sec) return false;
      const btn = sec.querySelector('.prop-section__header');
      if (btn.getAttribute('aria-expanded') !== 'true') btn.click();
      return true;
    },
    setInput(title, placeholderPart, value, index = 0) {
      const sec = this.section(title);
      if (!sec) return 'no-section';
      const els = Array.from(sec.querySelectorAll('input, textarea')).filter(el => (el.getAttribute('placeholder') || '').includes(placeholderPart));
      const el = els[index];
      if (!el) return 'no-input';
      const proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
      setter.call(el, value);
      el.dispatchEvent(new Event('input', { bubbles: true }));
      return 'ok';
    }
  };
  return true;
})()`

async function selectOption(triggerExpr, optionText) {
  const clicked = await evalJs(`(() => { const el = ${triggerExpr}; if (!el) return false; el.click(); return true; })()`)
  if (!clicked) return false
  await sleep(350)
  const picked = await evalJs(`(() => {
    const opts = Array.from(document.querySelectorAll('.n-base-select-option'));
    const target = opts.find(o => (o.innerText || '').trim().includes(${JSON.stringify(optionText)}));
    if (!target) return false;
    target.click();
    return true;
  })()`)
  await sleep(300)
  return picked
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })

const loggedIn = await loginAs('ADMIN')
check('P2-01', 'ADMIN 登录', loggedIn)

const modelName = 'P2-UI验证-' + Date.now()
const created = await api('POST', '/api/designer/models', { name: modelName, description: 'P2 属性面板走查', systemId: 4 })
const modelId = created && created.data
check('P2-02', '新建模型', created.code === 0 && Number.isInteger(modelId), 'modelId=' + modelId)

await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const ready = await waitFor(`!!document.querySelector('.bpmn-canvas .djs-container') && !!document.querySelector('.designer-toolbox__item[data-toolbox-item="user-task"]') && !!document.querySelector('.prop-section')`, 20000)
await sleep(1000)
check('P2-03', '编辑器与属性面板加载，未选中时显示流程属性', !!ready && (await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`)).includes('流程属性'))

// 工具箱：任务组默认展开且包含常用任务；网关/子流程/数据默认折叠
const toolboxInfo = await evalJs(`(() => {
  const groups = Array.from(document.querySelectorAll('.designer-toolbox__group')).map(g => ({
    id: g.querySelector('.designer-toolbox__group-header')?.getAttribute('data-toolbox-group'),
    expanded: g.querySelector('.designer-toolbox__group-header')?.getAttribute('aria-expanded') === 'true',
    visible: Array.from(g.querySelectorAll('.designer-toolbox__item')).filter(i => i.offsetParent !== null).map(i => i.getAttribute('data-toolbox-item'))
  }));
  return groups;
})()`)
const taskGroup = toolboxInfo.find((g) => g.id === 'task')
check('P2-04', 'D-10 工具箱：任务组含用户/服务/脚本/业务规则/手工/接收/发送/调用活动（D-10 常用任务）', !!taskGroup && ['user-task', 'service-task', 'script-task', 'business-rule-task', 'manual-task', 'receive-task', 'send-task', 'call-activity'].every((id) => taskGroup.visible.includes(id)), JSON.stringify(toolboxInfo.map((g) => `${g.id}:${g.expanded}:${g.visible.length}`)))

// 创建用户任务
const itemRect = await evalJs(`(() => { const el = document.querySelector('.designer-toolbox__item[data-toolbox-item="user-task"]'); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
await clickAt(itemRect.x, itemRect.y)
const canvasRect = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)
await clickAt(canvasRect.left + 360, canvasRect.top + 300)
await sleep(500)
// 选中用户任务（若未自动选中）
await clickAt(canvasRect.left + 360, canvasRect.top + 300)
const panelForTask = await waitFor(`(document.querySelector('.prop-group-title')?.innerText || '').includes('UserTask')`, 8000)
check('P2-05', '选中用户任务后展示节点属性分组', !!panelForTask, await evalJs(`document.querySelector('.prop-group-title')?.innerText || ''`))

await evalJs(PAGE_HELPERS)

// 通用：名称
const nameSet = await evalJs(`window.__p2.setInput('通用', '节点名称', '审批节点')`)
await sleep(200)
// 分配：办理人 + formKey 结构化（ROLE → Leader）
await evalJs(`window.__p2.expand('分配')`)
await evalJs(`window.__p2.setInput('分配', '登录名或表达式', '\${nextUser}')`)
const roleSelected = await selectOption(`window.__p2.section('分配').querySelector('.n-base-selection')`, '角色（Role）')
await sleep(200)
const roleCodeSet = await evalJs(`window.__p2.setInput('分配', '如 Leader', 'Leader')`)
await sleep(200)
const formKeyHint = await evalJs(`(window.__p2.section('分配')?.innerText || '').includes('Role:Leader')`)
check('P2-06', 'D-12 分配组：写入 assignee，formKey 结构化选择角色 Leader 生成 Role:Leader', nameSet === 'ok' && roleSelected && roleCodeSet === 'ok' && formKeyHint, JSON.stringify({ nameSet, roleSelected, roleCodeSet, formKeyHint }))

// 到期日期
await evalJs(`window.__p2.expand('到期日期')`)
const dueSet = await evalJs(`window.__p2.setInput('到期日期', 'P1D', 'P1D')`)
await sleep(200)

// 表单属性
await evalJs(`window.__p2.expand('表单属性')`)
await evalJs(`(() => { const sec = window.__p2.section('表单属性'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加表单属性')); if (btn) btn.click(); })()`)
await sleep(300)
const fpId = await evalJs(`window.__p2.setInput('表单属性', '如 amount', 'amount')`)
const fpName = await evalJs(`window.__p2.setInput('表单属性', '如 金额', '金额')`)
await sleep(200)

// 多实例
await evalJs(`window.__p2.expand('多实例')`)
const miSelected = await selectOption(`window.__p2.section('多实例').querySelector('.n-base-selection')`, '并行多实例')
await sleep(200)
const miCollection = await evalJs(`window.__p2.setInput('多实例', '如 \${users}', '\${users}')`)
const miElement = await evalJs(`window.__p2.setInput('多实例', '如 user', 'user')`)
await sleep(200)

// 监听器（任务监听器）
await evalJs(`window.__p2.expand('监听器')`)
await evalJs(`(() => { const sec = window.__p2.section('监听器'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加任务监听器')); if (btn) btn.click(); })()`)
await sleep(300)
const listenerSet = await evalJs(`window.__p2.setInput('监听器', 'com.example.MyListener', 'com.test.L')`)
await sleep(200)
await evalJs(`(() => { const sec = window.__p2.section('监听器'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加字段')); if (btn) btn.click(); })()`)
await sleep(300)
const lfName = await evalJs(`window.__p2.setInput('监听器', '字段名', 'f1')`)
const lfValue = await evalJs(`window.__p2.setInput('监听器', '字段值', 'v1')`)
await sleep(200)

// 知会设置（D-28）
await evalJs(`window.__p2.expand('知会设置')`)
await evalJs(`(() => { const sec = window.__p2.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) btn.click(); })()`)
await sleep(300)
const ccUserValue = await evalJs(`window.__p2.setInput('知会设置', '登录名，多人用英文逗号分隔', 'LISI')`)
await sleep(200)
await evalJs(`(() => { const sec = window.__p2.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) btn.click(); })()`)
await sleep(300)
const ccStarterSelected = await selectOption(`window.__p2.section('知会设置').querySelectorAll('.n-base-selection')[1]`, '流程发起人')
await sleep(300)
const ccErrors = await evalJs(`Array.from(window.__p2.section('知会设置').querySelectorAll('.prop-error')).map(e => e.innerText.trim()).filter(Boolean)`)
await screenshot('P2-属性面板全分组.png')

// 保存
const saveClicked = await evalJs(`(() => { const btn = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText||'').trim() === '保存'); if (!btn || btn.disabled) return false; btn.click(); return true; })()`)
const savedOk = await waitFor(`!Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`, 15000)
const savedXmlRes = await api('GET', `/api/designer/models/${modelId}/xml`)
const xml = savedXmlRes.data ? savedXmlRes.data.xml : ''
const xmlChecks = {
  name: xml.includes('name="审批节点"'),
  assignee: xml.includes('activiti:assignee="${nextUser}"'),
  formKey: xml.includes('activiti:formKey="Role:Leader"'),
  dueDate: xml.includes('activiti:dueDate="P1D"'),
  formProperty: xml.includes('activiti:formProperty') && xml.includes('id="amount"') && xml.includes('name="金额"'),
  multiInstance: xml.includes('multiInstanceLoopCharacteristics') && xml.includes('activiti:collection="${users}"') && xml.includes('activiti:elementVariable="user"'),
  taskListener: xml.includes('activiti:taskListener') && xml.includes('class="com.test.L"') && xml.includes('name="f1"') && xml.includes('stringValue="v1"'),
  ccConfig: xml.includes('activiti:ccConfig ccType="USER" ccValue="LISI"') && xml.includes('activiti:ccConfig ccType="STARTER" ccValue=""')
}
check(
  'P2-07',
  'D-11~D-17 + D-28 各组属性保存到 XML（名称/分配/formKey/到期/表单/多实例/任务监听器 fields/知会）',
  saveClicked && !!savedOk &&
    jsonOk(xmlChecks) &&
    dueSet === 'ok' && fpId === 'ok' && fpName === 'ok' && miSelected && miCollection === 'ok' && miElement === 'ok' &&
    listenerSet === 'ok' && lfName === 'ok' && lfValue === 'ok' && ccUserValue === 'ok' && ccStarterSelected && ccErrors.length === 0,
  JSON.stringify({ saveClicked, savedOk, xmlChecks, errors: ccErrors })
)

function jsonOk(obj) {
  return Object.values(obj).every(Boolean)
}

// 刷新回显
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1`, 20000)
await sleep(800)
const shapeRect = await evalJs(`document.querySelector('.bpmn-canvas .djs-shape').getBoundingClientRect().toJSON()`)
await clickAt(shapeRect.left + shapeRect.width / 2, shapeRect.top + shapeRect.height / 2)
await waitFor(`(document.querySelector('.prop-group-title')?.innerText || '').includes('UserTask')`, 8000)
await sleep(300)
await evalJs(PAGE_HELPERS)
await evalJs(`window.__p2.expand('分配')`)
await evalJs(`window.__p2.expand('到期日期')`)
await evalJs(`window.__p2.expand('知会设置')`)
await sleep(300)
const echo = await evalJs(`(() => {
  const assignee = (window.__p2.section('分配')?.querySelector('input[placeholder*="登录名或表达式"]')?.value) || '';
  const dueDate = (window.__p2.section('到期日期')?.querySelector('input[placeholder*="P1D"]')?.value) || '';
  const ccRows = window.__p2.section('知会设置')?.querySelectorAll('.prop-item').length || 0;
  const ccFirst = (window.__p2.section('知会设置')?.querySelectorAll('.prop-item input')[0]?.value) || '';
  const formItems = window.__p2.section('表单属性')?.querySelectorAll('.prop-item').length || 0;
  return { assignee, dueDate, ccRows, ccFirst, formItems };
})()`)
check(
  'P2-08',
  '保存后刷新回显：assignee / dueDate / 知会 2 行 / 表单属性 1 行',
  echo.assignee === '${nextUser}' && echo.dueDate === 'P1D' && echo.ccRows === 2 && echo.ccFirst === 'LISI' && echo.formItems === 1,
  JSON.stringify(echo)
)
await screenshot('P2-保存后刷新回显.png')

console.log('MODEL_ID=' + modelId)
console.log('--- pageErrors ---')
console.log(pageErrors.length ? pageErrors.join('\n') : '(none)')
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)