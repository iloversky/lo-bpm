# Q-18 Flowable 升级回归与验收报告

> 日期：2026-12-21　|　范围：Q-16（JDK17 + Spring Boot 3.5.16）、Q-17（Flowable 7.2.0 迁移适配）、Q-18（升级回归）  
> 结论：✅ 通过（后端 343/343、前端 728/728、浏览器 E2E 13/13、MySQL 8 与 PostgreSQL 17 双库验证通过）

## 1. 基线与改造摘要

| 项 | 升级前 | 升级后 |
|---|---|---|
| JDK / Spring Boot | JDK8 / Boot 2.x | JDK 17.0.20 / Spring Boot 3.5.16（Jakarta） |
| 流程引擎 | Activiti 5.22 | Flowable 7.2.0 |
| 引擎数据库 | 业务库同库 `ACT_*`（版本 5.22.0.0） | MySQL 独立库 `flowable7`；PG 同库独立 schema `flowable7`（7.2.0.2） |
| BPMN 扩展命名空间 | `activiti:` | `flowable:`（前端 `engine.ts` 单点切换，属性面板统一 `engineTypeName`） |
| 引擎适配层 | 无 | `com.cxt.engine.WorkflowEngine` + `FlowableWorkflowEngine` |
| 业务 Mapper 跨库 SQL | 直接查询 `ACT_*` | 审计并显式限定 `flowable7.ACT_*`（9 个 Mapper XML + `ProcInstMapper` 注解） |

关键修复：
1. `FlowableEngineConfig` 显式装配业务库 `@Primary` 数据源/事务与 Flowable 独立数据源/事务，支持 `flowable.database-catalog`（MySQL）与 `flowable.database-schema`（PG）。
2. MySQL JDBC 固化 `nullCatalogMeansCurrent=true`，Flowable `database-catalog=flowable7`，避免 MySQL Connector/J 9 误判旧库 ACT 表导致升级路径失败。
3. 业务 Mapper 引擎表统一加 `flowable7.` 前缀；MySQL 跨库、PG 跨 schema 均可执行。
4. 抽取 MySQL / PostgreSQL 两份 Flowable 7.2.0 全量建表脚本（`docs/部署运维/数据库脚本/flowable7/`），生产可设 `FLOWABLE_SCHEMA_UPDATE=false` 关闭自动建表。
5. Flyway 补齐 `flyway-database-postgresql`（Flyway 10+ 模块化缺失导致 PG 无法迁移）；`V7__q12_security_baseline.sql` 改为仅当历史表 `sa_user` 存在时执行，修复全新 MySQL/PG 空库无法迁移问题。
6. 前端 76 个测试文件、`activiti:` 残留清理（业务文案性标识除外）。

## 2. 功能对齐矩阵

| 能力 | 验证证据 | 结果 |
|---|---|---|
| `flowable:` 命名空间部署与运行 | `Q17FlowableCompatTest`、E2E Q18-03/04/08/09 | ✅ |
| 候选组 / 候选人、认领、委派、退回（resolve） | `Q17FlowableCompatTest` | ✅ |
| 多实例会签（并行 `multiInstanceLoopCharacteristics`） | `Q17FlowableCompatTest` | ✅ |
| 评论、历史任务、历史活动、流程变量 | `Q17FlowableCompatTest`、PG 用例、E2E 追踪 | ✅ |
| 任意节点跳转（`changeActivityState`） | `Q17FlowableCompatTest.verifyChangeActivityState` | ✅（单实例 B→A；复杂图元 POC 在 Q-30） |
| 管理员终止实例 | `WorkflowEngine.terminateProcessInstance` + 集成测试 | ✅ |
| 知会 TASK_CREATED 全局监听器 | 启动日志注册成功；`CcEventListenerRegistrar`/`CcTaskCreatedListener` | ✅ |
| 业务 Mapper 跨库查询 | `Q17FlowableCompatTest`、PG 用例（`findProcessDefIdByKey`/`findProcVariables`/行锁） | ✅ |
| 设计器 logo 隐藏 | E2E Q18-07 | ✅ |
| 旧 Activiti 数据保留 | 业务库 `activiti` 仍保留 28 张旧 `ACT_*` 表，schema.version=5.22.0.0 | ✅ |
| 生产关闭自动建表能力 | `FLOWABLE_SCHEMA_UPDATE=false` + 双库建表脚本 | ✅ |

## 3. 测试结果

- 后端 `mvn test`：**343/343 PASS**（含新增 `Q17FlowableCompatTest` 1、`Q18Pg17CompatTest` 1；日志 `bpm-api/target/q18-full-test.log`）。
- 前端 `npm run typecheck` 通过；`npm test`：**76 文件 / 728 用例 PASS**。
- 浏览器 E2E：`docs/研发内部/测试/四期/08-Q18-升级端到端回归.mjs` **13/13 PASS**，截图 `docs/研发内部/测试/四期/screenshots/08-q18-*.png`，结果 `docs/研发内部/测试/四期/q18-results.json`。
- MySQL 8：Flyway V1~V7 + Flowable 7.2 45 张表；Q17 全链路集成测试通过。
- PostgreSQL 17（嵌入式 17.12）：业务 `public` schema Flyway 7 个迁移 + `flowable7` schema 45 张 Flowable 表；流程启动/评论/业务 Mapper 跨 schema 查询通过。
- 并发/幂等：既有 `BpmConcurrencyTest`、`BpmIdempotencyTest` 等纳入 343/343 全量回归通过。

## 4. 回退与灰度切换演练

1. **冻结备份**：升级前后端源码已归档 `docs/备份/Q16-升级前-bpm-api-src.zip`；旧库 `activiti` 的 28 张 `ACT_*` 表与业务表未删除、未改写，schema.version 仍为 5.22.0.0。
2. **并行隔离**：Flowable 7 运行数据全部写入 `flowable7`（MySQL 独立库 / PG 独立 schema），与旧 `activiti` 库物理隔离；回退时不会污染旧数据。
3. **回退步骤**：
   - 停止新后端，恢复 `Q16-升级前-bpm-api-src.zip` 到 `bpm-api/src` 并用 JDK8 + 原 `pom.xml` 构建；
   - 启动旧后端指向 `activiti` 库（旧 `ACT_*` 表仍为 5.22.0.0）；
   - 前端回退本次 Flowable 命名空间提交（`engine.ts` 改回 `activiti`）并重新构建；
   - 升级期间在 `flowable7` 中新产生的流程定义/实例不迁移，保留备查（遵循 D6-04 不迁移运行实例决策）。
4. **灰度策略**：新流程定义统一 `flowable:` 命名空间；旧模型按 D4-01 已归档不迁移；切换以部署新版本后端为界，验证期未发现需要在线回滚的数据结构变更（仅新增 V7 修订已通过 Flyway 正常重放）。

## 5. 遗留说明

- 旧接口 `/restOperate/startProc` 存在存量行为：启动后自动完成第一个用户任务（提交节点），测试流程需至少两个用户任务才能观察到下一节点待办。
- 通知发送路径日志提示旧表 `act_cu_notifier_proc` 不存在（存量租户通知配置表，不属于本次升级范围，已被异常捕获不影响主流程）；后续 Q-19~Q-25 配置中心改造时一并收敛事件通知通道。
- 复杂网关/并行多实例下的任意节点启动与跳转语义将在 Q-30 先做 Flowable 7.2 POC 后冻结实现。