# U-17 我的已阅页面与首页待阅 KPI — 测试说明

> 日期：2026-12-19　|　口径：C-38（配置运行时读取）、已阅列表只读、首页 KPI 接真实未阅数（去掉「待开通」）

## 一、测试范围

已阅列表页 `ReadDone.vue`、首页「我的待阅」KPI 接真实 `counts.readTodo`（后端 `countReadTodo` + 前端 `Home/index.vue`），含单测与浏览器走查。

## 二、实现要点

- **`views/TaskManage/ReadDone.vue`**：`useReadList('done')` 调 `GET /api/my/read-done`；只读 8 列（标题 / 业务单号 / 来源节点 / 知会来源 tag / 触发人 / 生成时间 / 已阅时间 / 操作详情），无勾选列、无批量工具栏；筛选区同待阅（来源下拉 + 业务单号 + 查询/重置）；空态「暂无已阅的记录」；详情复用 `TaskDetailDrawer`（按 `procInstId` 查，含审批历史与轨迹入口）。
- **首页待阅 KPI**：后端 `ApiHomeServiceImpl` 的 `counts.setReadTodo(apiHomeMapper.countReadTodo(user))` → `ApiHomeMapper.xml` 的 `countReadTodo`：`select count(*) from act_cu_read_record where read_flag='N' and upper(receiver)=upper(#{loginUser})`。前端 `Home/index.vue`：`statCards` 中 `read-todo` 的 `value` 由 `null` 改为 `counts.readTodo ?? 0`；KPI 渲染去掉 `value === null ? '待开通' : value` 分支；快捷入口副标题改为「知会 / 标记已阅」「阅读记录」。`HomeCounts.readTodo` 类型保持。
- **`Home/index.test.ts`**：更新原「待开通」断言为真实数字 `0`，新增用例验证 `counts.readTodo: 5` 时 KPI 显示 `5`（并复位夹具）。

## 三、新增/修改文件

| 类型 | 文件 |
|---|---|
| 前端重写 | `src/views/TaskManage/ReadDone.vue`、`ReadDone.test.ts`（5 例，原为 12-17 占位页） |
| 前端修改 | `src/views/Home/index.vue`（KPI 接真实 `counts.readTodo`、去掉「待开通」与占位文案/注释）、`Home/index.test.ts`（+1 例、改 1 处断言） |
| 前端共用 | `src/composables/useReadList.ts`（U-16 已建，`mode='done'` 复用） |
| 后端（既有） | `ApiHomeServiceImpl.countReadTodo(user)`、`ApiHomeMapper.countReadTodo`（U-18 已接入，U-17 起有真实数据来源） |

## 四、测试用例与结果

### 4.1 ReadDone.test.ts（5/5 通过）

| 编号 | 场景 | 结果 |
|---|---|---|
| D-01 | 首屏挂载触发 `load`；标题「我的已阅」与空态文案「暂无已阅的记录」 | 通过 |
| D-02 | 只读列：无勾选列、含「已阅时间」列、无工具栏按钮 | 通过 |
| D-03 | 已阅时间列渲染截断到秒，空值显示 `-` | 通过 |
| D-04 | 详情按 `procInstId` 打开抽屉（参数不含 `taskId`） | 通过 |
| D-05 | 加载失败文案透传到列表壳错误态 | 通过 |

### 4.2 首页相关（Home/index.test.ts 12/12 通过，其中 U-17 相关 2 条）

| 编号 | 场景 | 结果 |
|---|---|---|
| H-01 | 首页统计卡：`[data-stat="read-todo"] .kpi-num` 在 `readTodo: 0` 时显示 `0`（不再显示「待开通」） | 通过 |
| H-02 | `counts.readTodo: 5` 时 KPI 显示 `5` | 通过 |

### 4.3 真实接口与浏览器走查（U-25 / CDP `cdp_u26.mjs`）

| 编号 | 场景 | 实际 | 结果 |
|---|---|---|---|
| R-01 | `GET /api/home/summary`（LISI，标记前/后） | `counts.readTodo`：1 → 0 | ✅ |
| C-01 | LISI 首页 KPI（有 1 条未阅） | `[data-stat="read-todo"]` 标签「我的待阅」、数值 `1`，页面无「待开通」文案；截图 `U-26-首页待阅KPI.png` | ✅ |
| C-02 | LISI 首页 KPI（标记已阅后） | 数值 `0` | ✅ |
| C-03 | LISI 打开 `/task/read-done` | 出现已阅行（业务单号、来源节点、指定人员、已阅时间有值、操作「详情」）；截图 `U-26-我的已阅-LISI.png` | ✅ |
| C-04 | 已阅行点「详情」 | 打开流程详情抽屉，含业务单号字段与审批历史时间线（≥2 条）；截图 `U-26-已阅详情抽屉.png` | ✅ |
| C-05 | ADMIN 打开 `/task/read-done`（无已阅数据） | 标题「我的已阅」+ 空态「暂无已阅的记录」，无错误态 | ✅ |

## 五、已知问题

- 首页 `counts.readTodo` 为当前登录人未阅数（不随全局范围切换）；`scope=all` 时该卡仍显示本人未阅数（与「我的待办/我的发起/我的已办」一致）。
- 已阅行详情只读展示 `procInstInfo` + `findHistory`，不提供撤回/终止等操作。

## 六、结论

✅ U-17 完成：`ReadDone.vue` 接入已阅列表与详情；首页待阅 KPI 接真实未阅数并移除「待开通」；单测 5 + 2 条通过，真实接口与浏览器走查通过。