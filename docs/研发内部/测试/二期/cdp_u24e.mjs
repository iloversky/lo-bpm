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

/** 通过 Vue 内部实例读取组件 props */
const VUE_PROBE = `(() => {
  const kpi = document.querySelector('[data-stat="timeout"] .kpi-num');
  const rows = document.querySelectorAll('[data-todo-row]');
  const out = { kpi: kpi ? kpi.innerText.trim() : null, listLen: rows.length, charts: [] };
  document.querySelectorAll('.home-chart').forEach((el) => {
    const titleEl = el.querySelector('.chart-title-text');
    const title = titleEl ? titleEl.innerText.trim() : '?';
    // Vue 3 会在 DOM 元素上挂 __vueParentComponent
    let inst = el.__vueParentComponent;
    let props = null;
    try {
      const insts = inst && inst.subTree ? collect(inst) : null;
      props = insts;
    } catch (e) { props = 'ERR ' + e.message; }
    function collect(c) {
      const acc = [];
      const walk = (n, depth) => {
        if (!n || depth > 6) return;
        if (n.component) {
          const p = n.component.props;
          if (p && p.title) acc.push({ title: p.title, categories: p.categories, series: p.series });
        }
        const children = n.children;
        if (Array.isArray(children)) children.forEach((c) => walk(c, depth + 1));
        else if (children && typeof children === 'object') walk(children, depth + 1);
      };
      walk(c, 0);
      return acc;
    }
    out.charts.push({ title, props });
  });
  return out;
})()`;

async function snap(label) {
  const v = await evalJs(VUE_PROBE);
  const api = await evalJs(`(async () => {
    const res = await fetch('/api/home/summary?scope=mine', { credentials: 'same-origin' });
    const j = await res.json();
    return j.data ? { total: j.data.counts.timeoutTotal, len: j.data.timeoutTodos.length } : { err: j.message };
  })()`);
  console.log(`\n### ${label}`);
  console.log('  KPI=', v.kpi, ' listLen=', v.listLen, ' api(mine)=', JSON.stringify(api));
  v.charts.forEach((c) => console.log('  chart[' + c.title + '] =', JSON.stringify(c.props)));
}

await send('Page.enable'); await send('Runtime.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1050, deviceScaleFactor: 1, mobile: false });

// 清 localStorage 后登录 ADMIN
await send('Page.navigate', { url: 'http://localhost:5173/login' });
await sleep(1200);
await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000);
await evalJs(`(() => { try { localStorage.removeItem('activiti.home.scope'); } catch(e){} return true; })()`);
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
await sleep(3000);
await snap('初始（mine）');

// 切全局
await evalJs(`(() => { const sw = document.querySelector('.n-switch'); if (sw) { sw.click(); return true; } return false; })()`);
await sleep(3000);
await snap('切到全局（all）');

// 快速来回切换（触发竞态）
for (let i = 0; i < 3; i++) {
  await evalJs(`(() => { const sw = document.querySelector('.n-switch'); if (sw) { sw.click(); return true; } return false; })()`);
  await sleep(120);
}
await sleep(3000);
await snap('快速切换3次后');

// 切回 mine 再看
await evalJs(`(() => { const sw = document.querySelector('.n-switch'); if (sw) { sw.click(); return true; } return false; })()`);
await sleep(3000);
await snap('切回 mine');

// 离开首页再回来
await send('Page.navigate', { url: 'http://localhost:5173/task/todo' });
await sleep(2000);
await send('Page.navigate', { url: 'http://localhost:5173/home' });
await waitFor(`!!document.querySelector('.home-workbench')`, 15000);
await sleep(3000);
await snap('离开首页再回来');

ws.close();
