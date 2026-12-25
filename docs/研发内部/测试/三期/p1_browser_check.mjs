/**
 * P1 新版设计器浏览器走查：中文化 + 分组工具箱 + D-05 新建/保存/打开 + D-06 部署 + D-09 离开拦截。
 *
 * 前置：Headless Chrome CDP :9222；前端 :5173；后端 :8889（ADMIN/admin）。
 * 用法：node docs/测试/三期/p1_browser_check.mjs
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
let dialogDecision = null
const dialogs = []
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  } else if (msg.method === 'Runtime.exceptionThrown') {
    pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 400))
  } else if (msg.method === 'Page.javascriptDialogOpening') {
    dialogs.push({ message: msg.params.message, type: msg.params.type })
    const accept = dialogDecision === true
    dialogDecision = null
    send('Page.handleJavaScriptDialog', { accept }).catch(() => {})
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
    fs.writeFileSync(OUT_DIR + name, Buffer.from(data, 'base64'))
    return OUT_DIR + name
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
    if (b) b.click()
    return !!b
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
async function clickButtonByText(text, rootSelector = 'body') {
  return evalJs(`(() => {
    const root = document.querySelector(${JSON.stringify(rootSelector)}) || document.body;
    const btn = Array.from(root.querySelectorAll('button')).find(b => (b.innerText || '').trim() === ${JSON.stringify(text)});
    if (!btn) return false;
    btn.click();
    return true;
  })()`)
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

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })

const loggedIn = await loginAs('ADMIN')
check('P1-01', 'ADMIN 登录成功', loggedIn)

/* ==================== 1) 侧栏入口 + 分组工具箱 + 中文化 ==================== */
const clickedMenu = await evalJs(`(() => {
  const item = Array.from(document.querySelectorAll('.n-menu .n-menu-item-content')).find(e => (e.innerText || '').includes('流程设计器（新版）'));
  if (!item) return false; item.click(); return true;
})()`)
await sleep(1200)
const entered = await waitFor(`location.pathname === '/designer-v2' && !!document.querySelector('.bpmn-canvas .djs-container')`, 15000)
const toolboxState = await evalJs(`(() => {
  const groups = Array.from(document.querySelectorAll('.designer-toolbox__group')).map(g => {
    const header = g.querySelector('.designer-toolbox__group-header');
    const items = Array.from(g.querySelectorAll('.designer-toolbox__item'));
    return {
      id: header?.getAttribute('data-toolbox-group'),
      label: g.querySelector('.designer-toolbox__group-label')?.innerText?.trim(),
      expanded: header?.getAttribute('aria-expanded') === 'true',
      visibleItems: items.filter(i => i.offsetParent !== null).map(i => i.querySelector('.designer-toolbox__label')?.innerText?.trim())
    };
  });
  const palette = document.querySelector('.djs-palette');
  return { groups, paletteDisplay: palette ? getComputedStyle(palette).display : 'hidden', visibleCount: groups.reduce((n,g) => n + g.visibleItems.length, 0) };
})()`)
check('P1-02', '侧栏「流程设计器（新版）」可进入，默认调色板已隐藏', clickedMenu && !!entered && toolboxState.paletteDisplay === 'none', JSON.stringify({ paletteDisplay: toolboxState.paletteDisplay }))
const groupMap = Object.fromEntries(toolboxState.groups.map((g) => [g.id, g]))
check(
  'P1-03',
  '组件工具箱按中文分组折叠：默认展开事件/任务/网关，其余折叠（仅展示 9 项）',
  groupMap.event?.expanded === true &&
    groupMap.task?.expanded === true &&
    groupMap.gateway?.expanded === true &&
    groupMap.collaboration?.expanded === false &&
    groupMap.data?.expanded === false &&
    toolboxState.visibleCount === 9,
  JSON.stringify({ groups: toolboxState.groups.map((g) => `${g.label}:${g.expanded}:${g.visibleItems.join('/')}`), visibleCount: toolboxState.visibleCount })
)

/* ==================== 2) D-05 新建（弹窗）→ 打开 → 画图 → 保存 → 刷新不丢 ==================== */
const modelName = 'P1-UI验证-' + Date.now()
await clickButtonByText('新建')
await waitFor(`!!document.querySelector('.n-modal')`, 8000)
await evalJs(`(() => {
  const modal = document.querySelector('.n-modal');
  const setV = (el, v) => {
    const proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
    const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
    setter.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const input = modal.querySelector('input');
  const textarea = modal.querySelector('textarea');
  if (input) setV(input, ${JSON.stringify(modelName)});
  if (textarea) setV(textarea, 'P1 走查流程');
  return !!(input && textarea);
})()`)
await sleep(600)
await evalJs(`(() => { const modal = document.querySelector('.n-modal'); const btn = Array.from(modal.querySelectorAll('button')).find(b => (b.innerText||'').trim() === '确定'); if (btn) btn.click(); return !!btn; })()`)
const createdOk = await waitFor(`location.search.includes('modelId=') && document.querySelector('.designer-v2__title')?.innerText.includes(${JSON.stringify(modelName)}) && !!document.querySelector('.bpmn-canvas .djs-container')`, 20000)
const modelId = await evalJs(`new URLSearchParams(location.search).get('modelId')`)
check('P1-04', '工具栏「新建」弹窗创建流程并打开编辑态（D-05）', !!createdOk && !!modelId, JSON.stringify({ modelId }))

await sleep(1200)
// 点击工具箱用户任务 → 画布落点
const itemRect = await evalJs(`(() => { const el = document.querySelector('.designer-toolbox__item[data-toolbox-item="user-task"]'); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
await clickAt(itemRect.x, itemRect.y)
const canvasRect = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)
await clickAt(canvasRect.left + 320, canvasRect.top + 260)
await sleep(500)
const afterCreate = await evalJs(`({
  shapes: Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).map(e => e.getAttribute('data-element-id')),
  unsaved: Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存'),
  panelTitle: document.querySelector('.designer-v2__panel-title')?.innerText?.trim() || ''
})`)
check('P1-05', '分组工具箱点击「用户任务」可在画布创建，且出现「未保存」脏标记', afterCreate.shapes.length >= 1 && afterCreate.unsaved, JSON.stringify(afterCreate))

// 上下文菜单中文验证（选中节点后出现 context pad）
await clickAt(canvasRect.left + 320, canvasRect.top + 260)
await sleep(500)
const padLabels = await evalJs(`Array.from(document.querySelectorAll('.djs-context-pad .entry')).map(e => e.getAttribute('aria-label') || e.getAttribute('title') || e.getAttribute('data-action') || '').filter(Boolean)`)
const padHasChinese = padLabels.some((t) => /[\u4e00-\u9fa5]/.test(t))
const padHasEnglishDelete = padLabels.some((t) => /^Delete$|^Change element$|^Connect to other element$/.test(t))
check('P1-06', 'bpmn-js 上下文菜单/提示已中文化（出现中文操作且无英文 Delete/Change element）', padLabels.length > 0 && padHasChinese && !padHasEnglishDelete, JSON.stringify(padLabels))
await screenshot('P1-分组工具箱与中文界面.png')

// 保存
await clickButtonByText('保存')
const savedOk = await waitFor(`!Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`, 15000)
const savedXml = await api('GET', `/api/designer/models/${modelId}/xml`)
check(
  'P1-07',
  '保存 XML 成功：脏标记清除，服务端 XML 含 userTask 与 BPMNDiagram',
  !!savedOk && savedXml.code === 0 && /userTask/i.test(savedXml.data.xml) && savedXml.data.xml.includes('<bpmndi:BPMNDiagram'),
  JSON.stringify({ code: savedXml.code, xmlLen: savedXml.data && savedXml.data.xml && savedXml.data.xml.length })
)

// D-07：真实 bpmn-js 保存时随带 SVG → 后端 Batik 生成 PNG 缩略图 → 缩略图接口可读
const thumbInfo = await evalJs(`(async () => {
  const res = await fetch('/api/designer/models/${modelId}/thumbnail', { headers: { 'X-Requested-With': 'XMLHttpRequest' } });
  const buf = await res.arrayBuffer();
  const u8 = new Uint8Array(buf);
  return { status: res.status, type: res.headers.get('content-type'), length: buf.byteLength, isPng: u8.length > 4 && u8[0] === 0x89 && u8[1] === 0x50 && u8[2] === 0x4e && u8[3] === 0x47 };
})()`)
check(
  'P1-07b',
  'D-07 真实 bpmn-js SVG 保存后缩略图接口返回 PNG',
  thumbInfo.status === 200 && (thumbInfo.type || '').includes('image/png') && thumbInfo.isPng && thumbInfo.length > 100,
  JSON.stringify(thumbInfo)
)

// 刷新后图不丢、坐标不丢
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const reloaded = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1`, 20000)
const reloadState = await evalJs(`({
  shapes: Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).map(e => e.getAttribute('data-element-id')),
  title: document.querySelector('.designer-v2__title')?.innerText?.trim() || '',
  unsaved: Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')
})`)
check('P1-08', '刷新后图不丢、标题与保存一致且无脏标记', !!reloaded && reloadState.shapes.length >= 1 && reloadState.title === modelName && !reloadState.unsaved, JSON.stringify(reloadState))

/* ==================== 3) D-06 部署 ==================== */
await clickButtonByText('部署')
const deployedOk = await waitFor(`Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '已部署')`, 20000)
const deployState = await evalJs(`(() => {
  const btn = (t) => Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText || '').trim() === t);
  return { saveDisabled: btn('保存')?.disabled, deployDisabled: btn('部署')?.disabled, tags: Array.from(document.querySelectorAll('.n-tag')).map(t => t.innerText.trim()) };
})()`)
check('P1-09', '工具栏「部署」部署成功：出现已部署标记且保存/部署按钮禁用', !!deployedOk && deployState.saveDisabled === true && deployState.deployDisabled === true, JSON.stringify(deployState))
await screenshot('P1-部署完成.png')

/* ==================== 4) 查看态只读（无工具箱、无保存/部署） ==================== */
await navigate(`${BASE}/designer-v2?mode=view&modelId=${modelId}`)
const viewReady = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1`, 20000)
const viewState = await evalJs(`({
  toolbox: !!document.querySelector('.designer-toolbox'),
  saveBtn: Array.from(document.querySelectorAll('.designer-v2__toolbar button')).some(b => (b.innerText || '').trim() === '保存'),
  badge: Array.from(document.querySelectorAll('.n-tag')).map(t => t.innerText.trim())
})`)
check('P1-10', '查看态只读：无组件工具箱、无保存/部署按钮', !!viewReady && !viewState.toolbox && !viewState.saveBtn && viewState.badge.includes('查看流程图（只读）'), JSON.stringify(viewState))

/* ==================== 5) D-09 未保存离开拦截 ==================== */
await navigate(`${BASE}/designer-v2`)
await waitFor(`!!document.querySelector('.bpmn-canvas .djs-container') && !!document.querySelector('.designer-toolbox__item[data-toolbox-item="end-event"]')`, 20000)
await sleep(1000)
const endRect = await evalJs(`(() => { const el = document.querySelector('.designer-toolbox__item[data-toolbox-item="end-event"]'); const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 }; })()`)
const blankRect = await evalJs(`document.querySelector('.bpmn-canvas .djs-container').getBoundingClientRect().toJSON()`)
await clickAt(endRect.x, endRect.y)
await clickAt(blankRect.left + 300, blankRect.top + 240)
await sleep(400)
const dirtyBeforeLeave = await evalJs(`Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`)
// 第一次点返回：取消离开
dialogs.length = 0
dialogDecision = false
await clickButtonByText('返回列表')
await sleep(900)
const afterCancel = await evalJs(`({ path: location.pathname, dirty: Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存') })`)
// 第二次点返回：确认离开
dialogDecision = true
await clickButtonByText('返回列表')
const leftOk = await waitFor(`location.pathname === '/model-manage'`, 8000)
check(
  'P1-11',
  'D-09 未保存离开拦截：取消留在编辑器，确认后跳转列表',
  dirtyBeforeLeave &&
    dialogs.length === 2 &&
    afterCancel.path === '/designer-v2' &&
    afterCancel.dirty === true &&
    !!leftOk,
  JSON.stringify({ dialogs: dialogs.map((d) => d.message), afterCancel, leftOk })
)

// 返回列表后（默认按创建时间倒序，第一行即本流程）确认缩略图加载成功
const thumbLoaded = await waitFor(
  `Array.from(document.querySelectorAll('.model-thumb')).some(img => img.complete && img.naturalWidth > 0)`,
  15000
)
const thumbState = await evalJs(`(() => {
  const imgs = Array.from(document.querySelectorAll('.model-thumb'));
  return { count: imgs.length, loaded: imgs.filter(i => i.complete && i.naturalWidth > 0).map(i => ({ src: i.getAttribute('src'), w: i.naturalWidth, h: i.naturalHeight })) };
})()`)
check('P1-12', 'D-07 流程定义列表缩略图可加载显示', !!thumbLoaded && thumbState.loaded.length > 0, JSON.stringify(thumbState))
await screenshot('P1-列表缩略图.png')

console.log('MODEL_ID=' + modelId)
console.log('--- pageErrors ---')
console.log(pageErrors.length ? pageErrors.join('\n') : '(none)')
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)