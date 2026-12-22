# B-10 Flowable 7.2 + Spring Boot 3 兼容 POC 验证报告

> 日期：2026-12-21　|　阶段：三期 P6 · B-10　|　状态：✅ 通过
> 代码位置：`poc/flowable7-poc`（独立 Maven 工程，不改动正在运行的 `bpm-api`、`bpm-vue3`）

## 一、结论

**Flowable 7.2.0 + Spring Boot 3.5.16 + JDK 17 技术路线可行，可以作为四期 Q-16~Q-18 的升级基线。**

- 独立应用可在 JDK 17 / Spring Boot 3 下正常启动，Jakarta Web 接口可用。
- `flowable:` 命名空间 BPMN 可部署、可往返读写，排他网关、并行网关、多实例、委派/归还、评论、边界定时器均跑通。
- 数据库：H2 2.3.232、MySQL 8（Connector/J 9.7.0）、PostgreSQL 17.12（驱动 42.7.11）均可自动建表（>40 张）并完成流程部署/启动/提交。
- 默认 `mvn test`：H2 6/6 通过 + PostgreSQL 1/1 通过 + MySQL 条件用例 1 跳过（未设环境变量时跳过），BUILD SUCCESS。
- MySQL 8 专项：1/1 通过，实际在本机 MySQL 创建 `flowable7_poc` 库并跑通流程。

## 二、锁定版本

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 17.0.20.1 | 本机实际运行版本 |
| Spring Boot | 3.5.16 | Parent；Spring Framework 6.2.19 |
| Flowable | 7.2.0 | `flowable-spring-boot-starter-process:7.2.0`；`ProcessEngine.VERSION` 实际返回 `7.2.0.2`（引擎/schema 版本） |
| Maven | 3.9.2 | 构建工具 |
| H2 | 2.3.232 | Spring Boot 管理版本 |
| MySQL | 8.x | `mysql-connector-j:9.7.0`（Boot 管理版本） |
| PostgreSQL | 17.12 | 测试使用嵌入式二进制 `zonky embedded-postgres 2.2.3` + `embedded-postgres-binaries-windows-amd64:17.12.0`；JDBC 驱动 `42.7.11` |
| 测试 | Spring Boot Test + JUnit 5 + AssertJ | 均随 Boot 3.5.16 BOM 对齐 |

> 不选用 Flowable 8 / Spring Boot 4（按 D6-05 决策），避免跨两个大版本同时引入未知变更。

## 三、验证范围与结果

### 3.1 核心能力（`Flowable7PocTest`，H2）

| 用例 | 验证点 | 结果 |
|---|---|---|
| `springBoot3AndFlowable72Start` | Spring Boot 3 + Flowable 7.2 应用上下文启动，引擎版本以 `7.2.0` 开头 | ✅ |
| `jakartaWebEndpointWorks` | Spring MVC / Jakarta Servlet（Tomcat 10+）接口 `/poc/health` 返回 200 | ✅ |
| `bpmnModelRoundTripSupportsFlowableNamespace` | `BpmnXMLConverter` 读取/回写 `xmlns:flowable="http://flowable.org/bpmn"` 模型，扩展属性不丢 | ✅ |
| `exclusiveGatewayShortBranchUsesSingleApproval` | `days<=3` 走短假分支，仅主管审批，流程可结束 | ✅ |
| `longBranchSupportsDelegateCommentParallelAndMultiInstance` | 长假分支：委派/归还、评论、并行网关（行政/人事双分支）、多实例会签（3 人全部完成后通过） | ✅ |
| `boundaryTimerJobEscalatesWhenTriggered` | 边界定时器 `PT1S` 可由 Job 查询并执行，触发超时任务 | ✅ |

测试流程：`src/test/resources/processes/leave-poc.bpmn20.xml`（流程 key `pocLeave`），包含执行监听器 Bean `pocListener`。

### 3.2 数据库兼容

| 数据库 | 用例 | 验证内容 | 结果 |
|---|---|---|---|
| H2 | `Flowable7PocTest` | 内存库自动建表 + 全流程特性 | ✅ 6/6 |
| MySQL 8 | `MySqlPocTest` | 首次建表 >40 张，关键表 `ACT_RU_TASK/ACT_RU_EXECUTION/ACT_HI_PROCINST/ACT_HI_TASKINST/ACT_RE_PROCDEF/ACT_GE_BYTEARRAY` 存在；部署并启动 `pocLeave`，提交首任务后无活动任务 | ✅ 1/1 |
| PostgreSQL 17.12 | `PostgresPocTest` | 嵌入式 PG 启动，`public` schema 自动建表 >40 张，关键表齐全；部署/启动/提交首任务 | ✅ 1/1 |

执行日志摘要：

```text
mvn -B test
Tests run: 6  ... Flowable7PocTest          (H2)
Tests run: 1  ... MySqlPocTest              (Skipped: 未设置 POC_MYSQL_URL)
Tests run: 1  ... PostgresPocTest           (embedded PostgreSQL)
Tests run: 8, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS

mvn -B -Dtest=MySqlPocTest test  （本地 MySQL 8）
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

mvn -B -Dtest=PostgresPocTest test
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## 四、关键发现与处置

| # | 发现 | 影响 | 处置 / Q-16~Q-18 注意事项 |
|---|---|---|---|
| 1 | Flowable 7.2 `BpmnXMLConverter.convertToBpmnModel` 不再有单参数 `InputStreamProvider` 重载 | 设计器/定义解析旧代码编译失败 | 改用 `convertToBpmnModel(provider, false, true)`（`validateSchema=false, enableSafeValidation=true` 时按实际调用参数）；Q-17 全量排查 `BpmnXMLConverter` 调用点 |
| 2 | `ProcessEngine.VERSION` 返回 `7.2.0.2`，不是 `7.2.0` | 若做精确版本断言会误判 | 版本检查用前缀匹配或读取 Flowable 常量；健康检查不要硬编码补丁号 |
| 3 | MySQL 实例有多个库且存在同名表时，Flowable 元数据查询误判“已建表”并尝试历史升级，报 `act_ge_property doesn't exist` | 首次初始化失败 | MySQL JDBC URL 增加 `nullCatalogMeansCurrent=true`，并配置 `flowable.database-catalog=<当前库名>`；Q-16/Q-17 生产数据源配置必须固化 |
| 4 | MySQL 开启 `lower_case_table_names` 后建出的表名可能为小写 | 大小写敏感写法/元数据校验差异 | 自检查询统一 `UPPER(table_name)`；应用 SQL 与 Flowable 表命名保持一致，MySQL 建议统一小写/配置明确；双库回归覆盖 |
| 5 | PostgreSQL 测试在 `@AfterAll` 先关 PG 再关 Hikari 会导致连接校验 WARN 与 Surefire 延迟退出 | 测试耗时、日志噪声 | 改为 `@TestInstance(PER_CLASS)`，先 `dataSource.close()` 再 `POSTGRES.close()`；修正后 28s 内正常退出 |
| 6 | Flowable 7.2 初始化 common / engine / history / identity / eventregistry 多模块表（>40 张） | 表比 Activiti 5 多，需预留表空间与备份策略 | Q-17 使用独立新库（如 `flowable7`）+ 全新初始化；不迁移旧运行实例；生产关闭自动建表，改用 Flowable 官方 SQL 脚本/Flyway 管理 |
| 7 | 旧 Modeler/Oryx 在 Flowable 7 已移除 | 经典设计器与旧 Oryx JSON 无法直接沿用 | 继续以新版 bpmn-js 设计器为唯一入口；经典版退场（Q-08~Q-10）与新引擎迁移（Q-17）衔接，不做旧 Modeler 迁移 |

## 五、Q-16~Q-18 依赖兼容矩阵与实施清单

### 5.1 依赖兼容矩阵

| 当前依赖 | 当前版本 | 目标版本/方案 | POC状态 | 风险/说明 |
|---|---|---|---|---|
| JDK | 1.8 | **17** | ✅ 已验证 | 需固定编译/运行 JDK17 |
| Spring Boot | 2.0.6 | **3.5.16** | ✅ 已验证 | Jakarta 9+、Spring Framework 6.2.x |
| Activiti | 5.22.0 | **Flowable 7.2.0** | ✅ 核心已验 | `org.activiti -> org.flowable`，API/XML 差异需适配层 |
| MyBatis Spring Boot Starter | 2.0.1 | **3.0.5**（Boot3） | 候选 | 4.x 对应 Boot4，不选 |
| MyBatis-Plus | 3.4.1 | **mybatis-plus-spring-boot3-starter 3.5.19** | 候选 | 当前项目同时引 MyBatis 与 MyBatis-Plus，Q-16 建议收敛为一种，避免自动配置冲突 |
| PageHelper | starter 1.2.12 | **无 Boot3 官方 starter**：`pagehelper 6.1.1` 核心库 + 手写 `PageInterceptor` Bean，或迁移到 MyBatis-Plus 分页 | ⚠️ 风险项 | Maven 上 `pagehelper-spring-boot-starter 2.1.1` 基线仍为 Boot2（MyBatis Boot 2.3.2），`4.x` 基线为 Boot4；**不能直接升级 starter**，Q-16 首日需做 PoC/替换 |
| fastjson | 1.2.24 | **fastjson2 2.0.66**（推荐直接迁移 `com.alibaba.fastjson2`），过渡可用 fastjson 1.2.83 兼容包 | ⚠️ 改造项 | 1.2.24 过旧且有安全风险；项目有 18 处引用，需评估序列化差异 |
| javax.servlet | 19 处 | `jakarta.servlet.*` | ⚠️ 改造项 | Q-16 批量替换并编译验证 |
| javax.mail | 1 处 | `jakarta.mail.*`（Spring Boot 3 mail starter） | ⚠️ 改造项 | 邮件发送配置联动 Q-21/B-05 |
| Thymeleaf | Boot2 starter | Boot3 starter 自动对齐 | 低风险 | 旧模板/静态资源仅经典版使用，随 Q-08~Q-10 退场 |
| Jackson | Boot2 管理 | Boot3 管理（2.x） | 低风险 | 检查 `JavaTimeModule`、日期格式与 Session 登录返回 |
| springdoc/OpenAPI | — | 与 Boot3 匹配的 2.x | 待 Q-16 选定 | 不引 Boot4 对应大版本 |
| MySQL / PG 驱动 | — | MySQL Connector/J 9.7.0、PostgreSQL 42.7.11 | ✅ 已验证 | 配合 `nullCatalogMeansCurrent`、catalog/schema 配置 |

### 5.2 Q-16 后端框架升级实施清单（6.0 人日）

1. 新建升级分支/模块，POM 切到 Spring Boot 3.5.16 + JDK 17；锁定 Flowable 7.2.0。
2. Jakarta 迁移：`javax.servlet -> jakarta.servlet`（19 处）、`javax.mail -> jakarta.mail`（1 处），检查 Filter/Interceptor/上传/下载/Cookie/Session。
3. 数据层选型落地：MyBatis Boot3 starter 3.0.5（或统一 MyBatis-Plus Boot3 3.5.19）；**移除 PageHelper starter**，改为 `PageInterceptor` 手工注册或 MyBatis-Plus 分页；统一 Mapper XML 扫描与事务管理。
4. JSON 迁移：fastjson 1.2.24 -> fastjson2 2.0.66；补充日期、泛型、`@type`/空值序列化回归。
5. 配置与基础设施：数据源 Hikari、错误响应、拦截器、CORS/反代、邮件、日志、Actuator；清理 Boot2 已废弃配置项。
6. 测试与验收：全量旧单测（基线 131 用例）迁移通过；启动登录/模型列表/设计器接口/待办接口冒烟；MySQL + PG 双库连通。

### 5.3 Q-17 Flowable 7.2 引擎迁移与适配实施清单（9.0 人日）

1. 引入 `WorkflowEngine` 适配层，收敛 Repository/Runtime/Task/History/Form? 等引擎调用，业务与 Controller 不直接依赖 Flowable 具体类。
2. 新库初始化：独立 `flowable7` 库；MySQL/PG 使用 Flowable 7.2 SQL 脚本或 Flyway 管理，生产 `database-schema-update=false`；保留旧 Activiti 库只读备份。
3. BPMN 与设计器：新模型统一 `xmlns:flowable`；moddle 扩展（`ccConfig`、`formProperty`、listener、in/out、value 等）切到 flowable 命名空间；处理 `BpmnXMLConverter` 新签名；流程部署、流程图生成、查看态/追踪态回归。
4. 运行时语义映射：候选组/认领、委派/转办/归还（`resolveTask`）、回退/提交到目标节点、并行分支、多实例 `collection/elementVariable/assignee/completionCondition`、评论、定时器/边界事件、终止/删除实例、历史查询、知会 `TASK_CREATED` 事件监听注册（Flowable 事件监听 API）。
5. 数据访问审计：逐条核对 Mapper XML 中 `ACT_*` 表名、字段、大小写、分页 SQL、自定义查询（历史任务、意见、流程实例、知会记录）在 Flowable 7 下可用；去除 Activiti 5 专有表和字段引用。
6. 运行配置：异步执行器（定时器/超时 Job）默认开启策略、历史级别（`full`）、事件注册表、事务与 Outbox 协作；健康检查与版本前缀判断。
7. 测试：适配层单测 + 请假流程全链路（发起/审批/并行/多实例/委派/回退/终止/知会/超时定时器）+ MySQL/PG 双库。

### 5.4 Q-18 Flowable 升级回归与验收实施清单（5.0 人日）

1. 功能对齐矩阵：逐项对照一、二、三期已交付功能（模型管理、部署/下线、新版设计器、待办/已办/我的发起、待阅/已阅、详情/轨迹、转办/委派/回退、多实例提交）在新引擎下的结果。
2. 双库回归：MySQL 8 + PostgreSQL 17 全量核心用例；覆盖 `lower_case_table_names`、多 schema/catalog、事务回滚、连接池关闭顺序。
3. 并发与幂等：复用 B-07 并发矩阵（多实例同时提交、重复提交、并行分支、任务交叉分配、定时器重复触发、Outbox 重试）在新引擎下回归。
4. 性能与稳定性：发起/查询/提交/历史查询基线压测；长流程/多实例/定时器扫描；日志与指标观察。
5. 安全与兼容：Token 鉴权链路（B-01）、旧 Session 登录兼容、接口回归；确认不再依赖旧 Modeler/Oryx。
6. 灰度/回退演练：旧 Activiti 环境保留只读备份；准备旧版本回退分支与切换步骤；项目未上线，不做运行实例迁移（D6-04）。
7. 文档与验收：升级说明、部署配置（新库、驱动、Flowable 参数）、测试报告归档，关闭 M7。

## 六、遗留事项与建议

- **优先解决 PageHelper**：当前无 Boot3 官方 starter，Q-16 第一天落地替换方案并补充分页回归；若项目能收敛到 MyBatis-Plus 分页，可减少一个依赖。
- **清理历史 POC 数据**：本机 MySQL 留有 `flowable7_poc` 库及测试数据，可确认后 `DROP DATABASE flowable7_poc`；不影响 POC 代码与结论。
- **默认测试耗时**：`PostgresPocTest` 会启动嵌入式 PG（约 24~28s）；如后续 CI 想拆分，可用 Maven profile 或 `@Tag` 控制。
- **生产配置**：Q-16/Q-17 必须固化 MySQL `nullCatalogMeansCurrent=true` + `flowable.database-catalog`；生产禁止依赖自动建表。
- **不迁移旧 Modeler**：经典设计器按计划退场，Flowable 7 不保留旧 Oryx/AngularJS Modeler，避免重复投入。

## 七、复现方式

见 `poc/flowable7-poc/README.md`。核心命令：

```powershell
cd D:\workspace\lo-bpm\poc\flowable7-poc
mvn -B test                         # H2 + 嵌入式 PostgreSQL；MySQL 用例自动跳过
mvn -B -Dtest=PostgresPocTest test  # 单独验证 PostgreSQL
# 设置 POC_MYSQL_URL（必须含 nullCatalogMeansCurrent=true）、POC_MYSQL_USER、POC_MYSQL_PASSWORD 后：
mvn -B -Dtest=MySqlPocTest test     # 验证 MySQL 8
```