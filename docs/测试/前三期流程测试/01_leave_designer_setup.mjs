/**
 * 前三期全流程测试 · 第 1 步：新建「常用请假流程」并在新版设计器中配置
 *   - 结构：Start → 填写请假单 → 主管审批 → 排他网关（请假天数 >= 3 天）→ 人事审批 → 并行网关（部门交接 + 行政备案）→ 并行汇合 → 归档确认 → End
 *   - 本脚本通过新版设计器属性面板配置：主管审批（BPM:leaderUser + 到期 P1D + 知会 USER LISI / STARTER）、
 *     人事审批（BPM:hrUser + 知会 SUBMITTER / VAR ccVarUser），保存 → 刷新回显 → 部署 → 全屏验证。
 *   - 输出状态：D:/workspace/lo-bpm/docs/测试/前三期流程测试/leave_state.json
 *
 * 前置：前端 :5173、后端 :8889、Headless Chrome CDP :9222、账号 ADMIN/admin。
 * 用法：node docs/测试/前三期流程测试/01_leave_designer_setup.mjs
 */
import fs from 'node:fs'
import path from 'node:path'

const BASE = 'http://localhost:5173'
const API = 'http://127.0.0.1:8889'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/前三期流程测试/'
const SHOTS = OUT_DIR + 'screenshots/'
const STATE_FILE = OUT_DIR + 'leave_state.json'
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
    body: `username=${encodeURIComponent(username)}&password=${encodeURIComponent(password)}`
  })
  const m = /JSESSIONID=([^;]+)/.exec((res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie') || '']).join(';'))
  if (res.status !== 302 || !m) throw new Error(`login failed: ${username} status=${res.status}`)
  return m[1]
}
async function apiJson(cookie, method, p, body, contentType = 'application/json') {
  const headers = { Cookie: `JSESSIONID=${cookie}`, 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined && body !== null) headers['Content-Type'] = contentType
  const res = await fetch(API + p, {
    method,
    headers,
    body: body === undefined || body === null ? undefined : contentType === 'application/json' ? JSON.stringify(body) : body
  })
  const text = await res.text()
  try {
    return JSON.parse(text)
  } catch {
    return { raw: text }
  }
}

/* ==================== 1. API 新建模型 + 保存基础 XML（结构/条件/表达式/到期，不含待 UI 配置的规则与知会） ==================== */

const admin = await login('ADMIN')
check('SETUP-01', 'ADMIN 登录成功', true)

const stamp = Date.now()
const MODEL_NAME = '常用请假流程'
const PROC_KEY = 'LeaveFlow'
const MODEL_DESC = '前三期全流程测试：分支、并行、知会与动态参与者'
const existing = await apiJson(admin, 'GET', '/api/models?pageNum=1&pageSize=50&modelName=' + encodeURIComponent(MODEL_NAME))
const existingModel = (existing.data && existing.data.list ? existing.data.list : []).find((m) => m.modelName === MODEL_NAME)

let modelId
if (existingModel) {
  if (String(existingModel.depStatus) === '1') {
    console.error(`已存在同名且已部署的模型「${MODEL_NAME}」(modelId=${existingModel.modelId})，为避免重复请先处理该模型后再运行。`)
    process.exit(2)
  }
  modelId = Number(existingModel.modelId)
  check('SETUP-02', '复用未部署的同名模型「常用请假流程」', Number.isInteger(modelId), `modelId=${modelId}`)
} else {
  const created = await apiJson(admin, 'POST', '/api/designer/models', {
    name: MODEL_NAME,
    description: MODEL_DESC,
    systemId: 4
  })
  modelId = created.data
  check('SETUP-02', '新建新版模型「常用请假流程」', created.code === 0 && Number.isInteger(modelId), `modelId=${modelId}`)
  if (!Number.isInteger(modelId)) {
    console.error(JSON.stringify(created))
    process.exit(1)
  }
}

const pid = `process_${modelId}`
const xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:activiti="http://activiti.org/bpmn" xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" xmlns:omgdc="http://www.omg.org/spec/DD/20100524/DC" xmlns:omgdi="http://www.omg.org/spec/DD/20100524/DI" targetNamespace="http://www.activiti.org/processdef">
  <process id="${PROC_KEY}" name="${MODEL_NAME}" isExecutable="true">
    <startEvent id="Start" name="开始" />
    <userTask id="Submit" name="填写请假单" />
    <userTask id="Leader" name="主管审批" activiti:assignee="\${leaderUser}" />
    <exclusiveGateway id="BranchGateway" name="请假天数≥3天?" default="FlowToMerge" />
    <userTask id="HrApprove" name="人事审批" activiti:assignee="\${hrUser}" activiti:dueDate="P1D" />
    <exclusiveGateway id="MergeGateway" name="分支汇合" />
    <parallelGateway id="Fork" name="并行处理" />
    <userTask id="Handover" name="部门交接" activiti:assignee="\${handoverUser}" activiti:formKey="BPM:handoverUser" activiti:dueDate="P1D" />
    <userTask id="Archive" name="行政备案" activiti:assignee="\${archiveUser}" activiti:formKey="BPM:archiveUser" activiti:dueDate="P2D" />
    <parallelGateway id="Join" name="并行汇合" />
    <userTask id="Confirm" name="归档确认" activiti:assignee="\${leaderUser}" activiti:formKey="Node:Leader" activiti:dueDate="P1D" />
    <endEvent id="End" name="结束" />
    <sequenceFlow id="FlowStartToSubmit" sourceRef="Start" targetRef="Submit" />
    <sequenceFlow id="FlowSubmitToLeader" sourceRef="Submit" targetRef="Leader" />
    <sequenceFlow id="FlowLeaderToBranch" sourceRef="Leader" targetRef="BranchGateway" />
    <sequenceFlow id="FlowToHr" name="≥3天" sourceRef="BranchGateway" targetRef="HrApprove">
      <conditionExpression xsi:type="tFormalExpression"><![CDATA[\${leaveDays >= 3}]]></conditionExpression>
    </sequenceFlow>
    <sequenceFlow id="FlowHrToMerge" sourceRef="HrApprove" targetRef="MergeGateway" />
    <sequenceFlow id="FlowToMerge" name="少于3天" sourceRef="BranchGateway" targetRef="MergeGateway" />
    <sequenceFlow id="FlowMergeToFork" sourceRef="MergeGateway" targetRef="Fork" />
    <sequenceFlow id="FlowForkToHandover" sourceRef="Fork" targetRef="Handover" />
    <sequenceFlow id="FlowForkToArchive" sourceRef="Fork" targetRef="Archive" />
    <sequenceFlow id="FlowHandoverToJoin" sourceRef="Handover" targetRef="Join" />
    <sequenceFlow id="FlowArchiveToJoin" sourceRef="Archive" targetRef="Join" />
    <sequenceFlow id="FlowJoinToConfirm" sourceRef="Join" targetRef="Confirm" />
    <sequenceFlow id="FlowConfirmToEnd" sourceRef="Confirm" targetRef="End" />
  </process>
  <bpmndi:BPMNDiagram id="D_${pid}">
    <bpmndi:BPMNPlane bpmnElement="${PROC_KEY}" id="P_${pid}">
      <bpmndi:BPMNShape bpmnElement="Start" id="S_Start"><omgdc:Bounds x="50" y="222" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Submit" id="S_Submit"><omgdc:Bounds x="115" y="200" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Leader" id="S_Leader"><omgdc:Bounds x="250" y="200" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="BranchGateway" id="S_Branch" isMarkerVisible="true"><omgdc:Bounds x="385" y="215" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="HrApprove" id="S_Hr"><omgdc:Bounds x="465" y="80" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="MergeGateway" id="S_Merge"><omgdc:Bounds x="590" y="215" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Fork" id="S_Fork"><omgdc:Bounds x="680" y="215" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Handover" id="S_Handover"><omgdc:Bounds x="770" y="80" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Archive" id="S_Archive"><omgdc:Bounds x="770" y="320" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Join" id="S_Join"><omgdc:Bounds x="910" y="215" width="50" height="50" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="Confirm" id="S_Confirm"><omgdc:Bounds x="1000" y="200" width="100" height="80" /></bpmndi:BPMNShape>
      <bpmndi:BPMNShape bpmnElement="End" id="S_End"><omgdc:Bounds x="1150" y="222" width="36" height="36" /></bpmndi:BPMNShape>
      <bpmndi:BPMNEdge bpmnElement="FlowStartToSubmit" id="E1"><omgdi:waypoint x="86" y="240" /><omgdi:waypoint x="115" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowSubmitToLeader" id="E2"><omgdi:waypoint x="215" y="240" /><omgdi:waypoint x="250" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowLeaderToBranch" id="E3"><omgdi:waypoint x="350" y="240" /><omgdi:waypoint x="385" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowToHr" id="E4"><omgdi:waypoint x="410" y="240" /><omgdi:waypoint x="410" y="120" /><omgdi:waypoint x="465" y="120" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowHrToMerge" id="E5"><omgdi:waypoint x="565" y="120" /><omgdi:waypoint x="615" y="120" /><omgdi:waypoint x="615" y="215" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowToMerge" id="E6"><omgdi:waypoint x="435" y="240" /><omgdi:waypoint x="590" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowMergeToFork" id="E7"><omgdi:waypoint x="640" y="240" /><omgdi:waypoint x="680" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowForkToHandover" id="E8"><omgdi:waypoint x="705" y="215" /><omgdi:waypoint x="705" y="120" /><omgdi:waypoint x="770" y="120" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowForkToArchive" id="E9"><omgdi:waypoint x="705" y="265" /><omgdi:waypoint x="705" y="360" /><omgdi:waypoint x="770" y="360" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowHandoverToJoin" id="E10"><omgdi:waypoint x="870" y="120" /><omgdi:waypoint x="935" y="120" /><omgdi:waypoint x="935" y="215" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowArchiveToJoin" id="E11"><omgdi:waypoint x="870" y="360" /><omgdi:waypoint x="935" y="360" /><omgdi:waypoint x="935" y="265" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowJoinToConfirm" id="E12"><omgdi:waypoint x="960" y="240" /><omgdi:waypoint x="1000" y="240" /></bpmndi:BPMNEdge>
      <bpmndi:BPMNEdge bpmnElement="FlowConfirmToEnd" id="E13"><omgdi:waypoint x="1100" y="240" /><omgdi:waypoint x="1150" y="240" /></bpmndi:BPMNEdge>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</definitions>`

const saved = await apiJson(admin, 'PUT', `/api/designer/models/${modelId}/xml`, { name: MODEL_NAME, description: MODEL_DESC, xml })
check('SETUP-03', '保存请假流程基础 XML（分支/并行/条件/表达式/到期）', saved.code === 0, `code=${saved.code} message=${saved.message || ''}`)
if (saved.code !== 0) {
  console.error(JSON.stringify(saved).slice(0, 500))
  process.exit(1)
}

/* ==================== 2. 浏览器新版设计器：属性面板配置（D-12/D-17/D-28）→ 保存 → 回显 → 部署 → 全屏 ==================== */

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
if (!page) throw new Error('no CDP page target')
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
function send(method, params = {}, timeout = 12000) {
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
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(SHOTS + name, Buffer.from(data, 'base64'))
  } catch {
    // ignore
  }
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(350)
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
check('UI-01', '浏览器 ADMIN 登录', loggedIn)

await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
const loaded = await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 12 && !!document.querySelector('.designer-toolbox__item[data-toolbox-item="user-task"]')`, 25000)
await sleep(1000)
const shapeCount = await evalJs(`document.querySelectorAll('.bpmn-canvas .djs-shape').length`)
check('UI-02', '新版设计器加载请假流程图（12 个图形）与中文工具箱', !!loaded && shapeCount >= 12, `shapeCount=${shapeCount}`)
await screenshot('01-设计器-请假流程初始.png')

const PAGE_HELPERS = `(() => {
  window.__lf = {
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
await evalJs(PAGE_HELPERS)

async function selectOption(triggerExpr, optionText) {
  const clicked = await evalJs(`(() => { const el = ${triggerExpr}; if (!el) return false; el.click(); return true; })()`)
  if (!clicked) return false
  await sleep(350)
  const picked = await evalJs(`(() => {
    const opts = Array.from(document.querySelectorAll('.n-base-select-option')).filter(o => o.getClientRects().length > 0);
    const target = opts.find(o => (o.innerText || '').trim().includes(${JSON.stringify(optionText)}));
    if (!target) return false;
    target.click();
    return true;
  })()`)
  await sleep(500)
  return picked
}
async function selectShape(elementId) {
  const rect = await evalJs(`(() => {
    const el = document.querySelector('[data-element-id="${elementId}"]') || document.querySelector('.djs-shape[data-element-id="${elementId}"]');
    if (!el) return null;
    const r = el.getBoundingClientRect();
    return { x: r.left + r.width / 2, y: r.top + r.height / 2, w: r.width, h: r.height };
  })()`)
  if (!rect) return false
  await clickAt(rect.x, rect.y)
  await sleep(400)
  return true
}
async function waitTaskSelected(name) {
  return waitFor(`(() => {
    const title = document.querySelector('.prop-group-title')?.innerText || '';
    const sec = Array.from(document.querySelectorAll('.prop-section')).find(s => (s.querySelector('.prop-section__header')?.innerText || '').includes('通用'));
    const input = sec ? Array.from(sec.querySelectorAll('input')).find(el => (el.getAttribute('placeholder') || '').includes('节点名称')) : null;
    return title.includes('UserTask') && input && input.value === ${JSON.stringify(name)} ? true : false;
  })()`, 8000)
}

/* ---------- 2.1 主管审批：分配 formKey BPM:leaderUser / 到期 P1D / 知会 USER LISI + STARTER ---------- */
await selectShape('Leader')
const leaderSelected = await waitTaskSelected('主管审批')
check('UI-03', '选中「主管审批」并展示 UserTask 属性面板', !!leaderSelected)
await evalJs(`window.__lf.expand('分配')`)
await evalJs(`window.__lf.expand('到期日期')`)
await evalJs(`window.__lf.expand('知会设置')`)
await sleep(250)

const leaderRulePicked = await selectOption(`window.__lf.section('分配').querySelector('.n-base-selection')`, '流程变量（BPM）')
const leaderVarInput = await evalJs(`window.__lf.setInput('分配', '如 nextUser', 'leaderUser')`)
await sleep(250)
const leaderRuleHint = await evalJs(`(window.__lf.section('分配')?.innerText || '').includes('BPM:leaderUser')`)
const leaderDue = await evalJs(`window.__lf.setInput('到期日期', 'P1D', 'P1D')`)
await sleep(200)

const leaderCcAdd1 = await evalJs(`(() => { const sec = window.__lf.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) { btn.click(); return true; } return false; })()`)
await sleep(300)
const leaderCcUser = await evalJs(`window.__lf.setInput('知会设置', '登录名，多人用英文逗号分隔', 'LISI')`)
await sleep(200)
const leaderCcAdd2 = await evalJs(`(() => { const sec = window.__lf.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) { btn.click(); return true; } return false; })()`)
await sleep(300)
const leaderCcStarter = await selectOption(`window.__lf.section('知会设置').querySelectorAll('.n-base-selection')[1]`, '流程发起人')
await sleep(300)
const leaderCcErrors = await evalJs(`Array.from(window.__lf.section('知会设置')?.querySelectorAll('.prop-error') || []).map(e => e.innerText.trim()).filter(Boolean)`)
check(
  'UI-04',
  '主管审批：动态参与者 BPM:leaderUser + 到期 P1D + 知会 USER LISI / STARTER',
  leaderRulePicked && leaderVarInput === 'ok' && leaderRuleHint && leaderDue === 'ok' && leaderCcAdd1 && leaderCcUser === 'ok' && leaderCcAdd2 && leaderCcStarter && leaderCcErrors.length === 0,
  JSON.stringify({ leaderRulePicked, leaderVarInput, leaderRuleHint, leaderDue, leaderCcAdd1, leaderCcUser, leaderCcAdd2, leaderCcStarter, leaderCcErrors })
)
await screenshot('02-设计器-主管审批动态参与者与知会.png')

/* ---------- 2.2 人事审批：分配 formKey BPM:hrUser / 知会 SUBMITTER + VAR ccVarUser ---------- */
await selectShape('HrApprove')
const hrSelected = await waitTaskSelected('人事审批')
check('UI-05', '选中「人事审批」并展示 UserTask 属性面板', !!hrSelected)
await evalJs(`window.__lf.expand('分配')`)
await evalJs(`window.__lf.expand('知会设置')`)
await sleep(250)

const hrRulePicked = await selectOption(`window.__lf.section('分配').querySelector('.n-base-selection')`, '流程变量（BPM）')
const hrVarInput = await evalJs(`window.__lf.setInput('分配', '如 nextUser', 'hrUser')`)
await sleep(250)
const hrRuleHint = await evalJs(`(window.__lf.section('分配')?.innerText || '').includes('BPM:hrUser')`)

const hrCcAdd1 = await evalJs(`(() => { const sec = window.__lf.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) { btn.click(); return true; } return false; })()`)
await sleep(300)
const hrCcSubmitter = await selectOption(`window.__lf.section('知会设置').querySelectorAll('.n-base-selection')[0]`, '提交人')
await sleep(300)
const hrCcAdd2 = await evalJs(`(() => { const sec = window.__lf.section('知会设置'); const btn = Array.from(sec.querySelectorAll('button')).find(b => (b.innerText||'').includes('添加知会对象')); if (btn) { btn.click(); return true; } return false; })()`)
await sleep(300)
const hrCcVarType = await selectOption(`window.__lf.section('知会设置').querySelectorAll('.n-base-selection')[1]`, '流程变量')
await sleep(300)
const hrCcVarInput = await evalJs(`window.__lf.setInput('知会设置', '流程变量名，如 approver', 'ccVarUser')`)
await sleep(300)
const hrCcErrors = await evalJs(`Array.from(window.__lf.section('知会设置')?.querySelectorAll('.prop-error') || []).map(e => e.innerText.trim()).filter(Boolean)`)
check(
  'UI-06',
  '人事审批：动态参与者 BPM:hrUser + 知会 SUBMITTER / VAR ccVarUser',
  hrRulePicked && hrVarInput === 'ok' && hrRuleHint && hrCcAdd1 && hrCcSubmitter && hrCcAdd2 && hrCcVarType && hrCcVarInput === 'ok' && hrCcErrors.length === 0,
  JSON.stringify({ hrRulePicked, hrVarInput, hrRuleHint, hrCcAdd1, hrCcSubmitter, hrCcAdd2, hrCcVarType, hrCcVarInput, hrCcErrors })
)
await screenshot('03-设计器-人事审批动态参与者与知会.png')

/* ---------- 2.3 保存（工具栏）并校验 XML ---------- */
const saveClicked = await evalJs(`(() => { const btn = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText||'').trim() === '保存'); if (!btn || btn.disabled) return false; btn.click(); return true; })()`)
const savedOk = await waitFor(`!Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '未保存')`, 15000)
await sleep(800)
const xmlRes = await apiJson(admin, 'GET', `/api/designer/models/${modelId}/xml`)
const savedXml = xmlRes.data ? xmlRes.data.xml : ''
const xmlChecks = {
  leaderFormKey: /<userTask[^>]*id="Leader"[^>]*activiti:formKey="BPM:leaderUser"/.test(savedXml),
  leaderDue: /<userTask[^>]*id="Leader"[^>]*activiti:dueDate="P1D"/.test(savedXml),
  leaderCcUser: savedXml.includes('activiti:ccConfig ccType="USER" ccValue="LISI"'),
  leaderCcStarter: savedXml.includes('activiti:ccConfig ccType="STARTER" ccValue=""'),
  hrFormKey: /<userTask[^>]*id="HrApprove"[^>]*activiti:formKey="BPM:hrUser"/.test(savedXml),
  hrCcSubmitter: savedXml.includes('activiti:ccConfig ccType="SUBMITTER" ccValue=""'),
  hrCcVar: savedXml.includes('activiti:ccConfig ccType="VAR" ccValue="ccVarUser"'),
  branchConditions: (savedXml.includes('leaveDays &gt;= 3') || savedXml.includes('leaveDays >= 3')) && /<exclusiveGateway[^>]*default="FlowToMerge"/.test(savedXml) && !/<sequenceFlow[^>]*id="FlowToMerge"[^>]*>[\s\S]*?<conditionExpression/.test(savedXml),
  mergeGateway: savedXml.includes('id="MergeGateway"') && savedXml.includes('FlowMergeToFork'),
  parallelGateway: (savedXml.match(/<parallelGateway/g) || []).length >= 2,
  dynamicAssignees: savedXml.includes('\${leaderUser}') && savedXml.includes('\${hrUser}') && savedXml.includes('\${handoverUser}') && savedXml.includes('\${archiveUser}'),
  nodeRule: savedXml.includes('activiti:formKey="Node:Leader"')
}
check('UI-07', '工具栏保存成功并写入 XML（formKey/ccConfig/到期/条件/并行网关/动态表达式）', saveClicked && !!savedOk && Object.values(xmlChecks).every(Boolean), JSON.stringify(xmlChecks))
await screenshot('04-设计器-保存后.png')

/* ---------- 2.4 刷新回显（D-12/D-17/D-28） ---------- */
await navigate(`${BASE}/designer-v2?mode=edit&modelId=${modelId}`)
await waitFor(`document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 12`, 20000)
await sleep(800)
await selectShape('Leader')
await waitTaskSelected('主管审批')
await evalJs(PAGE_HELPERS)
await evalJs(`window.__lf.expand('分配')`)
await evalJs(`window.__lf.expand('到期日期')`)
await evalJs(`window.__lf.expand('知会设置')`)
await sleep(350)
const echoLeader = await evalJs(`(() => {
  const assign = window.__lf.section('分配');
  const text = assign?.innerText || '';
  const due = (window.__lf.section('到期日期')?.querySelector('input[placeholder*="P1D"]')?.value) || '';
  const ccRows = window.__lf.section('知会设置')?.querySelectorAll('.prop-item').length || 0;
  const ccFirst = (window.__lf.section('知会设置')?.querySelectorAll('.prop-item input')[0]?.value) || '';
  return { hasRule: text.includes('BPM:leaderUser'), hasStarter: text.includes('BPM:leaderUser'), due, ccRows, ccFirst };
})()`)
check('UI-08', '刷新回显主管审批：BPM:leaderUser / P1D / 知会 2 行（LISI + STARTER）', echoLeader.hasRule && echoLeader.due === 'P1D' && echoLeader.ccRows === 2 && echoLeader.ccFirst === 'LISI', JSON.stringify(echoLeader))
await screenshot('05-设计器-刷新回显.png')

/* ---------- 2.5 部署（工具栏）并校验接口 ---------- */
const deployClicked = await evalJs(`(() => { const btn = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).find(b => (b.innerText||'').trim() === '部署'); if (!btn || btn.disabled) return false; btn.click(); return true; })()`)
const deployedTag = await waitFor(`Array.from(document.querySelectorAll('.n-tag')).some(t => t.innerText.trim() === '已部署')`, 20000)
await sleep(600)
const modelsRes = await apiJson(admin, 'GET', '/api/models?pageNum=1&pageSize=50&modelName=' + encodeURIComponent(MODEL_NAME))
const modelRow = (modelsRes.data && modelsRes.data.list ? modelsRes.data.list : []).find((m) => String(m.modelId) === String(modelId))
const defsRes = await apiJson(admin, 'GET', '/api/process-defs')
const defRow = (defsRes.data || []).find((d) => d.key === PROC_KEY)
check(
  'UI-09',
  '新版设计器工具栏部署成功，模型列表与流程定义可见',
  deployClicked && !!deployedTag && modelRow && modelRow.category === 'bpmn2' && String(modelRow.depStatus) === '1' && !!defRow,
  JSON.stringify({ deployClicked, deployedTag: !!deployedTag, modelRow: modelRow ? { modelId: modelRow.modelId, category: modelRow.category, depStatus: modelRow.depStatus } : null, defRow })
)
await screenshot('06-设计器-已部署.png')

/* ---------- 2.6 全屏进入 / 退出 ---------- */
const fsClicked = await evalJs(`(() => { const btn = document.querySelector('[data-fullscreen-toggle]'); if (!btn) return false; btn.click(); return true; })()`)
const fsOn = await waitFor(`!!document.querySelector('.designer-v2--fullscreen')`, 4000)
await sleep(500)
const fsState = await evalJs(`(() => { const root = document.querySelector('.designer-v2'); const r = root.getBoundingClientRect(); return { cls: root.className, w: Math.round(r.width), h: Math.round(r.height), btn: document.querySelector('[data-fullscreen-toggle]')?.innerText.trim() || '' }; })()`)
await screenshot('07-设计器-全屏模式.png')
const fsExitClicked = await evalJs(`(() => { const btn = document.querySelector('[data-fullscreen-toggle]'); if (!btn) return false; btn.click(); return true; })()`)
const fsOff = await waitFor(`!document.querySelector('.designer-v2--fullscreen')`, 4000)
check('UI-10', '新版设计器全屏进入（铺满视口）与退出（Esc/按钮）', fsClicked && !!fsOn && fsState.w === 1680 && fsState.h === 1080 && fsState.btn.includes('退出全屏') && fsExitClicked && !!fsOff, JSON.stringify({ fsState, fsOff: !!fsOff }))

const state = {
  ts: stamp,
  modelId,
  modelName: MODEL_NAME,
  procKey: PROC_KEY,
  description: MODEL_DESC,
  deploymentId: deployedTag ? (await apiJson(admin, 'GET', `/api/designer/models/${modelId}/xml`)).data?.deployed : true,
  defId: defRow ? defRow.defId : null
}
fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2))

console.log('--- PAGE ERRORS ---')
console.log(pageErrors.length ? pageErrors.join('\n') : '(none)')
console.log('STATE=' + JSON.stringify(state))
const failed = results.filter((r) => !r.ok)
console.log(`SUMMARY total=${results.length} pass=${results.length - failed.length} fail=${failed.length}`)
ws.close()
process.exit(failed.length ? 1 : 0)