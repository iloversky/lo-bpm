# B-08 MySQL/PG 兼容与迁移框架测试报告

> 日期：2026-12-21　|　对应任务：三期 P6 B-08（5.0 人日）　|　结论：**通过**

## 一、交付范围
- 依赖：`bpm-api/pom.xml` 引入 `org.flywaydb:flyway-core:5.2.4`。
- 配置：`application.yml` 增加 `spring.flyway`：`enabled=${FLYWAY_ENABLED:true}`、`locations=classpath:db/migration/${DB_TYPE:mysql}`、`baseline-on-migrate=true`、`baseline-version=0`、`validate-on-migrate=true`、`encoding=UTF-8`。
- 迁移脚本：`bpm-api/src/main/resources/db/migration/mysql/` 与 `postgresql/` 各 6 个版本脚本：
  - `V1__b01_auth_tenant.sql`、`V2__b02_identity.sql`、`V3__b04_timeout.sql`、`V4__b05_events.sql`、`V5__b06_definition.sql`、`V6__b07_concurrency.sql`。
  - MySQL 版保留 InnoDB/COMMENT 等方言、索引内联建表（避免 MySQL 不支持 `CREATE INDEX IF NOT EXISTS`）；PG 版为解注释后的原生 PostgreSQL DDL（`timestamp`/`boolean`/无 ENGINE/无 COMMENT/无 TINYINT/LONGTEXT/DATETIME），全程 `IF NOT EXISTS` 幂等。
- 验证程序：`docs/归档/sql/verify/PgMigrationVerify.java`（嵌入式 PG17）。
- 单测：`com.cxt.api.migration.BpmMigrationScriptsTest` 4 例。

## 二、测试执行
1. 脚本守卫单测：`BpmMigrationScriptsTest` 4/4 通过（双库版本配对、非空、去方言守卫、PG 覆盖 18 张业务表、Flyway API 可用）。
2. MySQL 全新库：建 `bpm_flyway_verify`，V1~V6 连续执行两遍全部成功，最终 **18 张 bpm_ 表**。
3. Flyway 实库：应用启动时在本地 MySQL `activiti` 库自动执行，`flyway_schema_history` 记录 Baseline 0 + V1~V6 共 7 条全部 `success=1`；重启幂等无重复执行。
4. PostgreSQL：嵌入式 PostgreSQL 17 全新库连续执行 V1~V6 两遍全部成功，最终 **`bpm_` 表 18 张**。
5. 全量回归：JDK8 后端全量 **323/323 通过**。
6. 真实 HTTP：`/api/admin/ops/health` 返回 `migration:{status:"UP",currentVersion:"6",applied:7,pending:0}`。

## 三、首轮问题与修复
- 初版脚本生成逻辑误命中文件头“MySQL 8 / PostgreSQL”标题导致脚本截断，重写定位规则并校验文件大小/内容后修复。
- PG 段分隔注释行解注释后残留 `====` 导致语法错误，过滤纯分隔行后通过。
- 单测对 Flyway jar 清单版本号断言为 null 失败，改为断言类全名后通过。
- `application.yml` 插入时锚点 `  mail:` 命中嵌套行导致重复配置，清理为单块配置后通过。

## 四、结论与限制
- MySQL 8 与 PostgreSQL 17 双库迁移脚本与 Flyway 框架均验证通过；PG 验证使用嵌入式 PG17 + JDBC 执行脚本，未在本机另起独立 PG 服务跑 Spring Boot 全链路。
- 既有存量库通过 `baseline-on-migrate=true` 平滑纳管；四期 Flowable 7 升级时需同步评估引擎自身表结构迁移脚本。