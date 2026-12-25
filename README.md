# lo-bpm — BPM 流程平台工程

> 版本：v1.23　|　日期：2026-12-21
> 本目录是 BPM 流程平台前后端拆分改造的**文档与工程总入口**。

---

## 一、工程结构

```
lo-bpm/
├── README.md                                # 本文档（总索引）
├── AGENT.md                                 # 工作区级 AI 入口（已填充）
├── docs/                                    # 【文档】分类见 docs/README.md（文档门户）
│   ├── README.md                            # 文档门户：分类、状态、待补清单
│   ├── 使用手册/                             # 对外：给业务/管理员看的
│   │   └── 系统全局功能说明书.md
│   ├── 集成开发/                             # 对外：给接入方研发看的
│   │   ├── 四期独立服务接入指南.md
│   │   ├── 接口文档-分类版.md
│   │   └── 接口规范/                         # openapi + 身份/治理/可观测规范
│   ├── 部署运维/                             # 对外：给运维/DBA 看的
│   │   ├── 生产部署配置说明.md
│   │   ├── 环境配置与切换说明.md
│   │   └── 数据库脚本/flowable7/              # 引擎建表脚本（可选手工执行）
│   ├── 研发内部/                             # 对内：PRD、各期计划、方案、测试报告
│   └── 归档/                                # 已过期/被取代/原型 demo（只读留档）
├── deploy/                                  # 【生产部署产物】Nginx 同域反代 / 环境变量模板 / systemd
│   ├── nginx/bpm-vue3.conf             # 生产 Nginx 配置（已 nginx -t 校验）
│   ├── bpm-api.env.example             # 生产环境变量模板（PROD_* 占位符）
│   ├── systemd/bpm-api.service         # systemd 单元模板
│   └── README.md
├── bpm-api/                            # 【后端工程】
│   ├── AGENTS.md                            # AI 入口（通用）
│   ├── CLAUDE.md                            # AI 入口（Claude Code）
│   ├── .trae/rules/alibaba-java.md          # AI 入口（Trae）
│   ├── .ai-rules/                           # 阿里巴巴 Java 开发手册（黄山版）规约体系
│   │   ├── dev-standard.md                  # 编码强制规范
│   │   ├── report-template.md               # 审查报告模板
│   │   ├── review/                          # 6 个主题规约细则
│   │   └── scan.py                          # 启发式预扫描脚本
│   ├── src/main/resources/
│   │   ├── application.yml                  # 公共配置（凭证占位符化）
│   │   └── application-{dev,test,prod}.yml  # 三环境 profile
│   └── docs/
│       └── AI技术契约.md                     # 后端 AI 技术契约
└── bpm-vue3/                           # 【前端工程】
│   ├── AGENTS.md                            # AI 入口
│   ├── .cursorrules                         # AI 编码规则（awesome-cursorrules 风格）
│   ├── .env.{development,test,production}   # 三环境配置（标题/代理开关/代理目标）
│   └── docs/
│       └── AI技术契约.md                     # 前端 AI 技术契约
```

---

## 二、文档导航（按需阅读）

| 你的角色/目的 | 先读 |
|---|---|
| **不知道文档在哪 / 想先看全局分类** | `docs/README.md`（文档门户：分类、状态、待补清单、维护规则） |
| 想了解工程现状与拆分依据 | `docs/研发内部/activitiservice-工程理解与前后端拆分分析.md` |
| 想知道要做什么、验收标准 | `docs/研发内部/PRD.md` |
| 想知道进度、领任务、更新状态 | `docs/研发内部/开发计划与进度追踪.md` |
| 想知道二期做了什么（任务管理：U-01~U-18、U-20~U-26 **已全部完成并通过验收**，含待阅/已阅；三期设计器重构待开工） | `docs/研发内部/二期开发计划.md`（v3.28，含验收结论） |
| 后端 AI 编码 | `bpm-api/AGENTS.md`（或 `CLAUDE.md`/`.trae/rules/`）→ `bpm-api/docs/AI技术契约.md` → `.ai-rules/` |
| 前端 AI 编码 | `bpm-vue3/AGENTS.md` → `.cursorrules` → `docs/AI技术契约.md` |
| 部署到生产 | `deploy/README.md` + `deploy/nginx/bpm-vue3.conf` + `docs/部署运维/生产部署配置说明.md`（Nginx 反代）+ `docs/部署运维/环境配置与切换说明.md`（环境切换/凭证注入/发布清单） |
| 写测试说明 | `docs/研发内部/测试规范与说明.md`（模板在第二节） |
| 查看 Flowable 7.2 升级 POC 结论 | `docs/研发内部/测试/B-10-Flowable7-POC验证报告.md`（POC 工程已于清理中移除，结论以报告为准） |
| 查看 B-01 鉴权与租户底座验证结果 | `docs/研发内部/测试/B-01-鉴权与租户底座测试报告.md` + `docs/归档/sql/B-01-auth-tenant.sql` |
| 查看 B-02 参与者解析 SPI 验证结果 | `docs/研发内部/测试/B-02-参与者解析SPI测试报告.md` + `docs/集成开发/接口规范/外部身份查询接口规范.md` + `docs/归档/sql/B-02-identity.sql` |
| 查看 B-03 签批语义验证结果 | `docs/研发内部/测试/B-03-签批语义测试报告.md` |
| 查看 B-04~B-07 验证结果 | `docs/研发内部/测试/B-04-超时引擎与自动通过测试报告.md`、`B-05-事件通知与外部调用治理测试报告.md`、`B-06-流程定义治理测试报告.md`、`B-07-并发幂等与多节点安全测试报告.md` |
| 查看 B-08 双库迁移验证结果 | `docs/研发内部/测试/B-08-MySQL与PG兼容及迁移框架测试报告.md` + `bpm-api/src/main/resources/db/migration/{mysql,postgresql}/` |
| 查看 B-09 可观测性与运维诊断 | `docs/研发内部/测试/B-09-可观测性与运维诊断测试报告.md` + `docs/集成开发/接口规范/可观测性与告警规则草案.md` |

---

## 三、核心决策速览

| 决策 | 结论 |
|---|---|
| 前端技术栈 | Vue3 + TypeScript + Naive UI + Vite + Pinia |
| 后端 | 原 `activitiservice` 逻辑/接口整体保留，仅最小新增 JSON 接口 |
| 流程设计器 | 方案 A：iframe 嵌入旧设计器（三态），本期不重写 |
| 登录 | 沿用现有 Session + 同域反代部署；**不引入 JWT** |
| formKey 规则 | 暂时不动（旧设计器承担） |
| 外部集成 | 保留后端接口，前端先不做 |
| 代码规范 | 后端 alibaba-java 黄山版；前端 awesome-cursorrules 风格 |

---

## 四、开发工作流（约定）

1. 从 `docs/研发内部/开发计划与进度追踪.md` 领取任务（标记 🟨 进行中）。
2. 按对应工程的 `AGENTS.md` 读取 AI 契约，编写代码。
3. 编写测试，按 `docs/研发内部/测试规范与说明.md` 模板产出测试说明，归档到 `docs/研发内部/测试/`。
4. 完成后更新进度看板（状态 ✅、测试状态 ✅、负责人、日期）。
5. 全量联调通过后进行生产部署验证（见 `docs/部署运维/生产部署配置说明.md`）。

---

## 五、变更记录

| 日期 | 版本 | 变更内容 |
|---|---|---|
| 2026-12-14 | v1.0 | 建立文档体系：PRD / 开发计划 / 部署说明 / 测试规范 / 前后端 AI 契约 |
| 2026-12-14 | v1.1 | 补充前后端多环境配置（凭证占位符化）与《环境配置与切换说明》 |
| 2026-12-15 | v1.2 | T-05 登录页+Pinia 登录态、T-06 JSON 列表接口（`/api/models`、`/api/proc-insts`）完成并归档测试；前端 `types.ts` 补齐列表类型 |
| 2026-12-16 | v1.3 | 28/28 任务全部完成（P2 定义管理、P3 设计器三态、P4 实例管理、P5 生产部署/全量联调/验收）；新增 `deploy/` 部署产物与 `docs/研发内部/接口对照表.md`；验收报告见 `docs/研发内部/测试/T-28-验收报告.md` |
| 2026-12-16 | v1.4 | 新增 `docs/研发内部/二期开发计划.md`：明确 OUT-01~OUT-12 范围外事项与 U-01~U-21 四阶段二期计划（上线收口/缺陷与安全/流程办理前端/按需后台与长期演进） |
| 2026-12-16 | v1.5 | 二期计划改版 v2.0：聚焦「任务管理」一级菜单（我的发起/我的待办/我的已办/我的待阅/我的已阅）与流程操作（启动/终止/撤回/提交/回退/加签/已办撤回），U-01~U-19；其余事项全部后移 |
| 2026-12-17 | v1.6 | 二期第 1~3 步完成：U-01 菜单路由、U-02 任务接口适配层、U-03 任务公共组件与类型；前端全量 40 文件 369 用例通过，测试说明归档 `docs/研发内部/测试/二期/`，下一步 U-04 我的待办列表 |
| 2026-12-17 | v1.7 | 二期第 4 步 U-04 完成：我的待办真实列表页（useTaskTodo + Todo.vue，业务单号筛选/分页/刷新/代理标记），真实联调 `/restOperate/todo`，24 用例单测通过，下一步 U-05 提交 |
| 2026-12-17 | v1.8 | 二期第 5 步 U-05 完成：待办「提交」（useTaskSubmit + 操作列按钮/复用 ApprovalModal，16 用例单测）；dev 登录页预填默认账号 ADMIN/admin（仅 DEV 生效，方便测试） |
| 2026-12-18 | v1.9 | 二期第 6~8 步 U-06/U-07/U-08 完成：待办「回退」（useTaskBack + 回退弹窗）、「加签」（useTaskReassign + ReassignModal，分办/委派/转办，不含多人并行会签；后端新增 `GET /api/my/users`）、「详情」（useTaskDetail + 详情抽屉/审批历史/轨迹提示）；前端 48 文件 456 用例、typecheck/lint/build 与后端 6 条 JUnit 通过，真实实例走通并归档测试说明 |
| 2026-12-18 | v1.10 | 二期第 11~14 步 U-11~U-14（我的发起）完成（U-09/U-10 暂缓）：后端新增 `GET /api/my/started`、`GET /api/process-defs`、`POST /api/my/terminate`（26 条 JUnit 通过）；前端 `Started.vue` 真实列表页 + 启动（`StartProcModal`，动态变量键值对）/终止（`ConfirmOpinionModal`）/撤回（`useStartedRecall` + `recallTask`）接入；真实数据验证数据隔离、启动 27501、终止 22533、撤回 27501 并清理；前端 55 文件 541 用例、typecheck/lint/build 通过；测试说明归档 `docs/研发内部/测试/二期/U-11~U-14` |
| 2026-12-18 | v1.11 | 二期第 9~10 步 U-09/U-10（我的已办：列表/详情/撤回）完成：新增 `GET /api/my/approved`（排除 First、status+busKey 筛选、分页）+ `Done.vue`/`useDoneList`/`useDoneRecall`；真实实例 32501 验证撤回至本人 Leader 节点并清理；新增 `/api/**` SQL 兼容 MySQL 8 / PostgreSQL（`DB_TYPE` + `application-{mysql,pgsql}.yml`，pom 加 PG 驱动）；前端 59 文件 617 用例、后端 35 JUnit、typecheck/lint/build 通过；测试说明归档 `docs/研发内部/测试/二期/U-09`/`U-10`/`补充-多数据库兼容` |
| 2026-12-18 | v1.12 | 首页工作台 U-18 完成：新增 `GET /api/home/summary`（统计 + 超时待办 Top5 + 4 张图表一次返回）+ 前端 `src/api/home.ts`/`useHomeSummary.ts`/`HomeChart.vue`（ECharts 按需引入）/重写 `Home/index.vue`；超时只看设计器节点到期日期 `DUE_DATE_`，未配置不算超时、不建配置表；真实数据验证统计口径、权限与模拟到期任务并清理；前端 63 文件 640 用例、后端 48 JUnit、typecheck/lint/build 通过；测试说明 `docs/研发内部/测试/二期/U-18-首页工作台.md` |
| 2026-12-18 | v1.13 | 深色玻璃拟态视觉改造 U-20 完成（口径 C-21~C-27）：参考外部设计稿 `mcn3j5qbftsp.doubao.link/app/app_17m7fgez9f3` 拆解其视觉规格后按 B 方案落地——后端 `GET /api/home/summary` 的 `counts` 补 `runningInstances`/`timeoutTotal` 两个 count（3 条 JUnit）；前端新建 `src/theme/dark.ts` 全站暗色主题 + 29 处硬编码色 token 化，重写 `Home/index.vue`（Hero 横幅 + 6 KPI 卡 + 超时列表卡 + col-8/col-4 非对称栅格 + 图标快捷入口）、`HomeChart.vue` 暗色图表配色并修复异步数据下 ECharts 未初始化；本期不做 AI 洞察/趋势 sparkline/顶栏搜索通知/设计器样式；前端 63 文件 642 用例、后端 100 JUnit、typecheck/lint/build 通过；测试说明 `docs/研发内部/测试/二期/U-20-视觉改造.md` |
| 2026-12-18 | v1.14 | 全局视图偏好保持 U-21 完成（口径 C-28）：修复首页「查看全局超时待办（仅管理员可见）」开关跳转其他页面再返回后复位的问题——根因是 `scope` 为组件级 `ref`（用户偏好被当成页面状态）；改为新建 `src/stores/home.ts` 以 Pinia 单例承载并持久化到 `localStorage`，登出时经 `auth.reset()` 清除偏好，`useHomeSummary` 增加越权自动降级；后端无改动。前端 64 文件 655 用例、typecheck/lint/build 通过；测试说明 `docs/研发内部/测试/二期/U-21-全局视图偏好保持.md` |
| 2026-12-18 | v1.15 | 驾驶舱改名与角色展示 U-22 完成（口径 C-29）：一级菜单「首页」改名「驾驶舱」（侧栏/面包屑/路由标题/副标题同步，路径 /home 不变）；Hero 右上角「用户名头像」改为「当前角色 + 角色名」，角色由管理员白名单（canViewAll）推导，文案「管理员 / 普通用户」，后端零改动；前端 64 文件 658 用例、typecheck/lint/build 通过；测试说明 `docs/研发内部/测试/二期/U-22-驾驶舱改名与角色展示.md` |
| 2026-12-19 | v1.16 | **U-23 超时列表并排重排 + U-24 超时统计一致性修复完成**：U-23 将「超时待办 Top5」由通栏改为图表区第一行的第三列，与业务系统分布、超时节点分布三列并排（≤1200px 两列、≤768px 单列），条目重排为「序号圆标 + 三行信息」，ECharts 数值轴加整数刻度；U-24 按用户确认口径「KPI 显示全量总数、列表标注共 N 条」修复统计与列表对不上——后端改为一次查询派生 KPI/节点图/Top5（移除独立 COUNT SQL，按 taskId 防 JOIN 扇出），前端修复范围切换竞态并加统计量下限兜底，列表加「共 N 条」角标、节点图标「全量 N 条」；实测 `scope=all` 从「9/5/5」变为「9/5/9」，CDP 15/15 通过；前端 65 文件 676 用例、后端 13/13 单测、typecheck/lint/build 通过；测试说明 `docs/研发内部/测试/二期/U-23-超时列表并排重排.md`、`U-24-超时统计一致性修复.md` |
| 2026-12-19 | v1.17 | 二期收口：U-25 全链路联调（临时流程 + 3 实例 53/53，数据清理回基线）、U-26 收尾验收（前端 67 文件/700 用例 + typecheck/lint/build、后端 22 类/131 用例、CDP 走查 17/17，截图 6 张）；补齐 U-15b/U-15c/U-16/U-17/U-25/U-26 测试说明；`二期开发计划.md` v3.28 新增第七章验收结论；待阅/已阅按 C-38 不建配置表、运行时读流程定义节点属性 |
| 2026-12-21 | v1.18 | 清理冗余目录与文件：移除已复制到 `bpm-api` 的原参考工程 `activitiservice/`（499/510 文件一致，11 个为改造差异），删除临时浏览器配置 `.workbuddy/chrome-u24`、历史日志目录 `log/`、`bpm-api/activitiLog/`、`bpm-api/log/`、`bpm-api/run-logs/` 与遗留 `.miora` 文件；同步更新工作区结构说明 |
| 2026-12-21 | v1.19 | **B-10 Flowable 7.2 兼容 POC 完成**：新增独立工程 `poc/flowable7-poc/`（JDK17 + Spring Boot 3.5.16 + Flowable 7.2.0），H2 6/6、MySQL8 1/1、嵌入式 PostgreSQL 17.12 1/1 通过；新增报告 `docs/研发内部/测试/B-10-Flowable7-POC验证报告.md`；同步三期计划 v2.5、四期计划 v1.3（Q-16~Q-18 版本锁定与实施清单）、进度追踪 v1.40 |
| 2026-12-21 | v1.20 | **B-01 鉴权与租户底座完成**：新增 `docs/归档/sql/B-01-auth-tenant.sql`（MySQL8/PG 双库三表）与业务系统/Token/审计实现；`/api/v1/**` 强制 Bearer、`/restOperate/**` 按 `AUTH_MODE=off/shadow/enforce` 灰度、`/api/admin/**` Session+管理员白名单返回 JSON 401/403；单测 43/43、bpm-api 全量回归 216/216、双库 DDL 与真实 HTTP 三模式 26 项全通过；新增报告 `docs/研发内部/测试/B-01-鉴权与租户底座测试报告.md`；同步接口表 v2.0、三期计划 v2.6、进度追踪 v1.41（P6 2/10） |
| 2026-12-21 | v1.21 | **B-02 参与者解析 SPI 完成**：新增外部身份接口规范 v1.0、docs/归档/sql/B-02-identity.sql、HTTP 适配/解析管线/Caffeine 缓存/熔断降级/空策略/配置加密/解析日志与 3 个接口；单测 44/44、全量回归 260/260、MySQL8 DDL 幂等通过；新增报告 docs/研发内部/测试/B-02-参与者解析SPI测试报告.md；同步接口表 v2.1、三期计划 v2.7、进度追踪 v1.42（P6 3/10） |
| 2026-12-21 | v1.22 | **B-03 签批语义完成**：新增去重、相邻重复审批人 keep/skip/merge、多实例 ll/any/count/ratio 与驳回条件、自动通过护栏/系统意见/审计、4 个签批语义接口与设计器「签批语义」属性面板；后端单测 25/25、全量回归 285/285、前端组件测试 3/3、typecheck 通过；新增报告 docs/研发内部/测试/B-03-签批语义测试报告.md；同步接口表 v2.2、三期计划 v2.8、进度追踪 v1.43（P6 4/10） |
| 2026-12-21 | v1.23 | **三期 P6 全部完成（10/10）**：B-04 超时引擎、B-05 事件通知治理、B-06 流程定义治理、B-07 并发幂等、B-08 Flyway+MySQL/PG 双库迁移、B-09 Actuator/Prometheus/Trace/运维诊断接口均通过测试并归档报告；后端全量回归 328/328，真实 HTTP 8889 验证通过；接口对照表 v2.5、三期计划 v2.10、进度 v1.44 |

