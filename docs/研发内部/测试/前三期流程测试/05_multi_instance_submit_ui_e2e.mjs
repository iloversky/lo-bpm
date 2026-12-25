/**
 * 待办提交弹窗：并行分支 + 多实例按节点选人浏览器走查（Headless Chrome CDP）
 *
 * 流程结构与 04 脚本一致：
 *   Start → Submit → Leader → Fork → (ReviewMI 并行多实例, Approve 单人) → Join → SeqMI 顺序多实例 → End
 *
 * 覆盖：
 *   - 我的待办点击提交，弹窗展示并行分支 ReviewMI / Approve 及标签（并行分支、并行多实例）
 *   - ReviewMI 使用多选下拉选 3 人，Approve 使用单选下拉改选 TESTLEADER，多选/单选控件可搜索
 *   - 二次确认展示各节点人员摘要，确认后提交成功
 *   - 后端实际生成 3 个并行多实例任务并分别派给 3 人、1 个归档审批任务派给 TESTLEADER
 *
 * 前置：前端 :5173、后端 :8889、Chrome CDP :9222、账号口令 admin。
 * 用法：node docs/测试/前三期流程测试/05_multi_instance_submit_ui_e2e.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/前三期流程测试/'
const SHOTS = OUT_DIR + 'screenshots/'
const TS = Date.now()
const MODEL_NAME = `多实例提交弹窗验证-${TS}`
const PROC_KEY = `MultiInstanceUi${TS}`
const BUS = `MI-UI-${TS}`
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
function check(id, name, ok, detail = '') {
  results.push({ id, name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`)
}

async function login(username, password = 'admin') {
  const res = await fetch(API + '/login', {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString()
  })
  const m = /JSESSIONID=([^;]+)/.exec((res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie') || '']).join(';'))
  if (res.status !== 302 || !m) throw new Error(`login failed: ${username}`)
  return m[1]
}
function apiClient(cookie, userName) {
  async function req(p, { method = 'GET', json, form } = {}) {
    const headers = { Cookie: `JSESSIONID=${cookie}`, 'X-Requested-With': 'XMLHttpRequest' }
    let body
    if (json !== undefined) {
      headers['Content-Type'] = 'application/json'
      body = JSON.stringify(json)
    } else if (form) {
      headers['Content-Type'] = 'application/x-www-form-urlencoded'
      body = new URLSearchParams(form).toString()
    }
    const res = await fetch(API + p, { method, headers, body })
    const text = await res.text()
    let data
    try { data = JSON.parse(text) } catch { data = text }
    return data
  }
  return { userName, get: (p) => req(p), post: (p, opts) => req(p, { method: 'POST', ...opts }), put: (p, opts) => req(p, { method: 'PUT', ...opts }) }
}
const qs = (params) => Object.entries(params).filter(([, v]) => v !== undefined && v !== null)
  .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`).join('&')

const XML = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${PROC_KEY}" name="${MODEL_NAME}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Submit" name="填写申请" />
    <userTask id="Leader" name="主管审批" activiti:assignee="\${leaderUser}" />
    <parallelGateway id="Fork" name="并行处理" />
    <userTask id="ReviewMI" name="并行会审" activiti:assignee="\${reviewer}">
      <multiInstanceLoopCharacteristics isSequential="false" activiti:collection="\${reviewers}" activiti:elementVariable="reviewer" />
    </userTask>
    <userTask id="Approve" name="归档审批" activiti:assignee="\${approver}" />
    <parallelGateway id="Join" name="并行汇合" />
    <userTask id="SeqMI" name="顺序复核" activiti:assignee="\${seqReviewer}">
      <multiInstanceLoopCharacteristics isSequential="true" activiti:collection="\${seqReviewers}" activiti:elementVariable="seqReviewer" />
    </userTask>
    <endEvent id="End" name="结束" />
    <sequenceFlow id="F1" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="F1b" sourceRef="Submit" targetRef="Leader" />
    <sequenceFlow id="F2" sourceRef="Leader" targetRef="Fork" />
    <sequenceFlow id="F3" sourceRef="Fork" targetRef="ReviewMI" />
    <sequenceFlow id="F4" sourceRef="Fork" targetRef="Approve" />
    <sequenceFlow id="F5" sourceRef="ReviewMI" targetRef="Join" />
    <sequenceFlow id="F6" sourceRef="Approve" targetRef="Join" />
    <sequenceFlow id="F7" sourceRef="Join" targetRef="SeqMI" />
    <sequenceFlow id="F8" sourceRef="SeqMI" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${PROC_KEY}">
    <bpmndi:BPMNPlane bpmnElement="${PROC_KEY}" id="P_${PROC_KEY}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S_Start"><omgdc:Bounds x="40" y="202" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S_Submit"><omgdc:Bounds x="100" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Leader" id="S_Leader"><omgdc:Bounds x="230" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Fork" id="S_Fork"><omgdc:Bounds x="370" y="195" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="ReviewMI" id="S_ReviewMI"><omgdc:Bounds x="470" y="90" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Approve" id="S_Approve"><omgdc:Bounds x="470" y="250" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Join" id="S_Join"><omgdc:Bounds x="620" y="195" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="SeqMI" id="S_SeqMI"><omgdc:Bounds x="720" y="180" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S_End"><omgdc:Bounds x="870" y="202" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="F1" id="E1"><omgdi:waypoint x="76" y="220" /><omgdi:waypoint x="100" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F1b" id="E1b"><omgdi:waypoint x="200" y="220" /><omgdi:waypoint x="230" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F2" id="E2"><omgdi:waypoint x="330" y="220" /><omgdi:waypoint x="370" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F3" id="E3"><omgdi:waypoint x="395" y="195" /><omgdi:waypoint x="395" y="130" /><omgdi:waypoint x="470" y="130" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F4" id="E4"><omgdi:waypoint x="395" y="245" /><omgdi:waypoint x="395" y="290" /><omgdi:waypoint x="470" y="290" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F5" id="E5"><omgdi:waypoint x="570" y="130" /><omgdi:waypoint x="645" y="130" /><omgdi:waypoint x="645" y="195" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F6" id="E6"><omgdi:waypoint x="570" y="290" /><omgdi:waypoint x="645" y="290" /><omgdi:waypoint x="645" y="245" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F7" id="E7"><omgdi:waypoint x="670" y="220" /><omgdi:waypoint x="720" y="220" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="F8" id="E8"><omgdi:waypoint x="820" y="220" /><omgdi:waypoint x="870" y="220" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`

/* ==================== 准备：创建并部署模型、启动实例到主管审批 ==================== */
const adminCookie = await login('ADMIN')
const A = apiClient(adminCookie, 'ADMIN')
const created = await A.post('/api/designer/models', { json: { name: MODEL_NAME, description: '多实例提交弹窗验证', systemId: 4 } })
const modelId = created?.data
if (created?.code !== 0 || !Number.isInteger(modelId)) throw new Error('创建模型失败: ' + JSON.stringify(created).slice(0, 200))
const saved = await A.put(`/api/designer/models/${modelId}/xml`, { json: { name: MODEL_NAME, description: '多实例提交弹窗验证', xml: XML } })
if (saved?.code !== 0) throw new Error('保存 XML 失败: ' + JSON.stringify(saved).slice(0, 300))
const deployed = await A.post(`/api/designer/models/${modelId}/deploy`)
if (deployed?.code !== 0) throw new Error('部署失败: ' + JSON.stringify(deployed).slice(0, 300))
const started = await A.get(`/restOperate/startProc?${qs({ procDefId: PROC_KEY, busKey: BUS, userName: 'ADMIN', variables: { leaderUser: 'ADMIN', approver: 'TESTLEADER', reviewers: ['ZHANGSAN'], seqReviewers: ['LISI', 'WANGWU'] } })}`)
if (started?.state !== 'S' || started?.data?.curNodeId !== 'Leader') throw new Error('启动流程失败: ' + JSON.stringify(started).slice(0, 300))

/* ==================== CDP ==================== */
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
    try { if (await evalJs(expr)) return true } catch { /* ignore */ }
    await sleep(interval)
  }
  return false
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(900)
}
async function screenshot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
  fs.writeFileSync(SHOTS + name, Buffer.from(data, 'base64'))
}
async function uiLogin(username) {
  await send('Network.clearBrowserCookies')
  await navigate(BASE + '/login')
  const ready = await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 12000)
  if (!ready) throw new Error('登录页未加载')
  await evalJs(`(() => {
    const setVal = (el, val) => { Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, val); el.dispatchEvent(new Event('input', { bubbles: true })); };
    setVal(document.querySelector('input[placeholder="请输入用户名"]'), ${JSON.stringify(username)});
    setVal(document.querySelector('input[placeholder="请输入密码"]'), 'admin');
    Array.from(document.querySelectorAll('button')).find(b => b.innerText.trim() === '登录')?.click();
  })()`)
  if (!(await waitFor(`location.pathname === '/home' || location.pathname === '/'`, 12000))) throw new Error('UI 登录失败')
  await sleep(700)
}
async function openTodoAndSubmit() {
  await navigate(BASE + '/task/todo')
  const ready = await waitFor(`document.querySelectorAll('.n-data-table-tbody .n-data-table-tr').length > 0`, 15000)
  if (!ready) throw new Error('待办列表未加载')
  // 筛选业务单号
  await evalJs(`(() => {
    const el = Array.from(document.querySelectorAll('input')).find(e => (e.getAttribute('placeholder') || '').includes('业务单号') && e.getClientRects().length > 0);
    if (!el) return false;
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, ${JSON.stringify(BUS)});
    el.dispatchEvent(new Event('input', { bubbles: true }));
    return true;
  })()`)
  await sleep(200)
  await evalJs(`Array.from(document.querySelectorAll('button')).find(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '查询')?.click()`)
  await sleep(700)
  const rowReady = await waitFor(`Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).some(tr => tr.innerText.includes(${JSON.stringify(BUS)}))`, 10000)
  if (!rowReady) throw new Error('未找到实例待办行')
  const clicked = await evalJs(`(() => {
    const tr = Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find(tr => tr.innerText.includes(${JSON.stringify(BUS)}));
    const btn = Array.from(tr.querySelectorAll('button')).find(b => (b.innerText || '').trim() === '提交');
    if (!btn || btn.disabled) return false;
    btn.click();
    return true;
  })()`)
  await waitFor(`!!Array.from(document.querySelectorAll('.n-modal')).find(m => m.getClientRects().length > 0)`, 8000)
  await sleep(500)
  return clicked
}
async function openSelect(index) {
  await evalJs(`document.querySelectorAll('.node-preview-item .node-preview-select .n-base-selection')[${index}]?.click()`)
  await sleep(350)
}
async function clickOption(text) {
  const ok = await evalJs(`(() => {
    const opt = Array.from(document.querySelectorAll('.n-base-select-option')).find(o => o.getClientRects().length > 0 && (o.innerText || '').trim().includes(${JSON.stringify(text)}));
    if (!opt) return false;
    opt.click();
    return true;
  })()`)
  await sleep(300)
  return ok
}
async function closeMenus() {
  await evalJs(`(() => {
    const target = document.querySelector('.n-modal .n-card-header') || document.body;
    for (const type of ['mousedown', 'mouseup', 'click']) {
      target.dispatchEvent(new MouseEvent(type, { bubbles: true, cancelable: true }));
    }
    document.activeElement?.blur?.();
  })()`)
  await sleep(400)
}

try {
  await uiLogin('ADMIN')
  const submittedOpen = await openTodoAndSubmit()
  const modalText = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return m ? m.innerText : ''; })()`)
  const nodeInfo = await evalJs(`Array.from(document.querySelectorAll('.node-preview-item')).map(item => ({ head: item.querySelector('.node-preview-head')?.innerText || '', hasMultiple: !!item.querySelector('.n-base-selection--multiple'), selectCount: item.querySelectorAll('.n-base-selection').length }))`)
  const searchable = await evalJs(`Array.from(document.querySelectorAll('.node-preview-item .n-base-selection')).every(sel => !!sel.querySelector('input'))`)
  check(
    'UI-MI-01',
    '待办点击提交打开弹窗，展示并行分支「并行会审」「归档审批」及并行分支/并行多实例标签',
    submittedOpen && modalText.includes('下一节点及处理人') && modalText.includes('并行会审') && modalText.includes('归档审批') &&
      modalText.includes('并行分支') && modalText.includes('并行多实例') && nodeInfo.length === 2,
    JSON.stringify({ submittedOpen, nodeInfo })
  )
  const multiIdx = nodeInfo.findIndex((n) => n.head.includes('并行多实例'))
  const singleIdx = nodeInfo.findIndex((n) => n.head.includes('并行分支') && !n.head.includes('并行多实例'))
  check(
    'UI-MI-02',
    '多实例节点渲染多选下拉，普通节点渲染单选下拉，下拉均带搜索输入框',
    multiIdx >= 0 && singleIdx >= 0 && multiIdx !== singleIdx &&
      nodeInfo[multiIdx]?.hasMultiple === true && nodeInfo[multiIdx]?.selectCount === 1 &&
      nodeInfo[singleIdx]?.hasMultiple === false && nodeInfo[singleIdx]?.selectCount === 1 && searchable,
    JSON.stringify({ nodeInfo, multiIdx, singleIdx, searchable })
  )
  await screenshot('23-待办提交弹窗-并行多实例选人初始.png')

  // ReviewMI 多选：按姓名选择 张三 / 李四 / 王五（界面展示 realname，提交值为 username）
  await openSelect(multiIdx)
  const pickZhang = await clickOption('张三')
  await openSelect(multiIdx)
  const pickLi = await clickOption('李四')
  await openSelect(multiIdx)
  const pickWang = await clickOption('王五')
  await closeMenus()
  // Approve 单选：改选 TESTLEADER（界面显示姓名 测试部门领导）
  await openSelect(singleIdx)
  const pickTestLeader = await clickOption('测试部门领导')
  await closeMenus()
  const pickedText = await evalJs(`Array.from(document.querySelectorAll('.node-preview-item')).map(item => ({ head: item.querySelector('.node-preview-head')?.innerText || '', value: item.querySelector('.n-base-selection')?.innerText || '' }))`)
  const multiPicked = pickedText[multiIdx]?.value || ''
  const singlePicked = pickedText[singleIdx]?.value || ''
  check(
    'UI-MI-03',
    '多实例节点可依次多选 3 人，普通节点可改选为 TESTLEADER',
    pickZhang && pickLi && pickWang && pickTestLeader &&
      multiPicked.includes('张三') && multiPicked.includes('李四') && multiPicked.includes('王五') &&
      singlePicked.includes('测试部门领导'),
    JSON.stringify(pickedText)
  )

  // 填写审批意见并进入二次确认
  await evalJs(`(() => {
    const el = Array.from(document.querySelectorAll('.n-modal textarea')).find(e => e.getClientRects().length > 0);
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set.call(el, '同意，按节点分配');
    el.dispatchEvent(new Event('input', { bubbles: true }));
  })()`)
  await evalJs(`Array.from(document.querySelectorAll('.n-modal button')).find(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '提交')?.click()`)
  const confirmReady = await waitFor(`!!document.querySelector('.n-modal .confirm-hint')`, 5000)
  const confirmText = await evalJs(`(() => { const m = Array.from(document.querySelectorAll('.n-modal')).find(x => x.getClientRects().length > 0); return m ? m.innerText : ''; })()`)
  check(
    'UI-MI-04',
    '二次确认展示各节点处理人摘要：并行会审 张三/李四/王五、归档审批 测试部门领导',
    confirmReady && confirmText.includes('并行会审：') && confirmText.includes('张三') && confirmText.includes('李四') && confirmText.includes('王五') && confirmText.includes('归档审批：') && confirmText.includes('测试部门领导'),
    confirmText.slice(0, 400)
  )
  await screenshot('24-待办提交弹窗-二次确认摘要.png')

  await evalJs(`Array.from(document.querySelectorAll('.n-modal button')).find(b => b.getClientRects().length > 0 && (b.innerText || '').trim() === '确认执行')?.click()`)
  const submitOk = await waitFor(`!Array.from(document.querySelectorAll('.n-modal')).some(m => m.getClientRects().length > 0) && Array.from(document.querySelectorAll('.n-message')).some(m => (m.innerText || '').includes('成功'))`, 12000)
  await sleep(700)
  const z = apiClient(await login('ZHANGSAN'), 'ZHANGSAN')
  const l = apiClient(await login('LISI'), 'LISI')
  const w = apiClient(await login('WANGWU'), 'WANGWU')
  const t = apiClient(await login('TESTLEADER'), 'TESTLEADER')
  const todoOf = async (c) => {
    const r = await c.get(`/restOperate/todo?${qs({ userName: c.userName, variables: { pageNo: 1, pageSize: 100, busKey: BUS } })}`)
    return r?.data || []
  }
  const [zT, lT, wT, tT] = await Promise.all([todoOf(z), todoOf(l), todoOf(w), todoOf(t)])
  const okAssign = (list, node, user) => list.length === 1 && list[0].nodeId === node && list[0].assignee === user
  check(
    'UI-MI-05',
    '界面提交成功后，后端生成 3 个并行多实例任务并一一派给 ZHANGSAN/LISI/WANGWU，归档审批派给 TESTLEADER',
    submitOk && okAssign(zT, 'ReviewMI', 'ZHANGSAN') && okAssign(lT, 'ReviewMI', 'LISI') && okAssign(wT, 'ReviewMI', 'WANGWU') && okAssign(tT, 'Approve', 'TESTLEADER'),
    JSON.stringify({ submitOk, z: zT.map((x) => `${x.nodeId}:${x.assignee}`), l: lT.map((x) => `${x.nodeId}:${x.assignee}`), w: wT.map((x) => `${x.nodeId}:${x.assignee}`), t: tT.map((x) => `${x.nodeId}:${x.assignee}`) })
  )

  const passed = results.filter((r) => r.ok).length
  console.log(`\nSUMMARY ${passed}/${results.length} passed | modelId=${modelId} | procKey=${PROC_KEY} | busKey=${BUS}`)
  if (passed !== results.length) process.exitCode = 1
} catch (e) {
  console.error('FATAL', e)
  process.exitCode = 1
} finally {
  try { ws.close() } catch { /* ignore */ }
}