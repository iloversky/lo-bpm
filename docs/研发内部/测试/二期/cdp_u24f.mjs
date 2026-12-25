/**
 * U-24 浏览器实测：超时统计 / 节点分布 / Top5 列表三者口径一致性。
 *
 * 前置：后端 8889（最新构建）+ 前端 5173 + Chrome 调试端口 9222。
 * 用法：node docs/测试/二期/cdp_u24f.mjs
 */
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
check('登录成功进入 /home', (await evalJs(`location.pathname`)) === '/home');

// ---- 首屏（本人范围）----
await navigate(BASE + '/home');
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

const snapshot = async (scope) => evalJs(`(async () => {
  const kpiCard = document.querySelector('[data-stat="timeout"]');
  const kpi = kpiCard ? kpiCard.querySelector('.kpi-num').innerText.trim() : null;
  const badge = document.querySelector('[data-timeout-total]');
  const badgeText = badge ? badge.innerText.trim() : null;
  const badgeTip = badge ? badge.getAttribute('title') : null;
  const listLen = document.querySelectorAll('[data-todo-row]').length;
  const extra = Array.from(document.querySelectorAll('.home-chart')).map((c) => {
    const t = c.querySelector('.chart-title-text');
    const e = c.querySelector('.chart-extra');
    return t ? { title: t.innerText.trim(), extra: e ? e.innerText.trim() : null } : null;
  }).filter(Boolean);
  const res = await fetch('/api/home/summary?scope=' + '${scope}', { credentials: 'same-origin' });
  const j = await res.json();
  const d = j.data || {};
  return {
    kpi,
    badgeText,
    badgeTip,
    listLen,
    chartExtra: extra.find((x) => x.title.includes('超时节点')) || null,
    apiTotal: d.counts ? d.counts.timeoutTotal : null,
    apiListLen: d.timeoutTodos ? d.timeoutTodos.length : null,
    apiNodeSum: d.charts && d.charts.timeoutByNode ? d.charts.timeoutByNode.reduce((s, x) => s + (x.count || 0), 0) : null
  };
})()`);

const mine = await snapshot("mine");
console.log('本人范围快照 =', JSON.stringify(mine));
check('本人：KPI 与列表条数一致', Number(mine.kpi) === mine.listLen, `kpi=${mine.kpi} list=${mine.listLen}`);
check('本人：角标与 KPI 一致', mine.badgeText === `共 ${mine.kpi} 条`, JSON.stringify(mine.badgeText));
check('本人：接口三口径一致', mine.apiTotal === mine.apiNodeSum && mine.apiTotal >= mine.apiListLen, JSON.stringify(mine));
check('本人：节点图标注全量', mine.chartExtra?.extra === `全量 ${mine.kpi} 条`, JSON.stringify(mine.chartExtra));

await screenshot('U-24-本人范围统计一致.png');

// ---- 切全局 ----
const switched = await evalJs(`(() => {
  const sw = document.querySelector('.scope-switch .n-switch');
  if (!sw || sw.classList.contains('n-switch--disabled')) return false;
  sw.click();
  return true;
})()`);
check('全局开关可点击', switched === true);
await sleep(3500);

const all = await snapshot("all");
console.log('全局范围快照 =', JSON.stringify(all));
check('全局：KPI 与接口全量一致', Number(all.kpi) === all.apiTotal, `kpi=${all.kpi} api=${all.apiTotal}`);
check('全局：接口统计与节点图加总一致', all.apiTotal === all.apiNodeSum, `total=${all.apiTotal} nodeSum=${all.apiNodeSum}`);
check('全局：角标显示全量总数', all.badgeText === `共 ${all.apiTotal} 条`, `badge=${all.badgeText}`);
check('全局：列表被 Top5 截断时 tooltip 说明', all.apiTotal <= 5 || (all.badgeTip || '').includes('仅显示前'), `tip=${all.badgeTip}`);
check('全局：节点图标注全量', all.chartExtra?.extra === `全量 ${all.apiTotal} 条`, JSON.stringify(all.chartExtra));
check('全局：KPI 不为 0 且列表有数据', Number(all.kpi) > 0 && all.listLen > 0, `kpi=${all.kpi} list=${all.listLen}`);

await screenshot('U-24-全局范围统计一致.png');

// ---- 快速切换范围，验证不会残留旧响应 ----
for (let i = 0; i < 3; i++) {
  await evalJs(`document.querySelector('.scope-switch .n-switch').click()`);
  await sleep(200);
}
await sleep(4000);
const expectedScope = (await evalJs(`localStorage.getItem("activiti.home.scope")`)) === "all" ? "all" : "mine";
const afterToggle = await snapshot(expectedScope);
console.log('快速切换后快照 =', JSON.stringify(afterToggle));
const expectedApi = await evalJs(`(async () => {
  const res = await fetch('/api/home/summary?scope=${expectedScope}', { credentials: 'same-origin' });
  const j = await res.json();
  return j.data.counts.timeoutTotal;
})()`);
check('快速切换后 KPI 与当前范围接口一致', Number(afterToggle.kpi) === expectedApi, `kpi=${afterToggle.kpi} expected=${expectedApi} scope=${expectedScope}`);
check('快速切换后角标与 KPI 一致', afterToggle.badgeText === `共 ${afterToggle.kpi} 条`, `badge=${afterToggle.badgeText} kpi=${afterToggle.kpi}`);

await screenshot('U-24-快速切换后一致性.png');

const failed = results.filter((r) => !r.ok);
console.log(`\n==== ${results.length - failed.length}/${results.length} 通过 ====`);
if (failed.length) {
  failed.forEach((f) => console.log('FAILED: ' + f.name + ' | ' + f.detail));
  process.exitCode = 1;
}
ws.close();
