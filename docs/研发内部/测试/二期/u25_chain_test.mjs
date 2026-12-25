/**
 * U-25 全链路联调脚本（经 Vite :5173 代理到后端 :8889 + 本机 MySQL）。
 *
 * 覆盖：临时模型（节点 documentation 写 cc: JSON）→ 保存 → 部署 →
 *   实例 A：启动（TASK_CREATED 生成待阅）→ 待阅/已阅（标记、幂等、数据隔离、首页 KPI）→
 *           待办（详情/历史/分办/委派/转办/提交）→ 已办（查看）→ 提交至结束 → 已办列表
 *   实例 B：提交 → 已办撤回 → 发起终止
 *   实例 C：回退 → 重新提交 → 发起撤回 → 发起终止
 *   无权限终止、重复提交、会话过期/未登录
 * 清理：终止残留实例、下线并尝试删除临时模型；阅读记录/历史/模型行的 DB 清理见 u25 测试说明（JDBC 收尾）。
 *
 * 前置：后端 :8889（最新代码）、前端 :5173、MySQL 已执行 docs/sql/U-15-cc-read-record.sql。
 * 用法：node docs/测试/二期/u25_chain_test.mjs
 */
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const BASE = 'http://localhost:5173';
const TS = Date.now();
const TS_SHORT = String(TS).slice(-6);
const PROC_KEY = `U25CC_${TS_SHORT}`;
const MODEL_NAME = `U25临时流程${TS_SHORT}`;
const BUS_PREFIX = `U25-${TS_SHORT}-`;
const STATE_FILE = path.join(os.tmpdir(), 'u25_state.json');

const results = [];
function check(id, name, ok, detail = '') {
  results.push({ id, name, ok: !!ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${id} | ${name}${detail ? ' | ' + detail : ''}`);
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** 登录并返回 JSESSIONID（302 表示成功） */
async function login(username, password = 'admin') {
  const res = await fetch(`${BASE}/login`, {
    method: 'POST',
    redirect: 'manual',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString()
  });
  const setCookies = res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie') || ''];
  const m = /JSESSIONID=([^;]+)/.exec(setCookies.join(';'));
  if (res.status !== 302 || !m) throw new Error(`login failed for ${username}: status=${res.status}`);
  return m[1];
}

/** 构造带会话的请求客户端 */
function client(cookie) {
  async function request(urlPath, { method = 'GET', form, json, rawCookie } = {}) {
    const headers = {};
    const ck = rawCookie !== undefined ? rawCookie : cookie;
    if (ck) headers.Cookie = `JSESSIONID=${ck}`;
    let body;
    if (form) {
      headers['Content-Type'] = 'application/x-www-form-urlencoded';
      body = new URLSearchParams(form).toString();
    } else if (json !== undefined) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(json);
    }
    const res = await fetch(BASE + urlPath, { method, headers, body, redirect: 'manual' });
    const text = await res.text();
    let data = null;
    try {
      data = JSON.parse(text);
    } catch {
      // 非 JSON（存量接口文本 / HTML）
    }
    return { status: res.status, location: res.headers.get('location') || '', text, data };
  }
  return {
    get: (p) => request(p),
    post: (p, opts = {}) => request(p, { method: 'POST', ...opts }),
    put: (p, opts = {}) => request(p, { method: 'PUT', ...opts }),
    request
  };
}

/** 拼 GET 查询串（自动编码） */
function qs(params) {
  return Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null)
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`)
    .join('&');
}

const state = { ts: TS, procKey: PROC_KEY, modelName: MODEL_NAME, instances: [], modelId: null };

try {
  /* ==================== 0. 登录四个角色 ==================== */
  const admin = client(await login('ADMIN'));
  const zhangsan = client(await login('ZHANGSAN'));
  const lisi = client(await login('LISI'));
  const wangwu = client(await login('WANGWU'));
  check('S-01', 'ADMIN/ZHANGSAN/LISI/WANGWU 四个测试账号登录成功（302 + JSESSIONID）', true);

  /* ==================== 1. 临时模型：创建 → 写 cc 配置 → 保存 → 部署 ==================== */
  const createRes = await admin.post('/procOperate/create', {
    form: { systemId: '4', modalName: MODEL_NAME, modalDesc: 'U-25 全链路联调临时模型' }
  });
  const modelIdMatch = /modelId=(\d+)/.exec(createRes.location);
  const modelId = modelIdMatch ? modelIdMatch[1] : null;
  state.modelId = modelId;
  check('M-01', '新建临时模型（/procOperate/create → 302 带 modelId）', createRes.status === 302 && !!modelId, `status=${createRes.status} location=${createRes.location}`);

  const baseJsonRes = await admin.get('/modalService/model/2503/json');
  const modelJson = JSON.parse(baseJsonRes.text);
  modelJson.name = MODEL_NAME;
  modelJson.description = 'U-25 全链路联调临时模型';
  modelJson.modelId = String(modelId);
  modelJson.model.properties.process_id = PROC_KEY;
  modelJson.model.properties.name = MODEL_NAME;
  const CC_JSON = JSON.stringify([
    { ccType: 'USER', ccValue: 'LISI' },
    { ccType: 'USER', ccValue: 'ZHANGSAN' },
    { ccType: 'STARTER', ccValue: '' }
  ]);
  let leaderTask = null;
  for (const shape of modelJson.model.childShapes) {
    if (shape.stencil.id === 'UserTask' && shape.properties.overrideid === 'Leader') {
      shape.properties.documentation = `cc:${CC_JSON}`;
      leaderTask = shape;
    }
  }
  check('M-02', '节点 Leader（直线领导审批）documentation 写入 cc: JSON（USER=LISI、USER=ZHANGSAN、STARTER=空）', !!leaderTask && !!leaderTask.properties.documentation.startsWith('cc:['));

  const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="600" height="300"><rect x="0" y="0" width="600" height="300" fill="#ffffff"/></svg>';
  // 注意：json_xml 传的是 Oryx 模型本体（wrapper.model），不是 { name, model } 包装层
  const saveRes = await admin.put(`/modalService/model/${modelId}/save`, {
    form: {
      name: modelJson.name,
      description: modelJson.description,
      json_xml: JSON.stringify(modelJson.model),
      svg_xml: svg
    }
  });
  check('M-03', '保存模型（PUT /modalService/model/{id}/save）', saveRes.status === 200 && saveRes.data && saveRes.data.lastUpdated === true && !saveRes.data.errMsg, `status=${saveRes.status} body=${saveRes.text.slice(0, 160)}`);

  const deployRes = await admin.post('/procOperate/deployModels', { form: { modelIds: `${modelId}:${MODEL_NAME}` } });
  check('M-04', '部署模型（/procOperate/deployModels）', deployRes.text.trim() === '部署成功！', `status=${deployRes.status} text=${deployRes.text.trim().slice(0, 120)}`);

  const defs1 = (await admin.get('/api/process-defs')).data;
  const newDef = defs1 && defs1.data ? defs1.data.find((d) => d.key === PROC_KEY) : null;
  check('M-05', '/api/process-defs 出现新流程定义（key 为临时 key）', !!newDef, newDef ? `defId=${newDef.defId} name=${newDef.name} v=${newDef.version}` : JSON.stringify(defs1).slice(0, 160));
  if (!newDef) throw new Error('临时流程未部署成功，无法继续联调');

  /* ==================== 2. 实例 A：启动 → 待阅生成 → 标记已阅 → 待办 → 分办/委派/转办 → 提交 → 结束 ==================== */
  const busA = `${BUS_PREFIX}A`;
  const startAVars = { nextUser: 'ZHANGSAN', comment: 'U-25 联调启动（实例A）' };
  const startA = await admin.get(`/restOperate/startProc?${qs({ procDefId: PROC_KEY, busKey: busA, userName: 'ADMIN', variables: startAVars })}`);
  const instA = startA.data && startA.data.data ? startA.data.data : null;
  check('A-01', 'ADMIN 启动实例 A（nextUser=ZHANGSAN → 到达 Leader）', startA.data && startA.data.state === 'S' && !!instA && instA.curNodeId === 'Leader' && instA.currUser === 'ZHANGSAN', instA ? `procInstId=${instA.procInstId} curNode=${instA.curNode}(${instA.curNodeId}) currUser=${instA.currUser}` : startA.text.slice(0, 200));
  if (!instA) throw new Error('实例 A 启动失败');
  const instAId = String(instA.procInstId);
  state.instances.push({ busKey: busA, procInstId: instAId });

  // ---- 待阅：LISI（USER）应收到 1 条未阅 ----
  let lisiTodo = await lisi.get(`/api/my/read-todo?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  let lisiRows = lisiTodo.data && lisiTodo.data.data ? lisiTodo.data.data.list : [];
  const lisiRow = lisiRows[0];
  check('A-02', '待阅生成：LISI 待阅列表出现 1 条（ccType=USER、来源节点 Leader、readFlag=N）', lisiRows.length === 1 && lisiRow.ccType === 'USER' && lisiRow.nodeName === '直线领导审批' && lisiRow.readFlag === 'N' && lisiRow.nodeId === 'Leader' && lisiRow.receiver === 'LISI', lisiRow ? JSON.stringify({ id: lisiRow.id, title: lisiRow.title, ccType: lisiRow.ccType, nodeId: lisiRow.nodeId, nodeName: lisiRow.nodeName, readFlag: lisiRow.readFlag, sender: lisiRow.sender }) : lisiTodo.text.slice(0, 200));
  check('A-03', '待阅标题=流程名 / 业务单号', !!lisiRow && lisiRow.title === `${MODEL_NAME} / ${busA}`, lisiRow ? `title=${lisiRow.title}` : 'no row');

  const lisiDone0 = await lisi.get(`/api/my/read-done?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  check('A-04', 'LISI 已阅列表初始为 0', lisiDone0.data && lisiDone0.data.data && lisiDone0.data.data.total === 0, lisiDone0.text.slice(0, 160));

  const lisiHomeBefore = await lisi.get('/api/home/summary');
  const lisiReadBefore = lisiHomeBefore.data && lisiHomeBefore.data.data ? lisiHomeBefore.data.data.counts.readTodo : -1;
  check('A-05', '首页待阅 KPI（LISI）≥1（真实未阅数）', lisiReadBefore >= 1, `counts.readTodo=${lisiReadBefore}`);

  // 标记已阅（单条）+ 幂等 + 转入已阅
  const mark1 = await lisi.post('/api/my/read', { json: { ids: [lisiRow.id] } });
  check('A-06', 'LISI 标记已阅（POST /api/my/read）返回实际更新 1 条', mark1.data && mark1.data.code === 0 && mark1.data.data === 1, mark1.text.slice(0, 160));

  lisiTodo = await lisi.get(`/api/my/read-todo?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  check('A-07', '标记后 LISI 待阅列表清空', lisiTodo.data && lisiTodo.data.data && lisiTodo.data.data.total === 0, lisiTodo.text.slice(0, 160));

  let lisiDone = await lisi.get(`/api/my/read-done?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  let lisiDoneRow = lisiDone.data && lisiDone.data.data ? lisiDone.data.data.list[0] : null;
  const firstReadTime = lisiDoneRow ? lisiDoneRow.readTime : null;
  check('A-08', 'LISI 已阅列表出现 1 条且 readTime 非空', lisiDone.data && lisiDone.data.data.total === 1 && lisiDoneRow && lisiDoneRow.readFlag === 'Y' && !!lisiDoneRow.readTime, lisiDoneRow ? `readTime=${lisiDoneRow.readTime}` : lisiDone.text.slice(0, 160));

  const mark2 = await lisi.post('/api/my/read', { json: { ids: [lisiRow.id] } });
  await sleep(1100);
  lisiDone = await lisi.get(`/api/my/read-done?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  lisiDoneRow = lisiDone.data && lisiDone.data.data ? lisiDone.data.data.list[0] : null;
  check('A-09', '重复标记幂等：返回 0 条且 readTime 不被改写', mark2.data && mark2.data.data === 0 && lisiDoneRow && lisiDoneRow.readTime === firstReadTime, `mark2=${JSON.stringify(mark2.data)} readTime=${lisiDoneRow ? lisiDoneRow.readTime : null} first=${firstReadTime}`);

  const lisiHomeAfter = await lisi.get('/api/home/summary');
  const lisiReadAfter = lisiHomeAfter.data && lisiHomeAfter.data.data ? lisiHomeAfter.data.data.counts.readTodo : -1;
  check('A-10', '标记后首页待阅 KPI（LISI）回落（较标记前 -1）', lisiReadAfter === lisiReadBefore - 1, `before=${lisiReadBefore} after=${lisiReadAfter}`);

  // ---- 待阅：ADMIN（STARTER）；ZHANGSAN（assignee 跳过）；WANGWU（无记录） ----
  let adminTodo = await admin.get(`/api/my/read-todo?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  let adminRows = adminTodo.data && adminTodo.data.data ? adminTodo.data.data.list : [];
  const adminRow = adminRows[0];
  check('A-11', '待阅生成：发起人 ADMIN 收到 1 条（ccType=STARTER，空 ccValue 也能解析）', adminRows.length === 1 && adminRow.ccType === 'STARTER' && adminRow.receiver === 'ADMIN' && adminRow.readFlag === 'N', adminRow ? JSON.stringify({ id: adminRow.id, ccType: adminRow.ccType, receiver: adminRow.receiver, readFlag: adminRow.readFlag }) : adminTodo.text.slice(0, 200));

  const zsTodoRead = await zhangsan.get(`/api/my/read-todo?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  check('A-12', '当前办理人 ZHANGSAN 不给自己发待阅（即使配置了 USER=ZHANGSAN + STARTER）', zsTodoRead.data && zsTodoRead.data.data && zsTodoRead.data.data.total === 0, zsTodoRead.text.slice(0, 200));

  const wwwTodoRead = await wangwu.get(`/api/my/read-todo?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  check('A-13', '数据隔离：WANGWU 看不到别人待阅', wwwTodoRead.data && wwwTodoRead.data.data && wwwTodoRead.data.data.total === 0, wwwTodoRead.text.slice(0, 160));

  // ADMIN 标记待阅，便于后续列表干净
  if (adminRow) {
    const adminMark = await admin.post('/api/my/read', { json: { ids: [adminRow.id] } });
    check('A-14', 'ADMIN 标记已阅成功（1 条）', adminMark.data && adminMark.data.data === 1, adminMark.text.slice(0, 120));
  } else {
    check('A-14', 'ADMIN 标记已阅成功（1 条）', false, '未找到 ADMIN 待阅记录');
  }

  // ---- 无权限：LISI 终止 ADMIN 发起的实例 ----
  const forbidTerminate = await lisi.post('/api/my/terminate', { json: { procInstId: instAId, comment: 'U-25 越权终止' } });
  check('A-15', '无权限：LISI 终止 ADMIN 的实例被拒（code=2001 仅发起人可终止）', forbidTerminate.data && forbidTerminate.data.code === 2001 && String(forbidTerminate.data.message).includes('仅发起人'), forbidTerminate.text.slice(0, 160));

  // ---- 待办：ZHANGSAN 看待办 / 详情 / 历史 ----
  const zsTodo = await zhangsan.get(`/restOperate/todo?${qs({ userName: 'ZHANGSAN', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const zsTask = zsTodo.data && zsTodo.data.data && zsTodo.data.data[0] ? zsTodo.data.data[0] : null;
  check('A-16', '待办：ZHANGSAN 待办列表 1 条（节点 Leader，处理人 ZHANGSAN）', zsTodo.data && zsTodo.data.state === 'S' && zsTodo.data.count === 1 && zsTask && zsTask.nodeId === 'Leader' && zsTask.assignee === 'ZHANGSAN' && zsTask.busKey === busA, zsTask ? `taskId=${zsTask.taskId} node=${zsTask.nodeName}(${zsTask.nodeId}) assignee=${zsTask.assignee}` : zsTodo.text.slice(0, 200));
  if (!zsTask) throw new Error('ZHANGSAN 待办为空，无法继续');
  const taskA = String(zsTask.taskId);

  const infoA = await zhangsan.get(`/restOperate/procInstInfo?${qs({ procInstId: instAId })}`);
  const infoAData = infoA.data && infoA.data.data ? infoA.data.data : null;
  check('A-17', '待办详情：GET /restOperate/procInstInfo 返回实例（业务单号/当前节点/处理人）', infoA.data && infoA.data.state === 'S' && infoAData && String(infoAData.busKey) === busA && infoAData.currUser === 'ZHANGSAN', infoAData ? `busKey=${infoAData.busKey} curNode=${infoAData.curNode} currUser=${infoAData.currUser}` : infoA.text.slice(0, 160));

  const histA = await zhangsan.get(`/restOperate/findHistory?${qs({ procInstId: instAId })}`);
  const histAList = histA.data && Array.isArray(histA.data.data) ? histA.data.data : [];
  check('A-18', '审批历史：findHistory 至少有 提交工单 + 直线领导审批 两条', histA.data && histA.data.state === 'S' && histAList.length >= 2 && histAList.some((h) => h.nodeId === 'First') && histAList.some((h) => h.nodeId === 'Leader'), `count=${histAList.length} nodes=${histAList.map((h) => h.nodeId).join(',')}`);

  // ---- 分办（assign）：ZHANGSAN → WANGWU ----
  const assignRes = await zhangsan.post('/restOperate/assign', {
    form: { procInstId: instAId, taskId: taskA, userName: 'ZHANGSAN', variables: JSON.stringify({ comment: 'U-25 分办', nextUser: 'WANGWU' }) }
  });
  const zsTodoAfterAssign = await zhangsan.get(`/restOperate/todo?${qs({ userName: 'ZHANGSAN', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const wwwTodoAssign = await wangwu.get(`/restOperate/todo?${qs({ userName: 'WANGWU', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const wwwTask = wwwTodoAssign.data && wwwTodoAssign.data.data && wwwTodoAssign.data.data[0] ? wwwTodoAssign.data.data[0] : null;
  check('A-19', '加签·分办：ZHANGSAN→WANGWU，原处理人待办清空、WANGWU 待办出现同任务', assignRes.data && assignRes.data.state === 'S' && zsTodoAfterAssign.data && zsTodoAfterAssign.data.count === 0 && wwwTodoAssign.data && wwwTodoAssign.data.count === 1 && wwwTask && String(wwwTask.taskId) === taskA, `assign=${assignRes.data ? assignRes.data.state : assignRes.text.slice(0, 80)} zsCount=${zsTodoAfterAssign.data ? zsTodoAfterAssign.data.count : '?'} wwwCount=${wwwTodoAssign.data ? wwwTodoAssign.data.count : '?'}`);

  // ---- 委派（consult）：WANGWU → LISI（保留 owner）----
  const consultRes = await wangwu.post('/restOperate/consult', {
    form: { procInstId: instAId, taskId: taskA, userName: 'WANGWU', variables: JSON.stringify({ comment: 'U-25 委派', nextUser: 'LISI' }) }
  });
  const wwwTodoAfterConsult = await wangwu.get(`/restOperate/todo?${qs({ userName: 'WANGWU', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const lisiTodoConsult = await lisi.get(`/restOperate/todo?${qs({ userName: 'LISI', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const lisiTask = lisiTodoConsult.data && lisiTodoConsult.data.data && lisiTodoConsult.data.data[0] ? lisiTodoConsult.data.data[0] : null;
  check('A-20', '加签·委派：WANGWU→LISI，WANGWU 待办清空、LISI 待办出现同任务且保留 owner=WANGWU', consultRes.data && consultRes.data.state === 'S' && wwwTodoAfterConsult.data && wwwTodoAfterConsult.data.count === 0 && lisiTodoConsult.data && lisiTodoConsult.data.count === 1 && lisiTask && String(lisiTask.taskId) === taskA && lisiTask.owner === 'WANGWU', `consult=${consultRes.data ? consultRes.data.state : consultRes.text.slice(0, 80)} lisiCount=${lisiTodoConsult.data ? lisiTodoConsult.data.count : '?'} owner=${lisiTask ? lisiTask.owner : '?'}`);

  // ---- 委派完成（consultResolve）：被委派人 LISI 交回 owner WANGWU ----
  const resolveRes = await lisi.post('/restOperate/consultResolve', {
    form: { taskId: taskA, userName: 'LISI', variables: JSON.stringify({ comment: 'U-25 委派完成（交回原处理人）' }) }
  });
  const lisiTodoResolved = await lisi.get(`/restOperate/todo?${qs({ userName: 'LISI', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const wwwTodoResolved = await wangwu.get(`/restOperate/todo?${qs({ userName: 'WANGWU', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const wwwResolvedTask = wwwTodoResolved.data && wwwTodoResolved.data.data && wwwTodoResolved.data.data[0] ? wwwTodoResolved.data.data[0] : null;
  check('A-20b', '委派完成（consultResolve）：LISI 待办清空、任务交回 owner WANGWU', resolveRes.data && resolveRes.data.state === 'S' && lisiTodoResolved.data && lisiTodoResolved.data.count === 0 && wwwTodoResolved.data && wwwTodoResolved.data.count === 1 && wwwResolvedTask && String(wwwResolvedTask.taskId) === taskA, `resolve=${resolveRes.data ? resolveRes.data.state : resolveRes.text.slice(0, 80)} lisi=${lisiTodoResolved.data ? lisiTodoResolved.data.count : '?'} www=${wwwTodoResolved.data ? wwwTodoResolved.data.count : '?'}`);

  // ---- 转办（taskAssign）：WANGWU → ZHANGSAN ----
  const transferRes = await wangwu.post('/restOperate/taskAssign', { form: { procInstId: instAId, userToId: 'ZHANGSAN' } });
  const wwwTodoAfterTransfer = await wangwu.get(`/restOperate/todo?${qs({ userName: 'WANGWU', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const zsTodoAfterTransfer = await zhangsan.get(`/restOperate/todo?${qs({ userName: 'ZHANGSAN', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const zsTransferredTask = zsTodoAfterTransfer.data && zsTodoAfterTransfer.data.data && zsTodoAfterTransfer.data.data[0] ? zsTodoAfterTransfer.data.data[0] : null;
  check('A-21', '加签·转办：WANGWU→ZHANGSAN，WANGWU 待办清空、ZHANGSAN 待办出现同任务', transferRes.data && transferRes.data.state === 'S' && wwwTodoAfterTransfer.data && wwwTodoAfterTransfer.data.count === 0 && zsTodoAfterTransfer.data && zsTodoAfterTransfer.data.count === 1 && zsTransferredTask && String(zsTransferredTask.taskId) === taskA, `transfer=${transferRes.data ? transferRes.data.state : transferRes.text.slice(0, 80)} www=${wwwTodoAfterTransfer.data ? wwwTodoAfterTransfer.data.count : '?'} zs=${zsTodoAfterTransfer.data ? zsTodoAfterTransfer.data.count : '?'}`);

  // ---- 提交：ZHANGSAN 提交 Leader → Dept_Leader（nextUser=ADMIN）----
  const submitA1 = await zhangsan.post('/restOperate/submit', {
    form: { userName: 'ZHANGSAN', taskId: taskA, actDefId: 'Leader', destActDefId: 'Dept_Leader', variables: JSON.stringify({ action: 'Submit', skip: '1', nextUser: 'ADMIN', comment: 'U-25 转办后提交至部门领导审批' }) }
  });
  const submitA1Data = submitA1.data ? submitA1.data.data : null;
  check('A-22', '待办·提交：ZHANGSAN 提交 Leader → Dept_Leader（当前处理人 ADMIN）', submitA1.data && submitA1.data.state === 'S' && submitA1Data && submitA1Data.curNodeId === 'Dept_Leader' && submitA1Data.currUser === 'ADMIN', submitA1Data ? `curNode=${submitA1Data.curNode}(${submitA1Data.curNodeId}) currUser=${submitA1Data.currUser}` : submitA1.text.slice(0, 200));

  // 重复提交（同 taskId 重放）：存量 submitTo 对已不存在的任务返回 state=S 但 data=null、不写库；
  // 这里断言「无副作用」：响应无 data 且审批历史条数不变，ADMIN 侧仍只有一条 Dept_Leader 待办（见 A-25）
  const histBeforeReplay = await zhangsan.get(`/restOperate/findHistory?${qs({ procInstId: instAId })}`);
  const histCountBefore = histBeforeReplay.data && Array.isArray(histBeforeReplay.data.data) ? histBeforeReplay.data.data.length : -1;
  const replaySubmit = await zhangsan.post('/restOperate/submit', {
    form: { userName: 'ZHANGSAN', taskId: taskA, actDefId: 'Leader', destActDefId: 'Dept_Leader', variables: JSON.stringify({ action: 'Submit', skip: '1', nextUser: 'ADMIN', comment: 'U-25 重复提交' }) }
  });
  const histAfterReplay = await zhangsan.get(`/restOperate/findHistory?${qs({ procInstId: instAId })}`);
  const histCountAfter = histAfterReplay.data && Array.isArray(histAfterReplay.data.data) ? histAfterReplay.data.data.length : -2;
  const replayNoSideEffect = replaySubmit.data && (
    replaySubmit.data.state === 'F' ||
    (replaySubmit.data.state === 'S' && (replaySubmit.data.data === null || replaySubmit.data.data === undefined))
  ) && histCountBefore === histCountAfter && histCountBefore >= 3;
  check('A-23', '重复提交防护：已处理任务重放提交不产生副作用（存量 submitTo 对不存在任务返回空 data，不重复写库/不新增历史）', replayNoSideEffect, replaySubmit.data ? `state=${replaySubmit.data.state} data=${JSON.stringify(replaySubmit.data.data)} hist=${histCountBefore}->${histCountAfter}` : replaySubmit.text.slice(0, 160));

  // 已办：ZHANGSAN 已办列表出现实例 A
  const zsApproved = await zhangsan.get(`/api/my/approved?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  const zsApprovedRows = zsApproved.data && zsApproved.data.data ? zsApproved.data.data.list : [];
  check('A-24', '已办：ZHANGSAN 已办列表出现实例 A（当前节点 部门领导审批）', zsApprovedRows.some((r) => String(r.procInstId) === instAId), `total=${zsApproved.data && zsApproved.data.data ? zsApproved.data.data.total : '?'} rows=${zsApprovedRows.map((r) => r.procInstId).join(',')}`);

  // ADMIN 待办 → 提交至结束
  const adminTodoNow = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 10, busKey: busA } })}`);
  const adminTask = adminTodoNow.data && adminTodoNow.data.data ? adminTodoNow.data.data.find((t) => String(t.procInstId) === instAId) : null;
  check('A-25', 'ADMIN 待办出现实例 A 的 部门领导审批 任务', !!adminTask && adminTask.nodeId === 'Dept_Leader', adminTask ? `taskId=${adminTask.taskId}` : adminTodoNow.text.slice(0, 160));
  if (adminTask) {
    const submitEnd = await admin.post('/restOperate/submit', {
      form: { userName: 'ADMIN', taskId: String(adminTask.taskId), actDefId: 'Dept_Leader', destActDefId: 'End', variables: JSON.stringify({ action: 'Submit', skip: '1', comment: 'U-25 提交至结束' }) }
    });
    check('A-26', '待办·提交至结束：ADMIN 提交至 End → 流程结束', submitEnd.data && submitEnd.data.state === 'S' && submitEnd.data.data && (String(submitEnd.data.data.curNode).includes('已结束') || submitEnd.data.data.curNodeId === 'End'), submitEnd.data && submitEnd.data.data ? `curNode=${submitEnd.data.data.curNode} curNodeId=${submitEnd.data.data.curNodeId}` : submitEnd.text.slice(0, 160));
  } else {
    check('A-26', '待办·提交至结束', false, '未找到 ADMIN 的 Dept_Leader 任务');
  }
  const startedA = await admin.get(`/api/my/started?${qs({ busKey: busA, pageNum: 1, pageSize: 10 })}`);
  const startedARow = startedA.data && startedA.data.data ? startedA.data.data.list.find((r) => String(r.procInstId) === instAId) : null;
  check('A-27', '我的发起：实例 A 显示 已结束（runStat=0）', !!startedARow && String(startedARow.runStat) === '0', startedARow ? `runStat=${startedARow.runStat} curNode=${startedARow.curNode}` : startedA.text.slice(0, 160));

  /* ==================== 3. 实例 B：提交 → 已办撤回 → 发起终止 ==================== */
  const busB = `${BUS_PREFIX}B`;
  const startB = await admin.get(`/restOperate/startProc?${qs({ procDefId: PROC_KEY, busKey: busB, userName: 'ADMIN', variables: { nextUser: 'ADMIN', comment: 'U-25 实例B启动' } })}`);
  const instBId = startB.data && startB.data.data ? String(startB.data.data.procInstId) : null;
  state.instances.push({ busKey: busB, procInstId: instBId });
  check('B-01', '实例 B 启动并到达 Leader（ADMIN）', startB.data && startB.data.state === 'S' && !!instBId && startB.data.data.currUser === 'ADMIN', `procInstId=${instBId}`);

  const bTodo1 = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busB } })}`);
  const bTask1 = bTodo1.data && bTodo1.data.data ? bTodo1.data.data.find((t) => String(t.procInstId) === instBId) : null;
  check('B-02', '实例 B 待办：ADMIN 的 Leader 任务存在', !!bTask1, bTask1 ? `taskId=${bTask1.taskId}` : bTodo1.text.slice(0, 160));
  if (bTask1) {
    const submitB = await admin.post('/restOperate/submit', {
      form: { userName: 'ADMIN', taskId: String(bTask1.taskId), actDefId: 'Leader', destActDefId: 'Dept_Leader', variables: JSON.stringify({ action: 'Submit', skip: '1', nextUser: 'ADMIN', comment: 'U-25 实例B提交至部门审批' }) }
    });
    check('B-03', '实例 B 提交 Leader → Dept_Leader（ADMIN）', submitB.data && submitB.data.state === 'S' && submitB.data.data && submitB.data.data.curNodeId === 'Dept_Leader', submitB.data && submitB.data.data ? `curNode=${submitB.data.data.curNode} currUser=${submitB.data.data.currUser}` : submitB.text.slice(0, 160));
  } else {
    check('B-03', '实例 B 提交 Leader → Dept_Leader', false, '未找到 Leader 任务');
  }

  const bTodo2 = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busB } })}`);
  const bTask2 = bTodo2.data && bTodo2.data.data ? bTodo2.data.data.find((t) => String(t.procInstId) === instBId && t.nodeId === 'Dept_Leader') : null;
  const adminApprovedBeforeRecall = await admin.get(`/api/my/approved?${qs({ busKey: busB, pageNum: 1, pageSize: 10 })}`);
  const bApprovedRow = adminApprovedBeforeRecall.data && adminApprovedBeforeRecall.data.data ? adminApprovedBeforeRecall.data.data.list.find((r) => String(r.procInstId) === instBId) : null;
  check('B-04', '实例 B 已办列表出现（ADMIN 的 Leader 已办）', !!bApprovedRow, bApprovedRow ? `currNodeName=${bApprovedRow.currNodeName}` : adminApprovedBeforeRecall.text.slice(0, 200));

  if (bTask2) {
    const recallB = await admin.post('/restOperate/back', {
      form: { taskId: String(bTask2.taskId), nextNodeId: 'Leader', userName: 'ADMIN', variables: JSON.stringify({ action: 'Recall', comment: 'U-25 已办撤回至本人节点', nextUser: 'ADMIN' }) }
    });
    check('B-05', '已办撤回：ADMIN 撤回至本人 Leader 节点', recallB.data && recallB.data.state === 'S' && recallB.data.data && recallB.data.data.curNodeId === 'Leader' && recallB.data.data.currUser === 'ADMIN', recallB.data && recallB.data.data ? `curNode=${recallB.data.data.curNode} currUser=${recallB.data.data.currUser}` : recallB.text.slice(0, 200));
  } else {
    check('B-05', '已办撤回', false, '未找到 Dept_Leader 任务');
  }

  const terminateB = await admin.post('/api/my/terminate', { json: { procInstId: instBId, comment: 'U-25 实例B清理终止' } });
  check('B-06', '发起终止：POST /api/my/terminate 返回 true', terminateB.data && terminateB.data.code === 0 && terminateB.data.data === true, terminateB.text.slice(0, 160));
  const startedBAfter = await admin.get(`/api/my/started?${qs({ busKey: busB, pageNum: 1, pageSize: 10 })}`);
  const startedBRow = startedBAfter.data && startedBAfter.data.data ? startedBAfter.data.data.list.find((r) => String(r.procInstId) === instBId) : null;
  check('B-07', '终止后我的发起：实例 B runStat=0', !!startedBRow && String(startedBRow.runStat) === '0', startedBRow ? `runStat=${startedBRow.runStat} curNode=${startedBRow.curNode}` : startedBAfter.text.slice(0, 160));

  /* ==================== 4. 实例 C：回退 → 提交 → 发起撤回 → 终止 ==================== */
  const busC = `${BUS_PREFIX}C`;
  const startC = await admin.get(`/restOperate/startProc?${qs({ procDefId: PROC_KEY, busKey: busC, userName: 'ADMIN', variables: { nextUser: 'ADMIN', comment: 'U-25 实例C启动' } })}`);
  const instCId = startC.data && startC.data.data ? String(startC.data.data.procInstId) : null;
  state.instances.push({ busKey: busC, procInstId: instCId });
  check('C-01', '实例 C 启动并到达 Leader（ADMIN）', startC.data && startC.data.state === 'S' && !!instCId && startC.data.data.currUser === 'ADMIN', `procInstId=${instCId}`);

  const cTodo1 = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busC } })}`);
  const cTask1 = cTodo1.data && cTodo1.data.data ? cTodo1.data.data.find((t) => String(t.procInstId) === instCId) : null;
  check('C-02', '实例 C 待办：Leader 任务存在', !!cTask1, cTask1 ? `taskId=${cTask1.taskId}` : cTodo1.text.slice(0, 160));
  if (cTask1) {
    const preNodes = await admin.get(`/restOperate/getPreNodeInfo?${qs({ taskId: String(cTask1.taskId) })}`);
    const preList = preNodes.data && Array.isArray(preNodes.data.data) ? preNodes.data.data : [];
    check('C-03', '回退候选节点查询：getPreNodeInfo 含 First（提交工单）', preNodes.data && preNodes.data.state === 'S' && preList.some((n) => n.nodeId === 'First'), `nodes=${preList.map((n) => n.nodeId).join(',')}`);

    const backC = await admin.post('/restOperate/back', {
      form: { taskId: String(cTask1.taskId), nextNodeId: 'First', userName: 'ADMIN', variables: JSON.stringify({ comment: 'U-25 待办回退至提交工单', nextUser: 'ADMIN' }) }
    });
    check('C-04', '待办·回退：Leader 回退至 First（当前处理人 ADMIN）', backC.data && backC.data.state === 'S' && backC.data.data && backC.data.data.curNodeId === 'First' && backC.data.data.currUser === 'ADMIN', backC.data && backC.data.data ? `curNode=${backC.data.data.curNode}(${backC.data.data.curNodeId}) currUser=${backC.data.data.currUser}` : backC.text.slice(0, 200));
  } else {
    check('C-03', '回退候选节点查询', false, '未找到 Leader 任务');
    check('C-04', '待办·回退', false, '未找到 Leader 任务');
  }

  const cTodo2 = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busC } })}`);
  const cTask2 = cTodo2.data && cTodo2.data.data ? cTodo2.data.data.find((t) => String(t.procInstId) === instCId && t.nodeId === 'First') : null;
  check('C-05', '回退后待办：ADMIN 出现 First（提交工单）任务', !!cTask2, cTask2 ? `taskId=${cTask2.taskId}` : cTodo2.text.slice(0, 160));
  if (cTask2) {
    // 重新提交回 Leader，然后发起人撤回至 First
    const submitC = await admin.post('/restOperate/submit', {
      form: { userName: 'ADMIN', taskId: String(cTask2.taskId), actDefId: 'First', destActDefId: 'Leader', variables: JSON.stringify({ action: 'Submit', skip: '1', nextUser: 'ADMIN', comment: 'U-25 回退后重新提交' }) }
    });
    check('C-06', '回退后重新提交：First → Leader', submitC.data && submitC.data.state === 'S' && submitC.data.data && submitC.data.data.curNodeId === 'Leader', submitC.data && submitC.data.data ? `curNode=${submitC.data.data.curNode} currUser=${submitC.data.data.currUser}` : submitC.text.slice(0, 160));

    const cTodo3 = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busC } })}`);
    const cTask3 = cTodo3.data && cTodo3.data.data ? cTodo3.data.data.find((t) => String(t.procInstId) === instCId && t.nodeId === 'Leader') : null;
    if (cTask3) {
      const recallC = await admin.post('/restOperate/back', {
        form: { taskId: String(cTask3.taskId), nextNodeId: 'First', userName: 'ADMIN', variables: JSON.stringify({ action: 'Recall', comment: 'U-25 发起人撤回至提交工单', nextUser: 'ADMIN' }) }
      });
      check('C-07', '我的发起·撤回：ADMIN 撤回运行中实例至 First', recallC.data && recallC.data.state === 'S' && recallC.data.data && recallC.data.data.curNodeId === 'First' && recallC.data.data.currUser === 'ADMIN', recallC.data && recallC.data.data ? `curNode=${recallC.data.data.curNode}(${recallC.data.data.curNodeId}) currUser=${recallC.data.data.currUser}` : recallC.text.slice(0, 200));
    } else {
      check('C-07', '我的发起·撤回', false, '未找到 Leader 任务');
    }
  } else {
    check('C-06', '回退后重新提交', false, '未找到 First 任务');
    check('C-07', '我的发起·撤回', false, '未找到 First 任务');
  }

  const terminateC = await admin.post('/api/my/terminate', { json: { procInstId: instCId, comment: 'U-25 实例C清理终止' } });
  check('C-08', '实例 C 终止（POST /api/my/terminate）', terminateC.data && terminateC.data.code === 0 && terminateC.data.data === true, terminateC.text.slice(0, 160));
  const cTodoAfter = await admin.get(`/restOperate/todo?${qs({ userName: 'ADMIN', variables: { pageNo: 1, pageSize: 20, busKey: busC } })}`);
  check('C-09', '实例 C 终止后待办清空', cTodoAfter.data && cTodoAfter.data.count === 0, cTodoAfter.text.slice(0, 160));

  /* ==================== 5. 会话过期 / 未登录 ==================== */
  const anonRead = await admin.request(`/api/my/read-todo?pageNum=1&pageSize=10`, { rawCookie: '' });
  check('S-02', '未登录访问 /api/my/read-todo → 302 跳登录（会话保护）', anonRead.status === 302, `status=${anonRead.status} location=${anonRead.location}`);
  const badSession = await admin.request(`/api/my/read-todo?pageNum=1&pageSize=10`, { rawCookie: 'INVALID_SESSION_U25' });
  check('S-03', '会话失效（无效 JSESSIONID）访问 /api/my/read-todo → 302 跳登录', badSession.status === 302, `status=${badSession.status} location=${badSession.location}`);
  const anonTerminate = await admin.request('/api/my/terminate', { method: 'POST', json: { procInstId: instAId, comment: 'x' }, rawCookie: '' });
  check('S-04', '未登录调用 POST /api/my/terminate 被拒（302 或 code=1002）', anonTerminate.status === 302 || (anonTerminate.data && anonTerminate.data.code === 1002), `status=${anonTerminate.status} body=${anonTerminate.text.slice(0, 120)}`);
} catch (err) {
  check('ERR', '脚本执行异常', false, err && err.message ? err.message : String(err));
} finally {
  fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2));
  const passed = results.filter((r) => r.ok).length;
  const failed = results.length - passed;
  console.log(`\nSUMMARY | total=${results.length} passed=${passed} failed=${failed}`);
  console.log(`STATE_FILE=${STATE_FILE}`);
  console.log(JSON.stringify(state));
  if (failed > 0) process.exitCode = 1;
}