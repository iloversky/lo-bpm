# bpm-api 后端 AI 技术契约

> 版本：v1.0　|　日期：2026-12-14
> 适用范围：`bpm-api/` 工程内**所有新增/修改的 Java 代码**（AI 与人协作均须遵守）
> 规范来源：**《阿里巴巴 Java 开发手册》黄山版**（决策 D6）
> 上游依据：`docs/研发内部/PRD.md`、`docs/部署运维/生产部署配置说明.md`

---

## 一、AI 行为契约（必须先读）

**任何 AI 工具在本工程编写或修改代码前，必须按以下顺序读取并遵守：**

0. 工具对应入口：`AGENTS.md`（通用）/ `CLAUDE.md`（Claude Code）/ `.trae/rules/alibaba-java.md`（Trae）
1. 本文件 `docs/AI技术契约.md`（工程级约定）
2. `.ai-rules/dev-standard.md`（编码强制规范）
3. `.ai-rules/review/` 下对应主题文档（涉及并发/事务/SQL/集合/日志/单测时）

> 说明：本工程为原 `activitiservice` 的后继工程，已完整继承其规约体系：`AGENTS.md`、`CLAUDE.md`、`.trae/rules/alibaba-java.md`、`.ai-rules/`（9 个文件）。这些文件已就位，无需再从原工程迁移。

**硬性约定**
- 使用简体中文交流、注释与文档。
- **不主动修改被审查代码**，除非用户明确要求修复。
- 发现旧代码违规时，新代码按规范写，并在交付说明中提示旧代码问题，不擅自"随大流"。
- 规范文件由团队统一维护，不在会话中私自变通；规则缺失或与业务冲突时提 issue。

---

## 二、工程定位与边界

| 项 | 约定 |
|---|---|
| 工程职责 | 流程引擎服务 + 新增 JSON 列表接口；**现有接口零改动** |
| 技术栈 | Spring Boot 2.0.6 / Java 8 / Activiti 5.22 / MyBatis-Plus 3.4.1 / Thymeleaf（旧页面） |
| 端口 | 8889，context-path `/` |
| 禁止事项 | 不引入 Spring Security 全量接管；不引入 Redis；**不引入 JWT**；对外接口口径固定为 `/api/v1/**`（旧 `/restOperate/**` 已删除） |
| 登录 | 完全复用现有 `/login`、`/logOut` 与 SessionInterceptor，后端登录逻辑零改动 |

---

## 三、分层与包结构

```
com.cxt
├── controller/        # 现有 Controller（零改动）+ 新增 ApiXxxController（JSON 列表接口）
├── service/           # 业务接口
├── service/impl/      # 业务实现
├── dao/mapper/        # MyBatis Mapper
├── entity/ / vo/      # 实体与视图对象
├── interceptor/       # 现有 SessionInterceptor / MvcConfig（零改动，/api/** 同样受 Session 保护）
├── filter/            # 现有 SessionFilter（死代码，勿启用）
├── client/            # OA/EKP/邮件/通知集成（前端无感）
└── util/              # 工具类
```

**分层约定**
- Controller 只做参数校验与转发，不写业务逻辑。
- 新增接口统一返回 `Result<T>` 包装（`{code, data, message}`，`code=0` 成功）。
- Service 方法命名：get/list/count/save/remove/update（遵循 dev-standard）。
- **不改动**现有 `ProcController` 的返回结构与冒号拼接参数约定。

---

## 四、编码强制规范（摘要，详细见 `.ai-rules/dev-standard.md`）

| 类别 | 强制要求 |
|---|---|
| 命名 | 类名 UpperCamelCase；方法/变量 lowerCamelCase；常量 UPPER_SNAKE_CASE；包名全小写单数；禁止拼音混英文 |
| 注释 | 类/属性/方法必须写 Javadoc；类上带 `@author`、`@date` |
| 常量 | 禁止魔法值；long 用大写 `L` |
| 对象 | 包装类型用 `equals` 不用 `==`；常量放 `equals` 前；金额用 BigDecimal；Map 遍历用 entrySet |
| 集合 | 禁止 foreach 中 add/remove；`Collectors.toMap` 必须给 merge 函数；初始化预估容量 |
| 并发 | 禁止 Executors/new Thread，用 ThreadPoolExecutor；SimpleDateFormat 禁 static；ThreadLocal 用后 remove |
| 日志 | SLF4J 门面 `LOGGER`；`{}` 占位符；异常带堆栈；**禁止 `System.out` / `printStackTrace`** |
| 异常 | 不吞异常；不用 `throw new Exception`；用业务异常（如 `BusinessException`）；资源用 try-with-resources |
| SQL | 一律 `#{}` 参数化，禁止拼接；`${}` 仅限白名单；禁止硬编码密码/token |
| 方法 | 单方法 ≤80 行，单行 ≤120 字符，4 空格缩进；if/for/while 加大括号；switch 有 default |
| 事务 | `@Transactional` 注意回滚场景；不滥用 |

---

## 五、新增接口契约

### 5.1 统一响应 `Result<T>`

```java
{
  "code": 0,            // 0=成功；非0=错误码
  "data": { ... },      // 业务数据
  "message": "ok"       // 提示信息
}
```

新增错误码段：`1001` 参数错误、`1002` 未登录（Session 失效）、`2001` 业务校验失败。
> 未登录沿用现有 `SessionInterceptor` 行为：AJAX 返回响应头 `logStat=timeout`，页面请求 302 到 `/login`。新增 `/api/**` 同样受该拦截器保护，无需单独处理。

### 5.2 登录接口（FR-01，零新增）

**不新增任何鉴权接口。** 完全复用现有：
- `GET /login` — 登录页；`POST /login` — 校验并写 `session.loginUser`
- `GET /logOut` — 清除 `loginUser`

后端登录逻辑**零改动**，仅前端改为同域表单提交 + 同域反代。

### 5.3 列表接口（FR-02/04，新增）

| 接口 | 方法 | 说明 |
|---|---|---|
| `/api/models` | GET | 流程定义列表，入参 systemId/modelName/deployStatus/pageNum/pageSize，返回分页 JSON |
| `/api/proc-insts` | GET | 流程实例列表，入参 systemId/procName/busKey/submitter/status/pageNum/pageSize |

**要求**
- 两个接口均受现有 `SessionInterceptor` 保护（无需额外鉴权代码）。
- 使用 PageHelper 分页，返回 `{list, total, pageNum, pageSize}`。
- 字段命名与前端约定一致（见 `bpm-vue3/docs/AI技术契约.md` 的类型定义）。
- **不复用**现有 `findAllModel`（返回 HTML），单独新增实现。

**统一响应结构**（T-06 已落地，序列化实测）

```json
{ "code": 0, "data": { "list": [...], "total": 1, "pageNum": 1, "pageSize": 10 }, "message": "ok" }
```

> `Result.isSuccess()` 已标注 `@JsonIgnore`，JSON 体严格只有 `code/data/message` 三字段。

**`/api/models` 列表项字段**（`ModelVo`）

| 字段 | 类型 | 说明 |
|---|---|---|
| modelId | Integer | 模型 ID |
| systemId | Integer | 系统 ID |
| systemName | String | 系统名称 |
| modelName | String | 流程定义名称 |
| creUserName | String | 创建人 |
| creTime | String | 创建时间 |
| depStatus | String | 部署状态：0=未部署，1=已部署 |
| instCount | String | 运行实例数（未部署/无运行中实例时为 "0"） |
| instId | String | 运行中实例关联的部署 ID |
| defId | String | 流程定义 ID |

**`/api/proc-insts` 列表项字段**（`ProcInstance`，前端按需取用）

| 字段 | 类型 | 说明 |
|---|---|---|
| procInstId | String | 流程实例 ID |
| systemName | String | 系统名称 |
| procName | String | 流程名称 |
| startUser | String | 发起人 |
| busKey | String | 业务单号 |
| submitUser | String | 提交人 |
| startTime / endTime | String | 开始/结束时间 |
| curNode | String | 当前节点（已结束为"已结束"） |
| runStat | String | 运行状态：1=运行中，0=已结束 |
| modelId | String | 模型 ID |

**分页约定**：`pageNum` 默认 1、`pageSize` 默认 10、上限 200；越界返回 `code=1001`（参数错误）。`status`（实例）/ `deployStatus`（定义）取值 `1`/`0`。

**实现位置**：`com.cxt.api.{controller,service,mapper,dto,common}`；独立 Mapper 的 SQL 全部 `#{}` 参数化；`@MapperScan` 已追加 `com.cxt.api.mapper`。测试归档：`docs/研发内部/测试/T-06-JSON列表接口.md`。

---

## 六、测试约定

| 项 | 要求 |
|---|---|
| 框架 | JUnit 4 + Mockito（Spring Boot 2.0.6 默认） |
| 位置 | `src/test/java/`，包结构与主代码对应 |
| 范围 | 新增的 Controller / Service **必须**有单测；核心逻辑分支全覆盖（登录逻辑沿用旧代码，无需新增单测） |
| 原则 | AIR（自动化/独立/可重复），不依赖数据库和网络，用 mock |
| 命名 | `XxxTest`，测试方法 `should_xxx_when_xxx` 或中文描述 |
| 交付 | 每个任务完成时归档测试说明到 `docs/研发内部/测试/T-XX-*.md`（公共模板见 `lo-bpm/docs/研发内部/测试规范与说明.md`） |

---

## 七、代码审查触发规则

当用户要求"代码审查 / Review / 评审"时：

1. 范围：指定文件/目录（`**/*.java`，排除 target/build/generated）；MR 用 `git diff --name-only`。
2. 预扫描：文件 >10 个时运行 `python3 .ai-rules/scan.py <路径>`（启发式粗筛，须人工确认）。
3. 逐规约审查：按主题读 `.ai-rules/review/` 对应文档。
4. 报告：先读 `.ai-rules/report-template.md`，**逐条列出全部违规，严禁总结式输出**；声明 N 条就必须有 N 个独立条目。
5. 结构：摘要统计 → 逐条明细（F/R/C 分组）→ 待讨论 → Top 3-5 优先修复建议。

---

## 八、变更记录

| 日期 | 版本 | 变更内容 |
|---|---|---|
| 2026-12-14 | v1.0 | 初版，基于 D6（alibaba-java 黄山版）与 PRD |
| 2026-12-14 | v1.1 | 按用户确认修正：移除 JWT 相关内容，登录沿用现有 Session + 同域反代 |
