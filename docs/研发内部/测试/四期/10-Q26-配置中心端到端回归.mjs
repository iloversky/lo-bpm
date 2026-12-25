/**
 * 四期 Q-19~Q-26 独立 BPM 配置中心端到端回归（Headless Chrome CDP + 真实后端 :8889 + 前端 :5173）
 *
 * 覆盖：外部业务系统注册 → appKey/appSecret 换 Token → /auth/me → 配置中心保存/敏感脱敏/解析 →
 *       工作日历 ensure → 身份接口目录 → 统一待办/代理配置 → 前端「系统配置中心」7 Tab 渲染。
 *
 * 用法：node docs/测试/四期/10-Q26-配置中心端到端回归.mjs
 */
import fs from 'node:fs'

const BASE = 'http://localhost:5173'
const OUT_DIR = 'D:/workspace/lo-bpm/docs/测试/四期/'
const SHOTS = OUT_DIR + 'screenshots/'
fs.mkdirSync(SHOTS, { recursive: true })
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const results = []
function check(id, name, ok, detail = '') {
  results.push({ id, name, ok: !!ok, detail })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`)
}

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
if (!page) throw new Error('no page target')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej) })
let msgId = 0
const pending = new Map()
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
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
async function waitFor(expr, timeout = 25000, interval = 300) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v } catch { /* ignore */ }
    await sleep(interval)
  }
  return null
}
async function navigate(url) {
  await send('Page.navigate', { url })
  await sleep(1500)
}
async function screenshot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png' })
  fs.writeFileSync(SHOTS + name, Buffer.from(data, 'base64'))
  return name
}

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

await navigate(BASE + '/login')
await evalJs(`fetch('/login', {method:'POST', redirect:'manual', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'username=ADMIN&password=admin'}).then(r => r.type)`)
await sleep(1000)

const api = async (method, path, body, opts = {}) => {
  const bodyExpr = body !== undefined ? 'JSON.stringify(' + JSON.stringify(body) + ')' : 'undefined'
  const headExpr = opts.bearer ? `'Authorization': 'Bearer ' + ${JSON.stringify(opts.bearer)}` : ''
  const expr = `(async () => {
    const method = ${JSON.stringify(method)};
    const path = ${JSON.stringify(path)};
    if (!${!!opts.bearer} && method !== 'GET' && !${!!opts.skipCsrf}) { await fetch('/api/designer/dict', {credentials:'include'}); }
    const token = document.cookie.split(';').map(s => s.trim()).find(s => s.startsWith('XSRF-TOKEN='));
    const xsrf = token ? decodeURIComponent(token.slice('XSRF-TOKEN='.length)) : '';
    const headers = {'X-Requested-With':'XMLHttpRequest'};
    ${opts.bearer ? `headers['Authorization'] = 'Bearer ' + ${JSON.stringify(opts.bearer)};` : ''}
    if (${body !== undefined}) headers['Content-Type'] = 'application/json';
    if (!${!!opts.bearer} && ${!opts.skipCsrf} && xsrf) headers['X-XSRF-TOKEN'] = xsrf;
    const res = await fetch(path, {
      method, credentials: ${JSON.stringify(opts.credentials || 'include')}, headers,
      body: ${bodyExpr}
    });
    const text = await res.text();
    let json = null; try { json = JSON.parse(text) } catch {}
    return { status: res.status, text: text.slice(0, 600), json };
  })()`
  return evalJs(expr)
}

// Q26-01 管理端系统列表（Session）
const systems = await api('GET', '/api/admin/systems')
check('Q26-01', '管理员可查询业务系统列表', systems.status === 200 && systems.json?.code === 0,
  `count=${(systems.json?.data || []).length}`)

// Q26-02 注册业务系统（Q-19）
const ts = Date.now()
const systemCode = `Q26_E2E_${ts}`
const reg = await api('POST', '/api/admin/systems', {
  systemCode, systemName: `E2E 业务系统 ${ts}`, processCategory: 'E2E', contact: 'tester', status: 'ENABLED',
  allowedScopes: 'flow:read,flow:write', tokenTtlMinutes: 30, ipWhitelist: ''
})
const regData = reg.json?.data || {}
const appKey = regData.appKey || regData.account
const appSecret = regData.appSecret
check('Q26-02', '注册业务系统返回一次性凭证', reg.status === 200 && reg.json?.code === 0 && !!appKey && !!appSecret,
  `status=${reg.status} hasKey=${!!appKey} hasSecret=${!!appSecret}`)

// Q26-03 更新系统与轮换 AppSecret（无需 Session 之外凭据）
const upd = await api('PUT', `/api/admin/systems/${encodeURIComponent(systemCode)}`, {
  systemName: `E2E 业务系统 ${ts} 更新`, processCategory: 'E2E', contact: 'tester2', status: 'ENABLED',
  allowedScopes: 'flow:read,flow:write', tokenTtlMinutes: 30, ipWhitelist: ''
})
const rot = await api('POST', `/api/admin/systems/${encodeURIComponent(systemCode)}/app-secret/rotate`, {})
const newSecret = rot.json?.data?.appSecret
check('Q26-03', '更新系统与轮换 AppSecret 成功', upd.status === 200 && rot.status === 200 && !!newSecret,
  `update=${upd.status} rotate=${rot.status}`)

// Q26-04 换 Token（外部 appKey + appSecret，不带 Session）
const tokenRes = await api('POST', '/api/v1/auth/token', { appKey, appSecret: newSecret || appSecret }, { credentials: 'omit', skipCsrf: true })
const accessToken = tokenRes.json?.data?.accessToken
check('Q26-04', 'appKey + appSecret 换取短期 Bearer Token', tokenRes.status === 200 && !!accessToken,
  `status=${tokenRes.status} expiresIn=${tokenRes.json?.data?.expiresIn}`)

// Q26-05 携带 Token 查询主体信息
const me = await api('GET', '/api/v1/auth/me', undefined, { credentials: 'omit', bearer: accessToken })
check('Q26-05', 'Bearer Token 访问 /api/v1/auth/me 返回系统主体与 Scopes', me.status === 200 && me.json?.data?.systemCode === systemCode,
  `systemCode=${me.json?.data?.systemCode} scopes=${me.json?.data?.scopes}`)

// Q26-06 无 Token 访问外部接口 401
const noToken = await api('GET', '/api/v1/auth/me', undefined, { credentials: 'omit' })
check('Q26-06', '无 Token 访问外部接口返回 401', noToken.status === 401, `status=${noToken.status}`)

// Q26-07 配置中心保存与作用域解析（Q-20）
const cfgKey = `e2e.q26.greeting.${ts}`
const saveCfg = await api('POST', '/api/admin/config-center/items', {
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: cfgKey, value: 'hello-q26', valueType: 'STRING', enabled: true, description: 'Q26 E2E'
})
const resolveCfg = await api('GET', `/api/admin/config-center/resolve?key=${encodeURIComponent(cfgKey)}`)
check('Q26-07', '配置中心保存并按作用域解析生效值', saveCfg.status === 200 && resolveCfg.status === 200 &&
  JSON.stringify(resolveCfg.json?.data || {}).includes('hello-q26'),
  `save=${saveCfg.status} resolved=${resolveCfg.text.slice(0, 160)}`)

// Q26-08 敏感字段脱敏
const secretKey = `e2e.q26.secret.${ts}`
await api('POST', '/api/admin/config-center/items', {
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: secretKey, value: 'TopSecret#123', valueType: 'STRING', enabled: true, secret: true
})
const items = await api('GET', `/api/admin/config-center/items?configKey=${encodeURIComponent(secretKey)}`)
const rawItems = items.text || ''
check('Q26-08', '敏感配置项返回脱敏且不含明文', items.status === 200 && rawItems.includes('******') && !rawItems.includes('TopSecret#123'),
  `status=${items.status} masked=${rawItems.includes('******')}`)

// Q26-09 配置审计
const audit = await api('GET', `/api/admin/config-center/audit?configKey=${encodeURIComponent(cfgKey)}`)
check('Q26-09', '配置变更写入审计记录', audit.status === 200 && (audit.json?.data || []).length >= 1,
  `auditCount=${(audit.json?.data || []).length}`)

// Q26-10 工作日历 ensure（Q-22）
const cal = await api('POST', '/api/admin/timeout-config/default-calendar/ensure', {})
check('Q26-10', '默认工作日历 ensure 返回有效日历', cal.status === 200 && cal.json?.code === 0 && !!cal.json?.data,
  `status=${cal.status}`)

// Q26-11 身份接口目录（Q-24）
const catalog = await api('GET', '/api/admin/identity/interfaces/catalog')
check('Q26-11', '身份接口目录包含五类接口', catalog.status === 200 && (catalog.json?.data || []).length === 5,
  `count=${(catalog.json?.data || []).length}`)

// Q26-12 统一待办与代理配置读取（Q-23/Q-25）
const todoCfg = await api('GET', '/api/admin/todo-integration/config')
const agentCfg = await api('GET', '/api/admin/agent-config')
check('Q26-12', '统一待办配置与代理配置接口可用', todoCfg.status === 200 && agentCfg.status === 200,
  `todo=${todoCfg.status} agent=${agentCfg.status}`)

// Q26-13 通知模板列表（Q-21）
const templates = await api('GET', '/api/admin/notify-config/templates')
check('Q26-13', '待办通知模板列表可用', templates.status === 200 && templates.json?.code === 0,
  `count=${(templates.json?.data || []).length}`)

// Q26-14 前端系统配置中心页面 7 Tab 渲染
await navigate(BASE + '/system-config')
const rendered = await waitFor(`document.body.innerText.includes('系统配置中心') && document.body.innerText.includes('统一待办')`)
const bodyText = await evalJs(`document.body.innerText`)
const tabs = ['业务系统与凭证', '配置中心', '待办通知', '超时与工作日历', '统一待办', '外部人员接口', '代理配置']
const missing = tabs.filter((t) => !bodyText.includes(t))
check('Q26-14', '前端「系统配置中心」页面加载并展示 7 个配置 Tab', !!rendered && missing.length === 0,
  missing.length ? `missing=${missing.join(',')}` : 'all tabs visible')
const shot = await screenshot('10-q26-system-config.png')
check('Q26-15', '前端系统配置中心截图归档', fs.existsSync(SHOTS + shot), shot)

ws.close()
fs.writeFileSync(OUT_DIR + 'q26-results.json', JSON.stringify({ time: new Date().toISOString(), total: results.length, passed: results.filter((r) => r.ok).length, results }, null, 2))
const passed = results.filter((r) => r.ok).length
console.log(`\nSUMMARY: ${passed}/${results.length} PASS`)
process.exit(passed === results.length ? 0 : 1)