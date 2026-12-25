import fs from 'node:fs'

/**
 * 流程定义管理布局 + 新版设计器全屏 + 驾驶舱快捷入口 浏览器走查。
 * 需先启动前端 :5173、后端 :8889 与调试 Chrome :9222。
 */
const BASE = 'http://localhost:5173'
const OUT = 'D:/workspace/lo-activiti5/docs/测试/三期/screenshots/'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => {
  ws.addEventListener('open', res)
  ws.addEventListener('error', rej)
})
let msgId = 0
const pending = new Map()
const errors = []
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 400))
  if (msg.method === 'Page.javascriptDialogOpening') send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {})
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  }
})
function send(method, params = {}, timeout = 15000) {
  return new Promise((resolve, reject) => {
    const id = ++msgId
    const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP TIMEOUT ' + method)) }, timeout)
    pending.set(id, {
      resolve: (v) => { clearTimeout(timer); resolve(v) },
      reject: (e) => { clearTimeout(timer); reject(e) }
    })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 700))
  return r.result.value
}
async function waitFor(expr, timeout = 25000, interval = 250) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v } catch {}
    await sleep(interval)
  }
  return null
}
async function navigate(url, wait = 900) {
  await send('Page.navigate', { url })
  await sleep(wait)
}
async function screenshot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
  fs.writeFileSync(OUT + name, Buffer.from(data, 'base64'))
  console.log('SHOT', name)
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(600)
}
function assert(cond, message) {
  if (!cond) throw new Error('ASSERT FAILED: ' + message)
  console.log('PASS', message)
}
async function loginUi() {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login', 1200)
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
  await sleep(2800)
  return (await evalJs('location.pathname')) === '/home'
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })
await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'light' }] })

console.log('LOGIN', await loginUi())
await waitFor(`!!document.querySelector('.quick')`, 20000)

/* ===== 1. 驾驶舱快捷入口 → 新版设计器 ===== */
const quickInfo = await evalJs(`(() => {
  const link = Array.from(document.querySelectorAll('.quick')).find((el) => (el.innerText || '').includes('流程设计器'));
  if (!link) return null;
  return { href: link.getAttribute('href'), text: link.innerText.replace(/\\s+/g, ' ').trim() };
})()`)
console.log('QUICK', JSON.stringify(quickInfo))
assert(quickInfo?.href === '/designer-v2', '驾驶舱快捷入口「流程设计器」指向 /designer-v2')
await evalJs(`Array.from(document.querySelectorAll('.quick')).find((el) => (el.innerText || '').includes('流程设计器'))?.click()`)
await sleep(1700)
console.log('AFTER QUICK', await evalJs('location.pathname + location.search'))
assert((await evalJs('location.pathname')) === '/designer-v2', '点击快捷入口进入新版设计器路由')
await waitFor(`!!document.querySelector('.designer-v2') && !document.querySelector('.designer-v2__overlay')`, 25000)
await sleep(1000)
const quickDesigner = await evalJs(`(() => ({
  title: document.querySelector('.designer-v2__title')?.innerText?.trim() || null,
  mode: Array.from(document.querySelectorAll('.designer-v2__toolbar .n-tag')).map((el) => el.innerText.trim()),
  error: document.querySelector('.designer-v2__overlay--error')?.innerText || null,
  canvas: !!document.querySelector('.bpmn-canvas')
}))()`)
console.log('QUICK DESIGNER', JSON.stringify(quickDesigner))
assert(quickDesigner.canvas && !quickDesigner.error, '快捷入口进入新版设计器后可正常打开空白编辑画布')

/* ===== 2. 流程定义管理页新布局 ===== */
await navigate(BASE + '/model-manage', 1400)
await waitFor(`!!document.querySelector('.model-header') && document.querySelectorAll('.n-data-table-tbody .n-data-table-tr').length >= 1`, 20000)
await sleep(600)
const layoutInfo = await evalJs(`(() => {
  const text = (sel) => document.querySelector(sel)?.innerText?.replace(/\\s+/g, ' ').trim() || null
  const rect = (sel) => { const el = document.querySelector(sel); if (!el) return null; const r = el.getBoundingClientRect(); return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) } }
  return {
    headers: Array.from(document.querySelectorAll('.n-data-table-th')).map((el) => el.innerText.trim()),
    headerTitle: text('.model-title__main'),
    headerSub: text('.model-title__sub'),
    createInHeader: !!document.querySelector('.model-header [data-action="create"]'),
    importInHeader: !!document.querySelector('.model-header [data-action="import"]'),
    searchInFilter: !!document.querySelector('.model-filter [data-action="search"]'),
    resetInFilter: !!document.querySelector('.model-filter [data-action="reset"]'),
    toolbarActions: Array.from(document.querySelectorAll('.model-toolbar [data-action]')).map((el) => el.getAttribute('data-action')),
    chip: text('[data-selection-chip]'),
    deleteDisabled: document.querySelector('.model-toolbar [data-action="delete"]')?.disabled ?? null,
    rects: { header: rect('.model-header'), filter: rect('.model-filter'), toolbar: rect('.model-toolbar'), delete: rect('.model-toolbar [data-action="delete"]') }
  }
})()`)
console.log('MODEL LAYOUT', JSON.stringify(layoutInfo, null, 2))
assert(JSON.stringify(layoutInfo.headers) === JSON.stringify(['选择', '系统别', '流程名称', '创建人', '创建时间', '流程状态', '运行中实例数']), '流程定义管理表头不再包含设计器/流程图列')
assert(layoutInfo.createInHeader && layoutInfo.importInHeader, '新增/导入位于标题右侧')
assert(layoutInfo.searchInFilter && layoutInfo.resetInFilter, '查询/重置位于筛选区')
assert(JSON.stringify(layoutInfo.toolbarActions) === JSON.stringify(['edit', 'copy', 'deploy', 'offline', 'export', 'view', 'delete']), '行级操作按编辑/复制 | 部署/下线 | 导出/查看流程图排列，删除右置')
assert(layoutInfo.chip === '未选择记录' && layoutInfo.deleteDisabled === true, '未选择记录时选择状态提示与删除禁用正确')
await screenshot('流程定义管理-新版布局.png')

// 勾选一行后：选择状态与行级按钮启用
await evalJs(`document.querySelector('.n-data-table-tbody .n-checkbox')?.click()`)
await sleep(500)
const selectedInfo = await evalJs(`(() => ({
  chip: document.querySelector('[data-selection-chip]')?.innerText?.replace(/\\s+/g, ' ').trim() || null,
  editDisabled: document.querySelector('.model-toolbar [data-action="edit"]')?.disabled ?? null,
  copyDisabled: document.querySelector('.model-toolbar [data-action="copy"]')?.disabled ?? null,
  deployDisabled: document.querySelector('.model-toolbar [data-action="deploy"]')?.disabled ?? null,
  offlineDisabled: document.querySelector('.model-toolbar [data-action="offline"]')?.disabled ?? null,
  exportDisabled: document.querySelector('.model-toolbar [data-action="export"]')?.disabled ?? null,
  viewDisabled: document.querySelector('.model-toolbar [data-action="view"]')?.disabled ?? null,
  deleteDisabled: document.querySelector('.model-toolbar [data-action="delete"]')?.disabled ?? null
}))()`)
console.log('SELECTED STATE', JSON.stringify(selectedInfo))
assert(selectedInfo.chip === '已选 1 项', '勾选一行后选择状态更新为已选 1 项')
assert(selectedInfo.editDisabled === false && selectedInfo.deleteDisabled === false, '勾选一行后编辑/删除按钮启用')
await screenshot('流程定义管理-新版布局-已选.png')

/* ===== 3. 新版设计器全屏（编辑态） ===== */
await navigate(BASE + '/designer-v2?mode=edit&modelId=45007', 1400)
const ready = await waitFor(`!!document.querySelector('.designer-v2') && document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1 && !document.querySelector('.designer-v2__overlay')`, 30000)
await sleep(1000)
const beforeFs = await evalJs(`(() => {
  const root = document.querySelector('.designer-v2'); const btn = document.querySelector('[data-fullscreen-toggle]'); const r = root.getBoundingClientRect(); const b = btn?.getBoundingClientRect();
  return { ready: ${'true'}, root: { x: r.x, y: r.y, w: r.width, h: r.height }, btnText: btn?.innerText?.trim(), btnRect: b ? { x: b.left + b.width / 2, y: b.top + b.height / 2 } : null, viewport: { w: innerWidth, h: innerHeight } }
})()`)
console.log('BEFORE FULLSCREEN', !!ready, JSON.stringify(beforeFs))
assert(!!ready && beforeFs.btnText === '全屏', '设计器工具栏展示全屏按钮')
assert(beforeFs.root.h < beforeFs.viewport.h, '全屏前设计器高度受页面壳层限制')

await clickAt(beforeFs.btnRect.x, beforeFs.btnRect.y)
await waitFor(`!!document.querySelector('.designer-v2--fullscreen')`, 3000)
await sleep(800)
const inFs = await evalJs(`(() => {
  const root = document.querySelector('.designer-v2'); const btn = document.querySelector('[data-fullscreen-toggle]'); const r = root.getBoundingClientRect(); const canvas = document.querySelector('.designer-v2__canvas')?.getBoundingClientRect();
  return {
    classList: root.className,
    native: document.fullscreenElement === root,
    pseudo: root.classList.contains('designer-v2--pseudo-fullscreen'),
    root: { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) },
    viewport: { w: innerWidth, h: innerHeight },
    btnText: btn?.innerText?.trim(),
    canvas: canvas ? { w: Math.round(canvas.width), h: Math.round(canvas.height) } : null,
    shapes: document.querySelectorAll('.bpmn-canvas .djs-shape').length
  }
})()`)
console.log('IN FULLSCREEN', JSON.stringify(inFs))
assert(inFs.classList.includes('designer-v2--fullscreen') && (inFs.native || inFs.pseudo), '点击全屏后进入全屏状态（原生或页面内降级）')
assert(Math.abs(inFs.root.w - inFs.viewport.w) <= 2 && Math.abs(inFs.root.h - inFs.viewport.h) <= 2, '全屏后设计器铺满视口')
assert(inFs.btnText === '退出全屏', '全屏后按钮切换为退出全屏')
assert(inFs.shapes >= 1 && inFs.canvas && inFs.canvas.w > 900, '全屏后画布重新布局且流程内容保留')
await screenshot('设计器-全屏模式.png')

const exitRect = await evalJs(`(() => { const b = document.querySelector('[data-fullscreen-toggle]')?.getBoundingClientRect(); return b ? { x: b.left + b.width / 2, y: b.top + b.height / 2 } : null })()`)
if (exitRect) await clickAt(exitRect.x, exitRect.y)
await waitFor(`!document.querySelector('.designer-v2--fullscreen') && !document.fullscreenElement`, 4000)
await sleep(600)
const afterFs = await evalJs(`(() => { const root = document.querySelector('.designer-v2'); const r = root.getBoundingClientRect(); const btn = document.querySelector('[data-fullscreen-toggle]'); return { classList: root.className, h: Math.round(r.height), btnText: btn?.innerText?.trim(), fullscreenElement: !!document.fullscreenElement } })()`)
console.log('AFTER FULLSCREEN', JSON.stringify(afterFs))
assert(!afterFs.classList.includes('designer-v2--fullscreen') && !afterFs.fullscreenElement && afterFs.btnText === '全屏', '退出全屏后恢复页面布局与按钮文案')

/* ===== 4. 只读查看态同样有全屏入口 ===== */
await navigate(BASE + '/designer-v2?mode=view&modelId=45007', 1400)
const viewReady = await waitFor(`!!document.querySelector('.designer-v2') && document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1 && !document.querySelector('.designer-v2__overlay')`, 25000)
const viewFsBtn = await evalJs(`document.querySelector('[data-fullscreen-toggle]')?.innerText?.trim() || null`)
console.log('VIEW FULLSCREEN BTN', !!viewReady, viewFsBtn)
assert(!!viewReady && viewFsBtn === '全屏', '只读查看态也提供全屏按钮')

console.log('RUNTIME ERRORS', errors)
console.log('ALL LAYOUT/FULLSCREEN CHECKS DONE')
ws.close()