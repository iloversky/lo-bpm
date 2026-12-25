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
async function evalJs(expression, awaitPromise = true) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise });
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
  // 开发环境登录页已预填 ADMIN/admin，此处按 placeholder 兜底重填一遍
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

// ---- 驾驶舱加载 ----
await navigate(BASE + '/home');
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

// ---- U-23 校验 ----
const grid = await evalJs(`(() => {
  const rows = Array.from(document.querySelectorAll('.charts-row'));
  const first = rows[0];
  const cells = first ? Array.from(first.children) : [];
  return {
    rowCount: rows.length,
    firstRowCellCount: cells.length,
    firstRowTitles: cells.map((c) => {
      const t = c.querySelector('.chart-title-text, .n-card-header__main');
      return (t ? t.innerText : '').trim();
    }),
    firstRowHasTimeout: !!first && !!first.querySelector('.timeout-card'),
    firstRowChartCount: first ? first.querySelectorAll('.home-chart').length : 0
  };
})()`);
check('U-23：第一行三列并排（2 图表 + 1 超时列表）',
  grid.firstRowCellCount === 3 && grid.firstRowChartCount === 2 && grid.firstRowHasTimeout,
  JSON.stringify(grid));
check('U-23：第一行标题为 业务系统分布 / 超时节点分布 / 超时待办 Top 5',
  grid.firstRowTitles.join('|') === '业务系统分布|超时节点分布|超时待办 Top 5',
  grid.firstRowTitles.join('|'));

// 超时列表不再独占整块区域：与图表卡同处一个栅格行，且高度对齐
const sameRow = await evalJs(`(() => {
  const first = document.querySelector('.charts-row');
  const chart = first.querySelector('.home-chart');
  const timeout = first.querySelector('.timeout-card');
  if (!chart || !timeout) return null;
  const cr = chart.getBoundingClientRect();
  const tr = timeout.getBoundingClientRect();
  return {
    chartTop: Math.round(cr.top),
    timeoutTop: Math.round(tr.top),
    chartBottom: Math.round(cr.bottom),
    timeoutBottom: Math.round(tr.bottom),
    sameTop: Math.abs(cr.top - tr.top) < 3,
    sameBottom: Math.abs(cr.bottom - tr.bottom) < 3
  };
})()`);
check('U-23：超时卡片与图表卡同排（top/bottom 对齐）',
  !!sameRow && sameRow.sameTop && sameRow.sameBottom, JSON.stringify(sameRow));

// 旧的全宽独立卡片已移除
const standalone = await evalJs(`(() => {
  const cards = Array.from(document.querySelectorAll('.home-workbench > .timeout-card'));
  return cards.length;
})()`);
check('U-23：页面上不再存在独立整块的超时卡片', standalone === 0, String(standalone));

// 条目排版
const item = await evalJs(`(() => {
  const row = document.querySelector('[data-todo-row]');
  if (!row) return null;
  return {
    rank: row.querySelector('.todo-rank') ? row.querySelector('.todo-rank').innerText.trim() : null,
    title: row.querySelector('.todo-title') ? row.querySelector('.todo-title').innerText.replace(/\\s+/g,' ').trim() : null,
    meta: row.querySelector('.todo-meta') ? row.querySelector('.todo-meta').innerText.replace(/\\s+/g,' ').trim() : null,
    state: row.querySelector('.todo-state') ? row.querySelector('.todo-state').innerText.trim() : null,
    stay: row.querySelector('.todo-stay') ? row.querySelector('.todo-stay').innerText.trim() : null,
    tooltip: row.querySelector('.todo-stay') ? row.querySelector('.todo-stay').getAttribute('title') : null
  };
})()`);
check('U-23：条目含序号/标题/节点处理人/状态/停留时长',
  !!item && !!item.rank && !!item.title && !!item.meta && !!item.state && !!item.stay,
  JSON.stringify(item));
if (item && item.tooltip) {
  check('U-23：系统与到期时间收进 tooltip', item.tooltip.includes('系统：') && item.tooltip.includes('到期：'), item.tooltip);
}

// 图表标题竖条在标题左侧（参考稿）
const barPos = await evalJs(`(() => {
  const c = document.querySelector('.home-chart');
  if (!c) return null;
  const bar = c.querySelector('.chart-title-bar');
  const txt = c.querySelector('.chart-title-text');
  if (!bar || !txt) return null;
  const br = bar.getBoundingClientRect();
  const tr = txt.getBoundingClientRect();
  return { barRight: Math.round(br.right), textLeft: Math.round(tr.left), barLeftOfText: br.right <= tr.left + 1 };
})()`);
check('U-23：图表标题渐变竖条位于标题左侧', !!barPos && barPos.barLeftOfText, JSON.stringify(barPos));

// 截整页图
const p1 = await screenshot('U-23-驾驶舱三列并排.png');
check('整页截图已保存', typeof p1 === 'string' && !p1.startsWith('screenshot failed'), p1);

// 只截图表区
await evalJs(`(() => {
  const el = document.querySelector('.charts-row');
  el.scrollIntoView({ block: 'start' });
  return true;
})()`);
await sleep(600);
const p2 = await screenshot('U-23-图表区三列.png');
check('图表区截图已保存', typeof p2 === 'string' && !p2.startsWith('screenshot failed'), p2);

const failed = results.filter((r) => !r.ok);
console.log(`\n==== ${results.length - failed.length}/${results.length} 通过 ====`);
if (failed.length) {
  failed.forEach((f) => console.log('FAILED: ' + f.name + ' | ' + f.detail));
  process.exitCode = 1;
}
ws.close();
