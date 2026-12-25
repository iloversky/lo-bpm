# B-02 参与者解析 SPI 与解析引擎 — 测试报告

> 日期：2026-12-21　|　任务：三期 P6 · B-02（5.0 人日）　|　结论：**通过**

## 1. 交付范围

- **接口规范**：`docs/集成开发/接口规范/外部身份查询接口规范.md` v1.0，定义 7 个外部身份查询接口、统一响应、字段兼容、5 种认证方式（NONE/BASIC/BEARER/AK_SK/HMAC）及 HMAC-SHA256 签名算法、错误码约定。
- **数据库**：`docs/归档/sql/B-02-identity.sql` 新增 `bpm_identity_config`（按业务系统配置 + 凭据 AES-GCM 加密）与 `bpm_identity_resolve_log`（解析审计）；MySQL 8 / PG 双段脚本，MySQL 段已实库幂等验证，PG 段纳入 B-08 双库迁移回归。
- **代码**：
  - SPI：`BpmIdentityProvider`、`BpmCustomParticipantParser`、数据模型 `BpmIdentityModels`。
  - 远程适配：`HttpBpmIdentityProvider`（JDK HttpURLConnection，连接/读取超时、重试、5 种认证与签名、分页/别名兼容、业务错误映射）。
  - 解析管线：`BpmParticipantResolver`（`user`/`role`/`deptLeader`/`orgLeader`/`initiatorLeader`/`${表达式}`/`custom`，参数校验、按 userId 去重且保序、过滤停用人员、空审批人策略 `FAIL/AUTO_PASS/ADMIN_FALLBACK`、节点级策略覆盖、解析日志耗时与状态）。
  - 缓存与韧性：`BpmIdentityCache`（Caffeine 正/负缓存分离 TTL、最大容量、统计）、`BpmCircuitBreaker`（阈值打开 / 半开单探测 / 成功关闭 / 失败重开）、配置版本变化自动重建运行时。
  - 配置与密钥：`BpmIdentityConfigServiceImpl`（按 systemCode CRUD、乐观锁版本、默认配置兜底、启用开关、路径 JSON 覆盖）、`BpmSecretCipher`（AES-GCM，密文 `enc:v1:`，展示脱敏）。
  - 接口：`POST /api/v1/identity/resolve`（Bearer + 租户隔离）、`GET/PUT /api/admin/identity/configs/{systemCode}`、`POST /api/admin/identity/configs/{systemCode}/cache/refresh`（管理员 Session）。
  - 依赖：`pom.xml` 新增 Caffeine 2.9.3（Java 8 兼容）。

## 2. 测试结果

| 测试项 | 用例数 | 结果 | 说明 |
| --- | --- | --- | --- |
| B-02 单元测试（8 个测试类） | 44 | ✅ 44/0/0 | 见下表 |
| bpm-api 全量回归 | 260 | ✅ 260/0/0 | 含 B-01 原有 216 例，无回归 |
| MySQL 8 DDL | 2 轮 | ✅ 幂等 | `source B-02-identity.sql` 连续执行 2 次无报错，表与字段存在 |
| 外部身份契约测试 | 8 例 | ✅ 通过 | 本地 `HttpServer` 模拟 7 个规范接口 + 认证/签名/错误/重试/超时/路径覆盖 |

### 2.1 单元测试明细

| 测试类 | 用例数 | 覆盖点 |
| --- | --- | --- |
| `BpmSecretCipherTest` | 4 | 加解密往返、随机 IV、幂等、错误密钥失败、脱敏 |
| `BpmIdentityCacheTest` | 4 | 正向 TTL 过期、负缓存独立 TTL、正负互斥、统计 |
| `BpmCircuitBreakerTest` | 3 | 阈值打开、半开单探测、半开失败重开、成功复位 |
| `BpmParticipantResolverTest` | 12 | 6 类解析、表达式混合项、去重/停用过滤、缓存命中、空策略三种、外部失败降级与负缓存、熔断跳过、配置变更重建、非法表达式 |
| `BpmIdentityConfigServiceImplTest` | 6 | 凭据加密、脱敏、版本乐观锁、空白密钥保留、非法参数、禁用/属性兜底 |
| `HttpBpmIdentityProviderTest` | 8 | 分页、单用户、组织树、角色/领导、Basic/Bearer、AK-SK/HMAC 签名、业务错误、5xx 重试、超时、路径覆盖 |
| `BpmIdentityControllerTest` | 4 | 200 / 租户缺失 401 / 非法表达式 400 / FAIL 远端失败 503 |
| `BpmIdentityAdminControllerTest` | 3 | 未登录 401、非管理员 403、保存/查询/刷新、非法配置 400 |

### 2.2 修复记录

| 编号 | 问题 | 修复 |
| --- | --- | --- |
| B02-F01 | `queryUsers` 直接解析根响应导致分页记录为 0 | 改为解析统一响应 `data` 节点后复用分页解析 |
| B02-F02 | 双库 SQL 中 `paths_json` 后缺少逗号、PG 段 `CREATE INDEX IF NOT EXISTS` 阻断 MySQL 整文件执行 | 补逗号；PG 段按 B-01 约定整段注释，MySQL 整文件执行幂等通过 |

## 3. 已知边界（按计划归四期）

- 配置中心页面、连通性测试、密钥管理 UI 归四期 Q-24；本任务已提供管理 API 与加密存储。
- 缓存为本地 Caffeine（可演进 Redis）；缓存重建按配置版本 / 手动刷新触发。
- 外部身份真实业务系统联调由业务系统按规范实现后接入，本任务已通过本地契约测试验证协议一致性。