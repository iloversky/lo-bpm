# 四期独立 BPM 服务单库部署说明（MySQL 8 / PostgreSQL 17）

> 版本：v2.0　|　日期：2026-12-22　|　对应调整：单库收口（原“双库部署”归档为历史方案）
>
> 说明：独立 BPM 服务不再区分业务库与 Flowable 引擎库，所有 Flowable 7 引擎表、BPM 扩展表（`bpm_*`）及存量业务兼容表（`sa_user`、`act_system`、`model_detail`、`act_hi_ispass`、`act_cu_read_record` 等）统一存放在 **`flowable7` 单库**，后端只使用一个数据源与一个事务管理器。

## 1. 交付物位置

| 内容 | 位置 |
|---|---|
| 可执行 JAR（Spring Boot 3.5.16 / JDK17 / Flowable 7.2.0） | `release/四期-bpm-api-双库部署包/bpm-api-0.0.1.jar`（构建产物 `bpm-api/target/bpm-api-0.0.1.jar`） |
| 业务表迁移脚本（MySQL，V1~V12） | `bpm-api/src/main/resources/db/migration/mysql/`（部署包内 `sql/mysql/`） |
| 业务表迁移脚本（PostgreSQL，V1~V12） | `bpm-api/src/main/resources/db/migration/postgresql/`（部署包内 `sql/postgresql/`） |
| Flowable 7 引擎建表脚本（MySQL / PostgreSQL） | `docs/部署运维/数据库脚本/flowable7/{mysql,postgresql}/flowable7-*-all.sql`（部署包内 `sql/flowable7/`） |
| 环境变量模板 | `release/四期-bpm-api-双库部署包/deploy/bpm-api.env.example` |
| 反向代理示例 | `release/四期-bpm-api-双库部署包/deploy/nginx/bpm-vue3.conf` |
| 接入指南 / OpenAPI | `docs/集成开发/四期独立服务接入指南.md`、`docs/集成开发/接口规范/openapi-bpm-v1.yaml` |

## 2. 数据库准备

### 2.1 MySQL 8

```sql
CREATE DATABASE flowable7 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'bpm'@'%' IDENTIFIED BY '<密码>';
GRANT ALL PRIVILEGES ON flowable7.* TO 'bpm'@'%';
FLUSH PRIVILEGES;
```

1. Flowable 7 引擎表：**默认无需手工执行**——`flowable.database-schema-update=true` 会在首次启动时自动建表/补表（实测新建 `flowable7` 库启动后自动生成 42 张 `act_*`）。若需 DBA 全权管控表结构，则先执行 `sql/flowable7/mysql/flowable7-mysql-all.sql`（45 张表），并设置 `FLOWABLE_SCHEMA_UPDATE=false`。
2. 业务表（`bpm_*` + 自定义兼容表）由应用启动时 Flyway 自动迁移到同一个 `flowable7` 库：
   - `V1~V9`：`bpm_*` 业务表与系统设置表（`bpm_config_item`、`bpm_config_audit`、`bpm_identity_interface` 等）；
   - `V10__single_schema_legacy_tables.sql`：存量兼容表 `sa_user`、`act_system`、`model_detail`、`system_model`、`act_hi_ispass`、`act_cu_read_record`，并初始化默认管理员 `ADMIN/admin` 与默认系统别 `演示/Demo`；
   - `V11__resource_grant.sql`、`V12__config_key_cleanup.sql`：系统别资源授权表与配置项清理。
3. 生产环境建议：Flyway 保持开启（业务表随版本自动演进）；Flowable 引擎表如由 DBA 预建则设 `FLOWABLE_SCHEMA_UPDATE=false`，否则保持默认 `true` 让引擎自愈。

### 2.2 PostgreSQL 17

```sql
CREATE DATABASE flowable7;
CREATE USER bpm WITH PASSWORD '<密码>';
GRANT ALL PRIVILEGES ON DATABASE flowable7 TO bpm;
```

1. 连接到 `flowable7` 库（使用 `public` schema），执行 `sql/flowable7/postgresql/flowable7-postgresql-all.sql`（脚本不再创建独立 `flowable7` schema）。
2. 业务表迁移：设置 `DB_TYPE=pgsql`（或 `SPRING_PROFILES_ACTIVE=dev,pgsql`），Flyway 自动执行 `classpath:db/migration/postgresql` 下 V1~V10；`flowable.database-catalog` 与 `flowable.database-schema` 均为空，业务表与引擎表同处当前库 `public` schema。

## 3. 启动命令

```bash
# MySQL 8
export JAVA_HOME=/opt/jdk-17
export DB_TYPE=mysql
export DB_URL='jdbc:mysql://127.0.0.1:3306/flowable7?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&nullCatalogMeansCurrent=true'
export DB_USERNAME=bpm DB_PASSWORD='<密码>'
$JAVA_HOME/bin/java -jar bpm-api-0.0.1.jar --server.port=8889

# PostgreSQL 17
export DB_TYPE=pgsql DB_DIALECT=postgresql DB_DRIVER=org.postgresql.Driver
export DB_URL='jdbc:postgresql://127.0.0.1:5432/flowable7'
export DB_USERNAME=bpm DB_PASSWORD='<密码>'
$JAVA_HOME/bin/java -jar bpm-api-0.0.1.jar --server.port=8889
```

> 不再存在 `FLOWABLE_DB_URL` / `FLOWABLE_DB_USERNAME` / `FLOWABLE_DB_PASSWORD` 双数据源环境变量；Flowable 与业务共用一个 `spring.datasource` 连接。

生产环境按 `deploy/bpm-api.env.example` 注入：`AUTH_MODE=enforce`、`SESSION_COOKIE_SECURE=true`、`BPM_CORS_ALLOWED_ORIGINS`、`BPM_EXTERNAL_API_KEY`、`ACTUATOR_EXPOSURE=health,info,metrics,prometheus`。定时任务（统一待办 Outbox 分发）通过 `BPM_TODO_DISPATCH_ENABLED=true`、`BPM_TODO_DISPATCH_INTERVAL_MS=60000` 控制。

## 4. 启动自检

1. 日志中只有一个 Hikari 连接池，数据库为 `jdbc:mysql://.../flowable7` 或 `jdbc:postgresql://.../flowable7`。
2. `GET /actuator/health` 返回 `UP`。
3. Flyway 日志显示迁移至 `12`，`flowable7.flyway_schema_history` 中 V12 成功。
4. 表数量校验：
   - MySQL：`flowable7` 库同时包含 Flowable 表（`act_*` / `flw_*`）、23 张 `bpm_*` 业务表与 6 张存量兼容表；
   - PostgreSQL：`flowable7` 库 `public` schema 中同样同时存在上述两类表。
5. 使用 `ADMIN/admin` 登录管理端，流程定义、待办、系统设置等模块正常加载。

## 5. 存量环境迁移说明

- 本地/存量旧 `activiti` 库不再作为运行时数据源；切换时可将旧库业务数据导入 `flowable7` 单库（`bpm_*` 与兼容表同名同结构）。
- 旧 `activiti` 库保留为历史备份/回退用途，不再由应用连接，不删除旧库。
- Flowable 7 引擎表结构与旧 Activiti 5 不兼容，继续沿用既有约束：不迁移旧引擎运行实例。

## 6. 备份与回滚

- 升级前备份：`mysqldump --databases flowable7` / `pg_dump flowable7`。
- 回滚：停止服务 → 恢复数据库备份 → 回退上一版本 JAR；Flyway 脚本只追加不修改（V10 校验和不可变）。