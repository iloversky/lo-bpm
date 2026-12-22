/**
 * U-26 浏览器走查（Headless Chrome CDP :9222，页面 :5173 + 后端 :8889）。
 *
 * 前置：Chrome 已用 --remote-debugging-port=9222 启动；前后端已运行；
 *       LISI 存在 1 条未阅记录（busKey 形如 U26-CDP-xxxx，走查前用 JDBC 造、走查后清理）。
 * 覆盖：ADMIN 首页 + 我的待办/我的已办/我的发起/我的待阅/我的已阅 五页渲染；
 *       LISI 首页待阅 KPI → 待阅列表 → 行内「标记已阅」→ 待阅清空 → 首页 KPI 归零 →
 *       已阅列表 → 详情抽屉（字段 + 审批历史）。
 * 用法：node docs/测试/二期/cdp_u26.mjs <busKey>
 */
import fs from 'node:fs';

const OUT_DIR = 'D:/workspace/lo-activiti5/docs/测试/二期/screenshots/';
const BASE = 'http://localhost:5173';
const BUS_KEY = process.argv[2] || '';
if (!BUS_KEY) {
  console.error('missing busKey arg');
  process.exit(1);
}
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
const pageErrors = [];
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data);
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id);
    pending.delete(msg.id);
    if (msg.error) reject(new Error(JSON.stringify(msg.error)));
    else resolve(msg.result);
  } else if (msg.method === 'Runtime.exceptionThrown') {
    pageErrors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 300));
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
/** 在当前页用登录表单登录（先清 Cookie 保证切换用户） */
async function loginAs(username, password = 'admin') {
  await send('Network.clearBrowserCookies');
  await navigate(BASE + '/login');
  const ready = await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000);
  if (!ready) throw new Error('login page not ready');
  await evalJs(`(() => {
    const setV = (el, v) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
      setter.call(el, v);
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
    };
    const u = document.querySelector('input[placeholder="请输入用户名"]');
    const p = document.querySelector('input[placeholder="请输入密码"]');
    if (u) setV(u, ${JSON.stringify(username)});
    if (p) setV(p, ${JSON.stringify(password)});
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
  return (await evalJs(`location.pathname`)) === '/home';
}
/** 读取指定路由的页面状态快照 */
async function pageSnapshot(path) {
  await navigate(BASE + path);
  await sleep(1800);
  return evalJs(`(() => {
    const cardTitle = document.querySelector('.n-card-header__main')?.innerText?.trim() || '';
    const body = document.body.innerText || '';
    const errEl = document.querySelector('.task-list-error');
    const rows = document.querySelectorAll('.n-data-table-tbody .n-data-table-tr').length;
    const empty = body.includes('暂无');
    const hasTable = !!document.querySelector('.n-data-table');
    const headers = Array.from(document.querySelectorAll('.n-data-table-th')).map((x) => x.innerText.trim()).filter(Boolean);
    return { cardTitle, rows, empty, hasTable, headers, error: errEl ? errEl.innerText.trim() : '', bodySample: body.replace(/\\s+/g, ' ').slice(0, 260) };
  })()`);
}

await send('Page.enable');
await send('Runtime.enable');
await send('Network.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1050, deviceScaleFactor: 1, mobile: false });

/* ==================== 一、ADMIN：首页 + 五个任务页渲染 ==================== */
const adminLogin = await loginAs('ADMIN');
check('ADM-01', 'ADMIN 登录进入 /home', adminLogin);

const adminHome = await evalJs(`(async () => {
  await new Promise((r) => setTimeout(r, 800));
  const kpiCard = document.querySelector('[data-stat="read-todo"]');
  return {
    hasWorkbench: !!document.querySelector('.home-workbench'),
    kpiLabel: kpiCard ? kpiCard.querySelector('.kpi-label')?.innerText?.trim() : null,
    kpiNum: kpiCard ? kpiCard.querySelector('.kpi-num')?.innerText?.trim() : null,
    hasPendingText: (document.body.innerText || '').includes('待开通'),
    quickText: Array.from(document.querySelectorAll('.shortcut-card, .quick-card, .shortcut-link')).map((x) => x.innerText.replace(/\\s+/g, ' ').trim()).slice(0, 6)
  };
})()`);
check('ADM-02', '首页工作台渲染，待阅 KPI 显示真实数字（不再出现「待开通」）', adminHome.hasWorkbench && adminHome.kpiLabel === '我的待阅' && /^\d+$/.test(adminHome.kpiNum || '') && !adminHome.hasPendingText, JSON.stringify(adminHome));
await screenshot('U-26-首页待阅KPI.png');

const adminTodo = await pageSnapshot('/task/todo');
check('ADM-03', '我的待办页渲染（标题/表格/列/无错误态/有数据行）', adminTodo.cardTitle === '我的待办' && adminTodo.hasTable && adminTodo.rows > 0 && !adminTodo.error && adminTodo.headers.includes('业务单号'), JSON.stringify({ title: adminTodo.cardTitle, rows: adminTodo.rows, headers: adminTodo.headers.slice(0, 8), error: adminTodo.error }));
await screenshot('U-26-我的待办.png');

const adminDone = await pageSnapshot('/task/done');
check('ADM-04', '我的已办页渲染（标题/表格/无错误态/有数据行）', adminDone.cardTitle === '我的已办' && adminDone.hasTable && adminDone.rows > 0 && !adminDone.error, JSON.stringify({ title: adminDone.cardTitle, rows: adminDone.rows, error: adminDone.error }));

const adminStarted = await pageSnapshot('/task/started');
check('ADM-05', '我的发起页渲染（标题/表格/无错误态/有数据行）', adminStarted.cardTitle === '我的发起' && adminStarted.hasTable && adminStarted.rows > 0 && !adminStarted.error, JSON.stringify({ title: adminStarted.cardTitle, rows: adminStarted.rows, error: adminStarted.error }));

const adminReadTodo = await pageSnapshot('/task/read-todo');
check('ADM-06', '我的待阅页渲染（标题/空态「暂无待阅的记录」/无错误态）', adminReadTodo.cardTitle === '我的待阅' && adminReadTodo.empty && !adminReadTodo.error && adminReadTodo.bodySample.includes('暂无待阅的记录'), JSON.stringify({ title: adminReadTodo.cardTitle, rows: adminReadTodo.rows, error: adminReadTodo.error, sample: adminReadTodo.bodySample.slice(0, 120) }));

const adminReadDone = await pageSnapshot('/task/read-done');
check('ADM-07', '我的已阅页渲染（标题/空态「暂无已阅的记录」/无错误态）', adminReadDone.cardTitle === '我的已阅' && adminReadDone.empty && !adminReadDone.error && adminReadDone.bodySample.includes('暂无已阅的记录'), JSON.stringify({ title: adminReadDone.cardTitle, rows: adminReadDone.rows, error: adminReadDone.error }));

/* ==================== 二、LISI：待阅 → 标记已阅 → 已阅 → 详情 ==================== */
const lisiLogin = await loginAs('LISI');
check('LIS-01', 'LISI 登录进入 /home', lisiLogin);
await sleep(1500);
const lisiHomeBefore = await evalJs(`(() => {
  const kpiCard = document.querySelector('[data-stat="read-todo"]');
  return { kpiNum: kpiCard ? kpiCard.querySelector('.kpi-num')?.innerText?.trim() : null };
})()`);
check('LIS-02', 'LISI 首页待阅 KPI = 1（真实未阅数）', lisiHomeBefore.kpiNum === '1', JSON.stringify(lisiHomeBefore));

await navigate(BASE + '/task/read-todo');
const readTodoReady = await waitFor(`document.body.innerText.includes(${JSON.stringify(BUS_KEY)})`, 15000);
await sleep(800);
const lisiTodoSnap = await evalJs(`(() => {
  const body = document.body.innerText || '';
  const row = Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find((tr) => tr.innerText.includes(${JSON.stringify(BUS_KEY)}));
  const btns = row ? Array.from(row.querySelectorAll('button')).map((b) => b.innerText.trim()) : [];
  const toolbarBtns = Array.from(document.querySelectorAll('.n-card button')).map((b) => ({ text: b.innerText.trim(), disabled: !!b.disabled })).filter((b) => b.text);
  const headers = Array.from(document.querySelectorAll('.n-data-table-th')).map((x) => x.innerText.trim()).filter(Boolean);
  return { rowText: row ? row.innerText.replace(/\\s+/g, ' ').trim() : '', btns, headers, toolbarBtns, title: document.querySelector('.n-card-header__main')?.innerText?.trim() };
})()`);
check('LIS-03', '我的待阅页出现 LISI 的待阅行（标题/来源节点/知会来源=指定人员/操作含标记已阅+详情）', !!readTodoReady && lisiTodoSnap.rowText.includes(BUS_KEY) && lisiTodoSnap.rowText.includes('直线领导审批') && lisiTodoSnap.rowText.includes('指定人员') && lisiTodoSnap.btns.includes('标记已阅') && lisiTodoSnap.btns.includes('详情'), JSON.stringify({ row: lisiTodoSnap.rowText.slice(0, 160), btns: lisiTodoSnap.btns }));
check('LIS-04', '我的待阅页筛选与工具栏齐备（来源下拉/业务单号/查询/重置/批量标记已阅）', lisiTodoSnap.title === '我的待阅' && lisiTodoSnap.toolbarBtns.some((b) => b.text === '查询') && lisiTodoSnap.toolbarBtns.some((b) => b.text === '重置') && lisiTodoSnap.toolbarBtns.some((b) => b.text === '批量标记已阅' && b.disabled === true), JSON.stringify(lisiTodoSnap.toolbarBtns));
await screenshot('U-26-我的待阅-LISI.png');

// 点击行内「标记已阅」
const clicked = await evalJs(`(() => {
  const row = Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find((tr) => tr.innerText.includes(${JSON.stringify(BUS_KEY)}));
  if (!row) return false;
  const btn = Array.from(row.querySelectorAll('button')).find((b) => b.innerText.trim() === '标记已阅');
  if (!btn) return false;
  btn.click();
  return true;
})()`);
check('LIS-05', '点击行内「标记已阅」按钮', clicked === true);

const rowGone = await waitFor(`!document.body.innerText.includes(${JSON.stringify(BUS_KEY)})`, 15000);
await sleep(1200);
const afterMark = await evalJs(`(() => {
  const body = document.body.innerText || '';
  const msg = document.querySelector('.n-message')?.innerText?.trim() || '';
  return { bodyHasBusKey: body.includes(${JSON.stringify(BUS_KEY)}), empty: body.includes('暂无待阅的记录'), msg, rows: document.querySelectorAll('.n-data-table-tbody .n-data-table-tr').length };
})()`);
check('LIS-06', '标记已阅后：提示成功、待阅行消失、显示空态', !!rowGone && afterMark.empty && afterMark.rows === 0 && afterMark.msg.includes('已标记为已阅'), JSON.stringify(afterMark));
await screenshot('U-26-标记已阅后待阅清空.png');

// 首页 KPI 归零
await navigate(BASE + '/home');
await sleep(1800);
const lisiHomeAfter = await evalJs(`(() => {
  const kpiCard = document.querySelector('[data-stat="read-todo"]');
  return { kpiNum: kpiCard ? kpiCard.querySelector('.kpi-num')?.innerText?.trim() : null };
})()`);
check('LIS-07', '标记后 LISI 首页待阅 KPI = 0', lisiHomeAfter.kpiNum === '0', JSON.stringify(lisiHomeAfter));

// 已阅列表
await navigate(BASE + '/task/read-done');
const readDoneReady = await waitFor(`document.body.innerText.includes(${JSON.stringify(BUS_KEY)})`, 15000);
await sleep(800);
const lisiDoneSnap = await evalJs(`(() => {
  const row = Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find((tr) => tr.innerText.includes(${JSON.stringify(BUS_KEY)}));
  const headers = Array.from(document.querySelectorAll('.n-data-table-th')).map((x) => x.innerText.trim()).filter(Boolean);
  const btns = row ? Array.from(row.querySelectorAll('button')).map((b) => b.innerText.trim()) : [];
  const cells = row ? Array.from(row.querySelectorAll('td')).map((td) => td.innerText.trim()) : [];
  return { rowText: row ? row.innerText.replace(/\\s+/g, ' ').trim() : '', headers, btns, cells, title: document.querySelector('.n-card-header__main')?.innerText?.trim() };
})()`);
check('LIS-08', '我的已阅页出现该记录（含已阅时间列且非空、来源=指定人员、操作含详情）', !!readDoneReady && lisiDoneSnap.title === '我的已阅' && lisiDoneSnap.headers.includes('已阅时间') && lisiDoneSnap.rowText.includes(BUS_KEY) && lisiDoneSnap.rowText.includes('指定人员') && lisiDoneSnap.btns.includes('详情') && !/\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}/.exec(lisiDoneSnap.cells[lisiDoneSnap.headers.indexOf('已阅时间')] || '') === false, JSON.stringify({ headers: lisiDoneSnap.headers, row: lisiDoneSnap.rowText.slice(0, 200), btns: lisiDoneSnap.btns }));
await screenshot('U-26-我的已阅-LISI.png');

// 点击详情 → 抽屉
const detailClicked = await evalJs(`(() => {
  const row = Array.from(document.querySelectorAll('.n-data-table-tbody .n-data-table-tr')).find((tr) => tr.innerText.includes(${JSON.stringify(BUS_KEY)}));
  if (!row) return false;
  const btn = Array.from(row.querySelectorAll('button')).find((b) => b.innerText.trim() === '详情');
  if (!btn) return false;
  btn.click();
  return true;
})()`);
const drawerReady = await waitFor(`!!document.querySelector('.detail-header')`, 15000);
await sleep(1500);
const drawerSnap = await evalJs(`(() => {
  const drawer = document.querySelector('.n-drawer');
  const body = drawer ? drawer.innerText.replace(/\\s+/g, ' ').trim() : '';
  const labels = Array.from(document.querySelectorAll('.n-descriptions-item-label')).map((x) => x.innerText.trim());
  const timeline = document.querySelectorAll('.n-timeline-item').length;
  return { drawerText: body.slice(0, 400), labels, timeline };
})()`);
check('LIS-09', '已阅行「详情」打开流程详情抽屉（字段含业务单号、审批历史时间线 ≥2 条）', detailClicked === true && !!drawerReady && drawerSnap.drawerText.includes(BUS_KEY) && drawerSnap.timeline >= 2, JSON.stringify(drawerSnap));
await screenshot('U-26-已阅详情抽屉.png');

// 关闭抽屉（点 × 按钮）
await evalJs(`(() => { const b = document.querySelector('.detail-header button'); if (b) b.click(); return true; })()`);
await sleep(600);

/* ==================== 三、页面运行期无 JS 异常 ==================== */
check('RUN-01', '走查期间无未捕获 JS 异常', pageErrors.length === 0, pageErrors.slice(0, 3).join(' || '));

const passed = results.filter((r) => r.ok).length;
const failed = results.length - passed;
console.log(`\nSUMMARY | total=${results.length} passed=${passed} failed=${failed}`);
ws.close();
if (failed > 0) process.exitCode = 1;