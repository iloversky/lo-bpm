import fs from 'node:fs';

const OUT_DIR = 'D:/workspace/lo-activiti5/docs/测试/二期/screenshots/';
const BASE = 'http://localhost:5173';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
function check(name, ok, detail = '') {
  results.push({ name, ok: !!ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`);
}

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json();
const page = targets.find((t) => t.type === 'page');
if (!page) throw new Error('no page target');
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => {
  ws.addEventListener('open', res);
  ws.addEventListener('error', rej);
});
let msgId = 0;
const pending = new Map();
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data);
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id);
    pending.delete(msg.id);
    if (msg.error) reject(new Error(JSON.stringify(msg.error)));
    else resolve(msg.result);
  }
});
function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++msgId;
    pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
  });
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 400));
  return r.result.value;
}
async function waitFor(expr, timeout = 15000, interval = 250) {
  const start = Date.now();
  while (Date.now() - start < timeout) {
    try {
      const v = await evalJs(expr);
      if (v) return v;
    } catch {
      // ignore
    }
    await sleep(interval);
  }
  return null;
}
async function navigate(url) {
  await send('Page.navigate', { url });
  await sleep(900);
}
async function screenshot(name) {
  try {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
    const p = OUT_DIR + name;
    fs.writeFileSync(p, Buffer.from(data, 'base64'));
    return p;
  } catch (e) {
    return 'screenshot failed: ' + e.message;
  }
}

/** 抓页面全部 KPI 卡 + 列表条数 + 节点图数值 */
async function probe(label) {
  const dom = await evalJs(`(() => {
    const kpis = {};
    document.querySelectorAll('[data-stat]').forEach((el) => {
      const k = el.getAttribute('data-stat');
      const n = el.querySelector('.kpi-num');
      kpis[k] = n ? n.innerText.trim() : null;
    });
    return {
      kpis,
      listLen: document.querySelectorAll('[data-todo-row]').length,
      role: (document.querySelector('[data-role="role-name"]') || {}).innerText || null,
      switchDisabled: !!document.querySelector('.n-switch--disabled, .n-switch.n-switch--disabled'),
      hint: (document.querySelector('.timeout-hint') || {}).innerText || null
    };
  })()`);
  const api = await evalJs(`(async () => {
    const res = await fetch('/api/home/summary?scope=mine', { credentials: 'same-origin' });
    const j = await res.json();
    const d = j.data;
    if (!d) return { error: j.message || 'no data' };
    return {
      total: d.counts.timeoutTotal,
      listLen: d.timeoutTodos.length,
      nodeSum: d.charts.timeoutByNode.reduce((a, b) => a + b.count, 0),
      nodeDetail: d.charts.timeoutByNode.map((x) => x.name + '=' + x.count)
    };
  })()`);
  console.log(`[${label}] DOM=${JSON.stringify(dom)}`);
  console.log(`[${label}] API=${JSON.stringify(api)}`);
  return { dom, api };
}

await send('Page.enable');
await send('Runtime.enable');
await send('Network.enable');
await send('Emulation.setDeviceMetricsOverride', {
  width: 1680,
  height: 1050,
  deviceScaleFactor: 1,
  mobile: false
});

// ---- 清理持久化偏好，走干净状态 ----
await navigate(BASE + '/login');
await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000);
await evalJs(`(() => { try { localStorage.removeItem('activiti.home.scope'); } catch (e) {} return true; })()`);

// ---- 登录 LISI（非管理员） ----
await evalJs(`(() => {
  const setV = (el, v) => {
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    setter.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const u = document.querySelector('input[placeholder="请输入用户名"]');
  const p = document.querySelector('input[placeholder="请输入密码"]');
  if (u) setV(u, 'LISI');
  if (p) setV(p, 'admin');
  return !!(u && p);
})()`);
await sleep(300);
await evalJs(`(() => {
  const btns = Array.from(document.querySelectorAll('button'));
  const b = btns.find((x) => /登\\s*录/.test(x.innerText || ''));
  if (b) { b.click(); return true; }
  return false;
})()`);
await sleep(3000);
const urlL = await evalJs(`location.pathname`);
check('LISI 登录进入 /home', urlL === '/home', urlL);

await navigate(BASE + '/home');
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

const lisi = await probe('LISI/mine');
check('LISI：角色为普通用户', lisi.dom.role === '普通用户', String(lisi.dom.role));
check('LISI：超时 KPI 与列表条数一致',
  lisi.dom.kpis.timeout === String(lisi.dom.listLen), `kpi=${lisi.dom.kpis.timeout} list=${lisi.dom.listLen}`);
check('LISI：节点图加总 = KPI',
  lisi.api.nodeSum === lisi.api.total, `nodeSum=${lisi.api.nodeSum} total=${lisi.api.total}`);

await screenshot('U-24-LISI非管理员视图.png');

const failed = results.filter((r) => !r.ok);
console.log(`\n==== ${results.length - failed.length}/${results.length} 通过 ====`);
if (failed.length) {
  failed.forEach((f) => console.log('FAILED: ' + f.name + ' | ' + f.detail));
  process.exitCode = 1;
}
ws.close();
