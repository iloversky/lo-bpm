const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json();
const page = targets.find((t) => t.type === 'page');
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
let msgId = 0; const pending = new Map();
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data);
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id);
    pending.delete(msg.id);
    msg.error ? reject(new Error(JSON.stringify(msg.error))) : resolve(msg.result);
  }
});
function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++msgId; pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
  });
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 500));
  return r.result.value;
}
async function waitFor(expr, timeout = 15000, interval = 250) {
  const start = Date.now();
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v; } catch {}
    await sleep(interval);
  }
  return null;
}

// 登录 ADMIN
await send('Page.enable'); await send('Runtime.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1050, deviceScaleFactor: 1, mobile: false });
await send('Page.navigate', { url: 'http://localhost:5173/login' });
await sleep(1200);
await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000);
await evalJs(`(() => {
  const setV = (el, v) => {
    const s = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    s.call(el, v); el.dispatchEvent(new Event('input', {bubbles:true})); el.dispatchEvent(new Event('change', {bubbles:true}));
  };
  const u = document.querySelector('input[placeholder="请输入用户名"]');
  const p = document.querySelector('input[placeholder="请输入密码"]');
  if (u) setV(u, 'ADMIN'); if (p) setV(p, 'admin');
  return true;
})()`);
await sleep(300);
await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => /登\\s*录/.test(x.innerText||'')); if (b) { b.click(); return true; } return false; })()`);
await sleep(3000);
await send('Page.navigate', { url: 'http://localhost:5173/home' });
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(2500);

// 抓 ECharts 实例的真实 option（通过 canvas 上的 __ec_inner_ 或 echarts 全局）
const chartData = await evalJs(`(() => {
  const cards = Array.from(document.querySelectorAll('.home-chart'));
  const out = [];
  cards.forEach((c) => {
    const title = c.querySelector('.chart-title-text');
    const canvas = c.querySelector('canvas');
    // ECharts 会在 dom 上挂 _echarts_instance_，通过 __ec_inner_ 拿到实例
    let opt = null;
    try {
      const inner = canvas && canvas.parentElement && canvas.parentElement.__ec_inner__;
      if (inner && inner.getOption) {
        const o = inner.getOption();
        opt = {
          xAxisType: o.xAxis && o.xAxis[0] && o.xAxis[0].type,
          xAxisData: o.xAxis && o.xAxis[0] && o.xAxis[0].data,
          yAxisType: o.yAxis && o.yAxis[0] && o.yAxis[0].type,
          xAxisMax: o.xAxis && o.xAxis[0] && o.xAxis[0].max,
          xAxisMin: o.xAxis && o.xAxis[0] && o.xAxis[0].min,
          series: (o.series||[]).map(s => ({ name: s.name, data: s.data }))
        };
      }
    } catch (e) { opt = 'ERR:' + e.message; }
    out.push({ title: title ? title.innerText.trim() : null, hasCanvas: !!canvas, opt });
  });
  return out;
})()`);
console.log('=== ECharts 实例 option ===');
console.log(JSON.stringify(chartData, null, 1));

// 页面 KPI 与列表
const dom = await evalJs(`(() => {
  const k = document.querySelector('[data-stat="timeout"] .kpi-num');
  return {
    kpiTimeout: k ? k.innerText.trim() : null,
    listLen: document.querySelectorAll('[data-todo-row]').length,
    scopeSwitch: !!document.querySelector('.n-switch--checked'),
    hint: (document.querySelector('.timeout-hint')||{}).innerText || null
  };
})()`);
console.log('=== DOM ===');
console.log(JSON.stringify(dom, null, 1));
ws.close();
