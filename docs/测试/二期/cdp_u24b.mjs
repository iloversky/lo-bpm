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

/** 抓页面上的超时 KPI / 列表条数 / 节点图数值 */
async function probe(label) {
  const dom = await evalJs(`(() => {
    const kpi = document.querySelector('[data-stat="timeout"] .kpi-num');
    const rows = document.querySelectorAll('[data-todo-row]');
    const cards = Array.from(document.querySelectorAll('.home-chart'));
    const nodeChart = cards.find((c) => {
      const t = c.querySelector('.chart-title-text');
      return t && t.innerText.includes('超时节点');
    });
    return {
      kpi: kpi ? kpi.innerText.trim() : null,
      listLen: rows.length,
      nodeChartPresent: !!nodeChart,
      nodeCanvas: nodeChart ? !!nodeChart.querySelector('canvas') : false
    };
  })()`);
  const api = await evalJs(`(async () => {
    const res = await fetch('/api/home/summary?scope=mine', { credentials: 'same-origin' });
    const j = await res.json();
    const d = j.data;
    return {
      total: d ? d.counts.timeoutTotal : null,
      listLen: d ? d.timeoutTodos.length : null,
      nodeSum: d ? d.charts.timeoutByNode.reduce((a, b) => a + b.count, 0) : null
    };
  })()`);
  console.log(`[${label}] DOM=${JSON.stringify(dom)} API=${JSON.stringify(api)}`);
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

// ---- 登录 ----
await navigate(BASE + '/login');
const loginReady = await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000);
check('登录页渲染', !!loginReady);

await evalJs(`(() => {
  const setV = (el, v) => {
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    setter.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const u = document.querySelector('input[placeholder="请输入用户名"]');
  const p = document.querySelector('input[placeholder="请输入密码"]');
  if (u) setV(u, 'ADMIN');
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
check('登录成功进入 /home', (await evalJs(`location.pathname`)) === '/home');

await navigate(BASE + '/home');
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

// ---- 我的范围 ----
const mine = await probe('scope=mine');
check('mine：KPI 数值 = 列表条数', mine.dom.kpi === String(mine.dom.listLen),
  `kpi=${mine.dom.kpi} list=${mine.dom.listLen}`);
check('mine：节点图数值总和 = KPI 数值',
  mine.api.nodeSum === mine.api.total, `nodeSum=${mine.api.nodeSum} total=${mine.api.total}`);

// ---- 切到全局 ----
await evalJs(`(() => { const sw = document.querySelector('.n-switch'); if (sw) { sw.click(); return true; } return false; })()`);
await sleep(3000);
const all = await probe('scope=all');
check('all：KPI 数值 = 列表条数', all.dom.kpi === String(all.dom.listLen),
  `kpi=${all.dom.kpi} list=${all.dom.listLen}`);
check('all：节点图数值总和 = 列表条数', all.api.nodeSum === all.api.listLen,
  `nodeSum=${all.api.nodeSum} list=${all.api.listLen}`);
check('all：KPI 数值 ≥ 列表条数（Top5 截断）',
  Number(all.dom.kpi) >= all.dom.listLen, `kpi=${all.dom.kpi} list=${all.dom.listLen}`);

await screenshot('U-24-全局视图超时统计.png');

const failed = results.filter((r) => !r.ok);
console.log(`\n==== ${results.length - failed.length}/${results.length} 通过 ====`);
if (failed.length) {
  failed.forEach((f) => console.log('FAILED: ' + f.name + ' | ' + f.detail));
  process.exitCode = 1;
}
ws.close();
