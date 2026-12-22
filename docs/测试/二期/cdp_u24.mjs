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

const url1 = await evalJs(`location.pathname`);
check('登录成功进入 /home', url1 === '/home', url1);

await navigate(BASE + '/home');
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

// ---- 关键断言：超时 KPI 卡与 Top5 列表数量必须一致 ----
const kpi = await evalJs(`(() => {
  const card = document.querySelector('[data-stat="timeout"]');
  if (!card) return null;
  return {
    label: card.querySelector('.kpi-label') ? card.querySelector('.kpi-label').innerText.trim() : null,
    num: card.querySelector('.kpi-num') ? card.querySelector('.kpi-num').innerText.trim() : null
  };
})()`);
const listCount = await evalJs(`document.querySelectorAll('[data-todo-row]').length`);
console.log('KPI 超时卡 =', JSON.stringify(kpi), '| 列表行数 =', listCount);

check('超时 KPI 数值非 0', !!kpi && kpi.num !== '0', JSON.stringify(kpi));
check('超时 KPI 数值与列表条数一致',
  !!kpi && Number(kpi.num) === listCount, `kpi=${kpi && kpi.num} list=${listCount}`);

// 超时节点分布图的数量总和也应与之一致（同一批数据）
const nodeChart = await evalJs(`(() => {
  const cards = Array.from(document.querySelectorAll('.home-chart'));
  const target = cards.find((c) => {
    const t = c.querySelector('.chart-title-text');
    return t && t.innerText.includes('超时节点');
  });
  if (!target) return null;
  return { title: target.querySelector('.chart-title-text').innerText.trim(), hasCanvas: !!target.querySelector('canvas') };
})()`);
check('超时节点分布图已渲染', !!nodeChart && nodeChart.hasCanvas, JSON.stringify(nodeChart));

// 抓取接口原始返回，与页面显示对比
const api = await evalJs(`(async () => {
  const res = await fetch('/api/home/summary?scope=mine', { credentials: 'same-origin' });
  const j = await res.json();
  return {
    timeoutTotal: j.data ? j.data.counts.timeoutTotal : null,
    listLen: j.data ? j.data.timeoutTodos.length : null,
    nodeCounts: j.data ? j.data.charts.timeoutByNode.map((x) => x.count) : null
  };
})()`);
console.log('接口返回 =', JSON.stringify(api));
check('接口 timeoutTotal 与列表长度一致',
  !!api && api.timeoutTotal === api.listLen, JSON.stringify(api));

await screenshot('U-24-超时统计一致性.png');

const failed = results.filter((r) => !r.ok);
console.log(`\n==== ${results.length - failed.length}/${results.length} 通过 ====`);
if (failed.length) {
  failed.forEach((f) => console.log('FAILED: ' + f.name + ' | ' + f.detail));
  process.exitCode = 1;
}
ws.close();
