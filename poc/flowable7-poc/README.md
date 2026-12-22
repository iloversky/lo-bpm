# Flowable 7.2 + Spring Boot 3 兼容 POC（B-10）

独立验证工程，用于确认四期 Q-16~Q-18 的技术基线：**JDK 17 + Spring Boot 3.5.16 + Flowable 7.2.0**，不影响正在运行的 `bpm-api` / `bpm-vue3`。

完整结论与 Q-16~Q-18 实施清单见：`../../docs/测试/B-10-Flowable7-POC验证报告.md`。

## 环境

- JDK 17（本机 `D:\jdk\jdk-17.0.20.1+1`）
- Maven 3.9+
- 默认测试无需外部数据库：H2 + 嵌入式 PostgreSQL 17.12
- MySQL 8 测试为条件启用，需要设置环境变量

## 运行

```powershell
cd D:\workspace\lo-bpm\poc\flowable7-poc

# 默认：H2 6 用例 + 嵌入式 PostgreSQL 1 用例；MySQL 用例自动跳过
mvn -B test

# 单独跑 PostgreSQL
mvn -B -Dtest=PostgresPocTest test

# 单独跑 MySQL 8（先设置环境变量；URL 必须带 nullCatalogMeansCurrent=true）
$env:POC_MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/flowable7_poc?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&nullCatalogMeansCurrent=true'
$env:POC_MYSQL_USER = 'root'
$env:POC_MYSQL_PASSWORD = '你的密码'
mvn -B -Dtest=MySqlPocTest test
```

## 测试类

| 类 | 数据库 | 内容 |
|---|---|---|
| `Flowable7PocTest` | H2 | 启动/版本、Jakarta Web、BPMN 回环、排他网关短/长假分支、委派归还、评论、并行网关、多实例会签、边界定时器 |
| `PostgresPocTest` | 嵌入式 PostgreSQL 17.12 | 建表 >40、关键表校验、部署启动提交流程 |
| `MySqlPocTest` | 外部 MySQL 8 | 建表 >40、关键表校验、部署启动提交流程（未设环境变量自动跳过） |

测试流程：`src/test/resources/processes/leave-poc.bpmn20.xml`（key `pocLeave`，`flowable:` 命名空间）。

## 关键配置提示

- MySQL 多库实例需在 JDBC URL 加 `nullCatalogMeansCurrent=true`，并配置 `flowable.database-catalog=flowable7_poc`，避免 Flowable 误判已有历史表。
- `ProcessEngine.VERSION` 在 Flowable 7.2.0 下返回 `7.2.0.2`，版本判断请使用前缀匹配。
- 生产环境应关闭 `flowable.database-schema-update`，使用 Flowable 官方建表脚本/Flyway 管理。