/**
 * 前三期全流程测试 · 第 3 步：浏览器真实走查（Headless Chrome CDP）
 *
 * 覆盖页面：登录、驾驶舱、流程定义管理（列表/新版查看态）、我的发起（终止/撤回）、
 * 我的待办（提交/回退/加签/详情）、我的已办、我的待阅/已阅、新版设计器追踪态。
 *
 * 前置：前端 :5173、后端 :8889、Chrome CDP :9222、leave_state.json 已存在。
 * 用法：node docs/测试/前三期流程测试/03_leave_flow_browser_e2e.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/前三期流程测试/'
const SHOTS = OUT_DIR + 'screenshots/'
const STATE = JSON.parse(fs.readFileSync(OUT_DIR + 'leave_state.json', 'utf8'))
const DEF_KEY = STATE.procKey || 'LeaveFlow'
const MODEL_ID = STATE.modelId
const TS = Date.now()
const BUS_D = `LEAVE-UI-D-${TS}`
const BUS_E = `LEAVE-UI-E-${TS}`
const BUS_G = `LEAVE-UI-G-${TS}`
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
const defects = []
function check(id, name, ok, detail = '', defTitle = '') {
  results.push({ id, name, ok: !!ok, detail })
  if (!ok && defTitle) defects.push({ id, name: defTitle, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`)
}

/* ==================== API 辅助（准备实例 / 断言状态 / 清理） ==================== */
async function apiLogin(username, password = 'admin') {
  const res = await fetch(API + '/login', {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString()
  })
  const m = /JSESSIONID=([^;]+)/.exec((res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie') || '']).join(';'))
  if (res.status !== 302 || !m) throw new Error(`api login failed: ${username}`)
  return m[1]
}
async function apiReq(cookie, method, p, { form, json } = {}) {
  const headers = { Cookie: `JSESSIONID=${cookie}`, 'X-Requested-With': 'XMLHttpRequest' }
  let body
  if (form) {
    headers['Content-Type'] = 'application/x-www-form-urlencoded'
    body = new URLSearchParams(form).toString()
  } else if (json !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(json)
  }
  const res = await fetch(API + p, { method, headers, body })
  const text = await res.text()
  let data
  try { data = JSON.parse(text) } catch { data = text }
  return { status: res.status, data, text }
}
const qs = (params) => Object.entries(params).filter(([, v]) => v !== undefined && v !== null)
  .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`).join('&')
const adminC = await apiLogin('ADMIN')
const zsC = await apiLogin('ZHANGSAN')
const lsC = await apiLogin('LISI')
const wwC = await apiLogin('WANGWU')
const tlC = await apiLogin('TESTLEADER')

async function startProc(busKey, leaveDays, comment) {
  const vars = { leaderUser: 'ZHANGSAN', hrUser: 'TESTLEADER', handoverUser: 'WANGWU', archiveUser: 'LISI', ccVarUser: 'WANGWU', leaveDays, comment }
  const r = await apiReq(adminC, 'GET', `/restOperate/startProc?${qs({ procDefId: DEF_KEY, busKey, userName: 'ADMIN', variables: vars })}`)
  if (!r.data || r.data.state !== 'S') throw new Error('startProc failed: ' + JSON.stringify(r.data).slice(0, 300))
  return r.data.data
}
async function instInfo(procInstId) {
  const r = await apiReq(adminC, 'GET', `/restOperate/procInstInfo?${qs({ procInstId })}`)
  return r.data && r.data.data
}
async function todoOf(cookie, userName, busKey) {
  const r = await apiReq(cookie, 'GET', `/restOperate/todo?${qs({ userName, variables: { pageNo: 1, pageSize: 50, busKey } })}`)
  return r.data && r.data.data ? r.data.data : []
}
async function terminateApi(procInstId, comment) {
  return apiReq(adminC, 'POST', '/api/my/terminate', { json: { procInstId, comment } })
}
async function submitNativeApi(cookie, userName, task, comment) {
  return apiReq(cookie, 'POST', '/restOperate/submit', {
    form: { userName, taskId: String(task.taskId), actDefId: task.nodeId, variables: JSON.stringify({ action: 'Submit', comment }) }
  })
}

/* ==================== 准备 3 个实例 ==================== */
let instD, instE, instG
try {
  instD = await startProc(BUS_D, 2, 'UI短假2天全流程测试')
  instE = await startProc(BUS_E, 5, 'UI长假5天全流程测试')
  instG = await startProc(BUS_G, 1, 'UI发起人撤回测试')
} catch (e) {
  console.error('准备实例失败', e)
  process.exit(1)
}
const instDId = String(instD.procInstId)
const instEId = String(instE.procInstId)
const instGId = String(instG.procInstId)
const state = { ts: TS, instances: { D: { busKey: BUS_D, procInstId: instDId }, E: { busKey: BUS_E, procInstId: instEId }, G: { busKey: BUS_G, procInstId: instGId } } }
console.log('INSTANCES=' + JSON.stringify(state.instances))

/* ==================== CDP 连接与页面辅助 ==================== */
const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
if (!page) throw new Error('no CDP page target')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej) })
let msgId = 0
const pending = new Map()
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(msg.error.message || 'CDP error'))
    else resolve(msg.result)
  }
})
function send(method, params = {}, timeout = 15000) {
  return new Promise((resolve, reject) => {
    const id = ++msgId
    const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP TIMEOUT ' + method)) }, timeout)
    pending.set(id, { resolve: (v) => { clearTimeout(timer); resolve(v) }, reject: (e) => { clearTimeout(timer); reject(e) } })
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
      if (await evalJs(expr)) return true
    } catch { /* ignore */ }
    await sleep(interval)
  }
  return false
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(900)
}
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(SHOTS + name, Buffer.from(data, 'base64'))
  } catch { /* ignore */ }
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
}

async function uiLogin(username) {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  const ready = await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 12000)
  if (!ready) throw new Error('登录页未加载')
  await evalJs(`(() => {
    const setVal = (el, val) => {
      const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, val);
      el.dispatchEvent(new Event('input', { bubbles: true }));
    };
    setVal(document.querySelector('input[placeholder="请输入用户名"]'), ${JSON.stringify(username)});
    setVal(document.querySelector('input[placeholder="请输入密码"]'), 'admin');
    const btn = Array.from(document.querySelectorAll('button')).find(b => b.innerText.trim() === '登录');
    if (!btn) return false;
    btn.click();
    return true;
  })()`)
  const ok = await waitFor(`location.pathname === '/home' || location.pathname === '/'`, 12000)
  if (!ok) throw new Error('UI 登录失败: ' + username)
  await sleep(900)
}

const setInputByPlaceholder = (placeholder, value) => `(() => {
  const el = Array.from(document.querySelectorAll('input, textarea')).find(e => (e.getAttribute('placeholder') || '').includes(${JSON.stringify(placeholder)}) && e.getClientRects().length > 0);
  if (!el) return false;
  const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
  Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, ${JSON.stringify(value)});
  el.dispatchEvent(new Event('input', { bubbles: true }));
  return true;
})()`
const setTextareaInModal = (value) => `(() => {
  const el = Array.from(document.querySelectorAll('.n-modal textarea')).find(e => e.getClientRects().length > 0);
  if (!el) return false;
  Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set.call(el, ${JSON.stringify(value)});
  el.dispatchEvent(new Event('input', { bubbles: true }));
  return true;
})()`
async function clickButtonIn(scopeExpr, text) {
  return evalJs(`(() => {
    const scope = ${scopeExpr} || document;
    const btn = Array.from(scope.querySelectorAll('button')).find(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === ${JSON.stringify(text)});
    if (!btn || btn.disabled) return false;
    btn.click();
    return true;
  })()`)
}
async function filterBusKeys(busKey) {
  const ok = await evalJs(setInputByPlaceholder('业务单号', busKey))
  await sleep(200)
  await clickButtonIn('document', '查询')
  await sleep(700)
  return ok
}
function rowHasBus(busKey) {
  return `Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find(tr => tr.innerText.includes(${JSON.stringify(busKey)}) && tr.getClientRects().length > 0)`
}
async function waitRow(busKey, timeout = 12000) {
  return waitFor(`!!(${rowHasBus(busKey)})`, timeout)
}
async function clickRowButton(busKey, text) {
  return evalJs(`(() => {
    const tr = ${rowHasBus(busKey)};
    if (!tr) return false;
    const btn = Array.from(tr.querySelectorAll('button')).find(b => (b.innerText || '').trim() === ${JSON.stringify(text)});
    if (!btn || btn.disabled) return false;
    btn.click();
    return true;
  })()`)
}
async function waitToast(textPart) {
  return waitFor(`Array.from(document.querySelectorAll('.n-message')).some(m => (m.innerText || '').includes(${JSON.stringify(textPart)}))`, 10000)
}
async function selectOptionIn(triggerExpr, optionText) {
  const clicked = await evalJs(`(() => { const el = ${triggerExpr}; if (!el) return false; el.click(); return true; })()`)
  if (!clicked) return false
  await sleep(400)
  const picked = await evalJs(`(() => {
    const opts = Array.from(document.querySelectorAll('.n-base-select-option')).filter(o => o.getClientRects().length > 0);
    const t = opts.find(o => (o.innerText || '').trim().includes(${JSON.stringify(optionText)}));
    if (!t) return false;
    t.click();
    return true;
  })()`)
  await sleep(450)
  return picked
}
async function getModalText() {
  return evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return m ? m.innerText : ''; })()`)
}

try {
  /* ==================== A. ADMIN：登录 / 驾驶舱 / 流程定义管理 / 新版查看态 ==================== */
  await uiLogin('ADMIN')
  const homeReady = await waitFor(`document.querySelectorAll('.n-card').length >= 3`, 15000)
  await sleep(900)
  const homeText = await evalJs(`document.body.innerText`)
  check('UI-01', 'ADMIN 浏览器登录成功并进入驾驶舱，首页 KPI 与快捷入口渲染', homeReady && homeText.includes('驾驶舱') && (homeText.includes('我的待办') || homeText.includes('待办')),
    JSON.stringify({ path: await evalJs('location.pathname'), hasCockpit: homeText.includes('驾驶舱') }))
  await screenshot('08-驾驶舱-首页.png')

  await navigate(BASE + '/model-manage')
  await waitRow('常用请假流程', 12000)
  const headers = await evalJs(`Array.from(document.querySelectorAll('.n-data-table-th')).map(th => th.innerText.trim()).filter(Boolean)`)
  const modelRowText = await evalJs(`((${rowHasBus('常用请假流程')})?.innerText || '')`)
  const removedCols = !headers.some((h) => h === '设计器' || h.includes('流程图列') || h === '流程图')
  check('UI-02', '流程定义管理：常用请假流程已部署；表格已去掉「设计器」「流程图」旧列', modelRowText.includes('已部署') && removedCols, JSON.stringify({ headers, row: modelRowText.slice(0, 160) }))
  await screenshot('09-流程定义管理-新布局.png')

  // 选中行（radio）→ 查看流程图
  const checked = await evalJs(`(() => {
    const tr = ${rowHasBus('常用请假流程')};
    if (!tr) return false;
    const cb = tr.querySelector('.n-checkbox');
    if (!cb) return false;
    cb.click();
    return true;
  })()`)
  await sleep(600)
  const viewBtnClicked = await evalJs(`(() => { const b = document.querySelector('[data-action="view"]'); if (!b || b.disabled) return false; b.click(); return true; })()`)
  const viewArrived = await waitFor(`location.pathname === '/designer-v2' && !!document.querySelector('.bpmn-canvas .djs-shape')`, 20000)
  await sleep(1000)
  const viewInfo = await evalJs(`({ url: location.pathname + location.search, shapes: document.querySelectorAll('.bpmn-canvas .djs-shape').length, text: document.body.innerText.slice(0, 500) })`)
  check('UI-03', '流程定义管理「查看流程图」→ 新版设计器查看态（/designer-v2?mode=view），画布加载 12 个图形', checked && viewBtnClicked && viewArrived && viewInfo.shapes >= 12 && viewInfo.url.includes('mode=view') && viewInfo.url.includes(`modelId=${MODEL_ID}`), JSON.stringify({ checked, viewBtnClicked, shapes: viewInfo.shapes, url: viewInfo.url }))
  await screenshot('10-新版设计器-查看态.png')

  /* ==================== B. LISI：待阅 → 标记已阅 → 已阅 ==================== */
  await uiLogin('LISI')
  await navigate(BASE + '/task/read-todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const readTodoFound = await waitRow(BUS_D, 10000)
  const readTodoRowText = await evalJs(`((${rowHasBus(BUS_D)})?.innerText || '')`)
  await screenshot('11-我的待阅-列表.png')
  const markClicked = await clickRowButton(BUS_D, '标记已阅')
  const markToast = await waitToast('已标记为已阅')
  const rowGone = await waitFor(`!(${rowHasBus(BUS_D)})`, 10000)
  await filterBusKeys('') // 清空筛选后去已阅确认
  await navigate(BASE + '/task/read-done')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const readDoneFound = await waitRow(BUS_D, 10000)
  check('UI-04', '我的待阅：筛选业务单号可见待阅记录（来源节点主管审批/知会来源 USER），点击「标记已阅」后移入已阅', readTodoFound && readTodoRowText.includes('主管审批') && (readTodoRowText.includes('USER') || readTodoRowText.includes('指定人员')) && markClicked && rowGone && readDoneFound,
    JSON.stringify({ readTodoFound, readTodoRowText: readTodoRowText.slice(0, 160), markClicked, markToast, rowGone, readDoneFound }))
  await screenshot('12-我的已阅-列表.png')

  /* ==================== C. ZHANGSAN：待办详情 / 审批历史 / 轨迹入口 / 提交弹窗与提交 ==================== */
  await uiLogin('ZHANGSAN')
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const zTodoFound = await waitRow(BUS_D, 10000)
  const zTodoRowText = await evalJs(`((${rowHasBus(BUS_D)})?.innerText || '')`)
  check('UI-05', 'ZHANGSAN 我的待办：出现短假实例 D（当前节点主管审批、处理人 ZHANGSAN）', zTodoFound && zTodoRowText.includes('主管审批') && zTodoRowText.includes('ZHANGSAN'), zTodoRowText.slice(0, 180))

  const detailClicked = await clickRowButton(BUS_D, '详情')
  const drawerVisible = await waitFor(`!!Array.from(document.querySelectorAll('.n-drawer')).find(d => d.getClientRects().length > 0)`, 8000)
  await sleep(900)
  const drawerText = await evalJs(`(Array.from(document.querySelectorAll('.n-drawer')).find(d => d.getClientRects().length > 0)?.innerText || '')`)
  check('UI-06', '待办「详情」抽屉：展示流程字段（业务单号/当前节点）与审批历史（填写请假单/主管审批）', detailClicked && drawerVisible && drawerText.includes(BUS_D) && drawerText.includes('填写请假单') && drawerText.includes('主管审批'),
    JSON.stringify({ detailClicked, drawerVisible, excerpt: drawerText.slice(0, 260) }))
  await screenshot('13-待办详情抽屉.png')

  const traceBtnState = await evalJs(`(() => { const d = Array.from(document.querySelectorAll('.n-drawer')).find(x => x.getClientRects().length > 0); const btn = Array.from(d?.querySelectorAll('button') || []).find(b => (b.innerText || '').includes('查看流程轨迹')); return { disabled: !!btn?.disabled || btn?.classList.contains('n-button--disabled'), text: d ? d.innerText.slice(-160) : '' }; })()`)
  await clickButtonIn(`Array.from(document.querySelectorAll('.n-drawer')).find(d => d.getClientRects().length > 0)`, '查看流程轨迹')
  await sleep(1500)
  const traceEntry = await evalJs(`({ url: location.pathname + location.search, iframe: document.querySelector('iframe')?.getAttribute('src') || '', text: document.body.innerText.slice(0, 400) })`)
  await screenshot('14-详情-查看流程轨迹入口.png')
  check('UI-07', '待办详情「查看流程轨迹」应可用并进入新版设计器追踪态（bpmn2 模型）', traceEntry.url.startsWith('/designer-v2') && traceEntry.url.includes('mode=trace') && traceEntry.url.includes(`procInstId=${instDId}`),
    JSON.stringify({ url: traceEntry.url, iframe: traceEntry.iframe, btn: traceBtnState }),
    '待办详情抽屉「查看流程轨迹」不可用：提示「流程实例缺少模型信息，无法查看流程轨迹」（待办列表/详情未携带 modelId），无法跳转新版设计器追踪态')

  // 直接访问新版追踪态验证功能本身
  await navigate(`${BASE}/designer-v2?mode=trace&modelId=${MODEL_ID}&procInstId=${instDId}`)
  const traceOk = await waitFor(`!!document.querySelector('.bpmn-canvas .djs-shape') && document.body.innerText.includes('流程追踪')`, 20000)
  await sleep(1200)
  const traceInfo = await evalJs(`({ shapes: document.querySelectorAll('.bpmn-canvas .djs-shape').length, text: document.body.innerText.slice(0, 700), comments: document.querySelectorAll('.trace-comment-list__item').length, highlighted: document.querySelectorAll('.bpmn-canvas .trace-active, .bpmn-canvas .trace-history, .bpmn-canvas .djs-element.trace-active, .bpmn-canvas .djs-element.trace-history').length })`)
  check('UI-08', '新版设计器追踪态（直接路由）：画布加载、流程追踪图例/审批意见面板与当前节点高亮可见', traceOk && traceInfo.shapes >= 12 && traceInfo.text.includes('审批意见') && traceInfo.comments >= 1 && traceInfo.highlighted >= 1,
    JSON.stringify({ shapes: traceInfo.shapes, comments: traceInfo.comments, highlighted: traceInfo.highlighted }))
  await screenshot('15-新版设计器-追踪态.png')

  // 回到待办，打开提交弹窗 → 检查候选 & 默认目标
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  await waitRow(BUS_D, 10000)
  const submitClicked = await clickRowButton(BUS_D, '提交')
  const modalReady = await waitFor(`!!Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, 8000)
  await sleep(1400)
  let submitModalText = await getModalText()
  // D-01：提交弹窗改为只读「下一节点预览」，不再有目标节点下拉
  const targetSelectPresent = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return !!m?.querySelector('.n-base-selection'); })()`)
  const previewNodes = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return Array.from(m?.querySelectorAll('.preview-nodes .n-tag') || []).map(e => (e.innerText || '').trim()).filter(Boolean); })()`)
  submitModalText = await getModalText()
  await screenshot('16-待办提交弹窗-短假.png')
  check('UI-09', 'D-01：短假提交弹窗只读预览并行双分支（部门交接/行政备案），无目标节点下拉（由引擎自动路由）', submitClicked && modalReady && !targetSelectPresent && previewNodes.some((o) => o.includes('部门交接')) && previewNodes.some((o) => o.includes('行政备案')) && !previewNodes.some((o) => o.includes('人事审批')) && submitModalText.includes('下一节点预览'),
    JSON.stringify({ targetSelectPresent, previewNodes, modal: submitModalText.slice(0, 180) }))

  // 直接确认提交（原生 complete，由 BPMN 引擎路由）
  await evalJs(setTextareaInModal('UI提交：主管同意（短假2天）'))
  await sleep(200)
  const primaryClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '提交')
  const confirmingReady = await waitFor(`Array.from(document.querySelectorAll('.n-modal button')).some(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '确认执行')`, 5000)
  const confirmClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认执行')
  const submitToast = await waitToast('提交成功')
  await sleep(800)
  const dAfterSubmit = await instInfo(instDId)
  const zTodoDAfter = await todoOf(zsC, 'ZHANGSAN', BUS_D)
  const wTodoDAfter = await todoOf(wwC, 'WANGWU', BUS_D)
  const lTodoDAfter = await todoOf(lsC, 'LISI', BUS_D)
  check('UI-10', 'D-01：短假 UI 提交走原生引擎路由，生成并行双待办（部门交接 WANGWU + 行政备案 LISI）', primaryClicked && confirmingReady && confirmClicked && submitToast && String(dAfterSubmit.curNodeId) === 'Archive,Handover' && wTodoDAfter.length === 1 && lTodoDAfter.length === 1,
    JSON.stringify({ primaryClicked, confirmingReady, confirmClicked, submitToast, curNodeId: dAfterSubmit && dAfterSubmit.curNodeId, currUser: dAfterSubmit && dAfterSubmit.currUser, zsTodo: zTodoDAfter.length, wwTodo: wTodoDAfter.length, lsTodo: lTodoDAfter.length }))

  // 我的已办
  await navigate(BASE + '/task/done')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const doneRowFound = await waitRow(BUS_D, 10000)
  check('UI-11', 'ZHANGSAN 我的已办：出现刚提交的短假实例 D', doneRowFound, doneRowFound ? 'row found' : 'row not found')
  await screenshot('17-我的已办-列表.png')

  /* ==================== D. WANGWU 完成部门交接（API）→ LISI UI 提交行政备案 → 并行汇合 → 归档确认；随后 ADMIN 终止清理 ==================== */
  const wTodoDUi = await todoOf(wwC, 'WANGWU', BUS_D)
  const wTaskDUi = wTodoDUi.find((t) => t.nodeId === 'Handover')
  const wSubmitDUi = wTaskDUi ? await submitNativeApi(wwC, 'WANGWU', wTaskDUi, 'UI走查：部门交接完成（短假）') : false
  await uiLogin('LISI')
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const lTodoRowFound = await waitRow(BUS_D, 10000)
  const lTodoRowText = await evalJs(`((${rowHasBus(BUS_D)})?.innerText || '')`)
  await screenshot('18-并行单分支-行政备案待办.png')
  check('UI-12', 'D-01：并行期间 LISI 待办见「行政备案」，WANGWU 的「部门交接」待办独立存在（未互相覆盖）', lTodoRowFound && lTodoRowText.includes('行政备案') && wTodoDUi.some((t) => t.nodeId === 'Handover'), JSON.stringify({ lTodoRowFound, text: lTodoRowText.slice(0, 120), wwTodo: wTodoDUi.map((t) => t.nodeId) }))
  // LISI 提交行政备案
  await clickRowButton(BUS_D, '提交')
  await waitFor(`!!Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, 8000)
  await sleep(1200)
  await evalJs(setTextareaInModal('UI提交：行政备案完成'))
  await sleep(200)
  await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '提交')
  await waitFor(`Array.from(document.querySelectorAll('.n-modal button')).some(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '确认执行')`, 5000)
  await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认执行')
  const lToast = await waitToast('提交成功')
  await sleep(1200)
  const dAfterArchive = await instInfo(instDId)
  const dHistAfterArchive = await apiReq(adminC, 'GET', `/restOperate/findHistory?${qs({ procInstId: instDId })}`)
  const dHistNodes = (dHistAfterArchive.data?.data || dHistAfterArchive.data || []).map((h) => h.nodeId)
  const zTodoDAfter2 = await todoOf(zsC, 'ZHANGSAN', BUS_D)
  const startedApiAfter = await apiReq(adminC, 'GET', `/api/my/started?${qs({ busKey: BUS_D, pageNum: 1, pageSize: 10 })}`)
  await navigate(BASE + '/task/done')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const lDoneFound = await waitRow(BUS_D, 10000)
  check('UI-13', '并行汇合：WANGWU 完成部门交接后，LISI UI 提交行政备案 → 流程到达「归档确认」并生成 ZHANGSAN 待办；LISI 已办出现实例 D', lToast && wSubmitDUi && dHistNodes.includes('Confirm') && zTodoDAfter2.some((t) => t.nodeId === 'Confirm') && lDoneFound,
    JSON.stringify({ toast: lToast, wSubmitDUi, curNode: dAfterArchive && dAfterArchive.curNodeId, currUser: dAfterArchive && dAfterArchive.currUser, histNodes: dHistNodes, zhangsanTodo: zTodoDAfter2.map((t) => t.nodeId), lisiDoneFound: lDoneFound }))

  /* ==================== E. ADMIN：我的发起 - 终止卡住的实例 D ==================== */
  await uiLogin('ADMIN')
  await navigate(BASE + '/task/started')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_D)
  const startedFound = await waitRow(BUS_D, 10000)
  const terminateClicked = await clickRowButton(BUS_D, '终止')
  const terminateModal = await waitFor(`Array.from(document.querySelectorAll('.n-modal')).some(m => m.getClientRects().length > 0 && (m.innerText || '').includes('终止流程'))`, 6000)
  await sleep(400)
  await evalJs(setTextareaInModal('UI走查结束终止卡住的测试实例 D'))
  await sleep(200)
  const confirmTermClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认终止')
  const termToast = await waitToast('流程已终止')
  await sleep(900)
  const dTerm = await instInfo(instDId)
  const dTodosAfterTerm = (await todoOf(lsC, 'LISI', BUS_D)).length
  await filterBusKeys(BUS_D)
  const startedTermText = await evalJs(`((${rowHasBus(BUS_D)})?.innerText || '')`)
  check('UI-14', '我的发起：ADMIN 终止运行中实例 D，提示成功；列表状态变为已结束，实例无残留待办', startedFound && terminateClicked && terminateModal && confirmTermClicked && termToast && String(dTerm.curNode).includes('已结束') && dTodosAfterTerm === 0 && startedTermText.includes('已结束'),
    JSON.stringify({ startedFound, terminateClicked, terminateModal, confirmTermClicked, termToast, curNode: dTerm && dTerm.curNode, curNodeId: dTerm && dTerm.curNodeId, row: startedTermText.slice(0, 120) }))
  await screenshot('19-我的发起-终止后.png')

  /* ==================== F. ZHANGSAN：长假实例 E 提交弹窗缺陷（应命中人事审批） ==================== */
  await uiLogin('ZHANGSAN')
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_E)
  await waitRow(BUS_E, 10000)
  await clickRowButton(BUS_E, '提交')
  await waitFor(`!!Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, 8000)
  await sleep(1400)
  const eSelPresent = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return !!m?.querySelector('.n-base-selection'); })()`)
  const ePreviewNodes = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return Array.from(m?.querySelectorAll('.preview-nodes .n-tag') || []).map(e => (e.innerText || '').trim()).filter(Boolean); })()`)
  await screenshot('20-待办提交弹窗-长假.png')
  check('UI-15', 'D-02：长假 5 天提交弹窗只读预览命中排他网关条件分支「人事审批」，而非并行分支', !eSelPresent && ePreviewNodes.some((o) => o.includes('人事审批')) && !ePreviewNodes.some((o) => o.includes('部门交接')) && !ePreviewNodes.some((o) => o.includes('行政备案')),
    JSON.stringify({ eSelPresent, ePreviewNodes }))
  // 关闭弹窗（取消）
  await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '取消')
  await sleep(500)

  /* ==================== G. TESTLEADER：加签转办（UI）→ 回退（UI） ==================== */
  // API 原生提交主管审批到人事审批（验证引擎路由后再用 UI 测人事节点操作）
  const eLeaderTodo = await todoOf(zsC, 'ZHANGSAN', BUS_E)
  await submitNativeApi(zsC, 'ZHANGSAN', eLeaderTodo[0], '主管审批通过（转人事）')
  const eAtHr = await instInfo(instEId)
  const eHrTodo = await todoOf(tlC, 'TESTLEADER', BUS_E)
  check('UI-16', '实例 E 经原生引擎提交到达人事审批 TESTLEADER（供后续 UI 加签/回退测试）', eAtHr && eAtHr.curNodeId === 'HrApprove' && eHrTodo.length === 1 && eHrTodo[0].nodeId === 'HrApprove', JSON.stringify({ curNodeId: eAtHr && eAtHr.curNodeId, tlTodo: eHrTodo.length }))

  await uiLogin('TESTLEADER')
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_E)
  await waitRow(BUS_E, 10000)
  await clickRowButton(BUS_E, '加签')
  const reassignModal = await waitFor(`Array.from(document.querySelectorAll('.n-modal')).some(m => m.getClientRects().length > 0 && (m.innerText || '').includes('加签方式'))`, 8000)
  await sleep(900)
  const reassignText = await getModalText()
  // 选择方式：转办（第二个 select），处理人：王五（第一个 select? 顺序：方式 select[0], 处理人 select[1]）
  await selectOptionIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)?.querySelectorAll('.n-base-selection')[0]`, '转办')
  await sleep(300)
  const pickWang = await selectOptionIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)?.querySelectorAll('.n-base-selection')[1]`, 'WANGWU')
  await sleep(300)
  await evalJs(setTextareaInModal('UI加签：转办给王五'))
  await screenshot('21-待办加签弹窗-转办.png')
  const reassignConfirmClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认加签')
  const reassignToast = await waitToast('转办成功')
  await sleep(800)
  const wTodoE = await todoOf(wwC, 'WANGWU', BUS_E)
  const tlTodoEAfter = await todoOf(tlC, 'TESTLEADER', BUS_E)
  check('UI-17', '我的待办「加签」弹窗：切到转办并选王五，确认后提示转办成功；WANGWU 收到人事审批待办、TESTLEADER 待办清空', reassignModal && reassignText.includes('不含多人并行会签') && pickWang && reassignConfirmClicked && reassignToast && wTodoE.length === 1 && wTodoE[0].nodeId === 'HrApprove' && tlTodoEAfter.length === 0,
    JSON.stringify({ reassignModal, pickWang, reassignConfirmClicked, reassignToast, wwTodo: wTodoE.length, tlTodo: tlTodoEAfter.length, text: reassignText.slice(0, 160) }))

  // API 把任务转回 TESTLEADER（单任务 taskAssign 可用）
  await apiReq(wwC, 'POST', '/restOperate/taskAssign', { form: { procInstId: instEId, userToId: 'TESTLEADER' } })
  await sleep(300)

  // TESTLEADER 回退 UI（先刷新待办）
  await navigate(BASE + '/task/todo')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_E)
  await waitRow(BUS_E, 10000)
  await clickRowButton(BUS_E, '回退')
  const backModal = await waitFor(`Array.from(document.querySelectorAll('.n-modal')).some(m => m.getClientRects().length > 0 && (m.innerText || '').includes('退回任务'))`, 8000)
  await sleep(900)
  // 回退弹窗第一个 select 是目标节点
  const backTargets = await (async () => {
    await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); const sel = m?.querySelector('.n-base-selection'); if (sel) sel.click(); })()`)
    await sleep(400)
    const opts = await evalJs(`Array.from(document.querySelectorAll('.n-base-select-option')).filter(o => o.getClientRects().length > 0).map(o => o.innerText.trim())`)
    return opts
  })()
  const pickLeader = await evalJs(`(() => {
    const t = Array.from(document.querySelectorAll('.n-base-select-option')).filter(o => o.getClientRects().length > 0).find(o => (o.innerText || '').includes('主管审批'));
    if (!t) return false; t.click(); return true;
  })()`)
  await sleep(400)
  await evalJs(setTextareaInModal('UI回退：请主管复核'))
  await screenshot('22-待办回退弹窗.png')
  const backPrimaryClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '回退')
  await waitFor(`Array.from(document.querySelectorAll('.n-modal button')).some(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '确认执行')`, 5000)
  const backConfirmClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认执行')
  const backToast = await waitToast('回退成功')
  await sleep(1000)
  const eAfterBack = await instInfo(instEId)
  const eBackTodo = await todoOf(zsC, 'ZHANGSAN', BUS_E)
  check('UI-18', '人事审批 UI 回退：候选含「主管审批/填写请假单」，选主管审批确认后回退成功，实例回到主管审批 ZHANGSAN', backModal && backTargets.some((o) => o.includes('主管审批')) && backTargets.some((o) => o.includes('填写请假单')) && pickLeader && backPrimaryClicked && backConfirmClicked && backToast && eAfterBack && eAfterBack.curNodeId === 'Leader' && eAfterBack.currUser === 'ZHANGSAN' && eBackTodo.some((t) => t.nodeId === 'Leader'),
    JSON.stringify({ backModal, backTargets, pickLeader, backPrimaryClicked, backConfirmClicked, backToast, curNodeId: eAfterBack && eAfterBack.curNodeId, curUser: eAfterBack && eAfterBack.currUser, zsTodo: eBackTodo.map((t) => t.nodeId) }))

  /* ==================== H. ADMIN：我的发起 - 撤回实例 G（UI） ==================== */
  await uiLogin('ADMIN')
  await navigate(BASE + '/task/started')
  await waitFor(`document.querySelectorAll('.n-data-table').length > 0`, 12000)
  await filterBusKeys(BUS_G)
  await waitRow(BUS_G, 10000)
  const recallClicked = await clickRowButton(BUS_G, '撤回')
  const recallModal = await waitFor(`Array.from(document.querySelectorAll('.n-modal')).some(m => m.getClientRects().length > 0 && (m.innerText || '').includes('撤回流程'))`, 8000)
  await sleep(400)
  await evalJs(setTextareaInModal('UI走查：发起人撤回测试'))
  await sleep(200)
  const recallConfirmClicked = await clickButtonIn(`Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, '确认撤回')
  const recallToast = await waitToast('撤回成功')
  await sleep(1000)
  const gAfterRecall = await instInfo(instGId)
  const gTodo = await todoOf(adminC, 'ADMIN', BUS_G)
  check('UI-19', '我的发起「撤回」：ADMIN 撤回实例 G 成功，流程回到发起人节点（填写请假单），ADMIN 收到待办', recallClicked && recallModal && recallConfirmClicked && recallToast && gAfterRecall && gAfterRecall.curNodeId === 'Submit' && gAfterRecall.currUser === 'ADMIN' && gTodo.some((t) => t.nodeId === 'Submit'),
    JSON.stringify({ recallClicked, recallModal, recallConfirmClicked, recallToast, curNodeId: gAfterRecall && gAfterRecall.curNodeId, currUser: gAfterRecall && gAfterRecall.currUser, adminTodo: gTodo.map((t) => t.nodeId) }))

  /* ==================== 清理：API 终止仍在运行的 E、G ==================== */
  await terminateApi(instEId, 'UI 走查结束清理 E')
  await terminateApi(instGId, 'UI 走查结束清理 G')
} catch (err) {
  check('ERR', '浏览器走查脚本异常', false, err && err.stack ? err.stack.split('\n').slice(0, 4).join(' | ') : String(err))
} finally {
  // 兜底清理：终止 D/E/G（若仍在运行）
  for (const id of [instDId, instEId, instGId]) {
    try { await terminateApi(id, 'UI 走查找漏清理') } catch { /* ignore */ }
  }
  const passed = results.filter((r) => r.ok).length
  const failed = results.length - passed
  const summary = { total: results.length, passed, failed, defects, instances: state.instances }
  fs.writeFileSync(OUT_DIR + 'leave_browser_results.json', JSON.stringify({ summary, results, screenshots: fs.readdirSync(SHOTS).filter((f) => /^(08|09|10|11|12|13|14|15|16|17|18|19|20|21|22)-/.test(f)) }, null, 2))
  console.log('\n--- DEFECTS ---')
  console.log(defects.length ? JSON.stringify(defects, null, 2) : '(none)')
  console.log(`\nSUMMARY | total=${results.length} passed=${passed} failed=${failed}`)
  ws.close()
  if (failed > 0) process.exitCode = 1
}