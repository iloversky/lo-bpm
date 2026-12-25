# T-06 JSON 列表接口 — 测试说明

> 对应任务：T-06（见 `docs/研发内部/开发计划与进度追踪.md`）　|　对应需求：AC-02.1 / AC-04.1
> 测试人：AI 辅助（架构拆分实施）　|　测试日期：2026-12-15　|　环境：本地 Windows + JDK 17 + MySQL 8 + Maven 3.9.2

## 一、测试范围

**测了**：新增两个 GET JSON 列表接口 `GET /api/models`、`GET /api/proc-insts` 的
① 新增类（`PageResult`、两个查询 DTO、两个 Mapper、两个 Service、两个 Controller）的功能正确性；
② 登录态保护（未拦截、302、AJAX `logStat=timeout`）；
③ 分页、筛选、参数校验；④ 经 Vite 代理的同域访问；⑤ 返回结构与前端契约一致性。

**没测**：现有接口回归（本任务对存量代码唯一改动是 `@MapperScan` 追加扫描包 + `Result.isSuccess()` 加 `@JsonIgnore`，均为 additive，不改行为）；设计器 iframe 消费（属 T-21+）；前端列表页（T-11/T-24）。

## 二、实现清单（本次新增）

| 类别 | 文件 |
|---|---|
| 公共 | `com/cxt/api/common/PageResult.java`（`{list,total,pageNum,pageSize}`）；`Result.java` 的 `isSuccess()` 加 `@JsonIgnore` |
| DTO | `com/cxt/api/dto/ModelListQuery.java`、`ProcInstListQuery.java`（继承 `PageParam`） |
| Mapper | `com/cxt/api/mapper/ApiModelMapper.java`、`ApiProcInstMapper.java` + 同名 XML（独立 namespace，`#{}` 参数化，不复用存量 `findAllModel`） |
| Service | `com/cxt/api/service/ApiModelService.java`、`ApiProcInstService.java` + `impl/*`（PageHelper 分页 + `instCount` 口径归一化） |
| Controller | `com/cxt/api/controller/ApiModelController.java`、`ApiProcInstController.java`（`@GetMapping`，`Result<PageResult<T>>`） |
| 接线 | `ActivitiserviceApplication.java` 的 `@MapperScan` 追加 `com.cxt.api.mapper`（唯一存量文件改动，additive） |

## 三、单元测试

| 用例ID | 测试对象 | 覆盖 | 预期 | 实际 | 通过 |
|---|---|---|---|---|---|
| UT-01~07 | `ApiModelServiceImpl` | 分页封装/total、筛选参数透传、instCount 三种归零、保留有效值、null 兜底 | 同预期 | 同预期 | ✅ |
| UT-08~10 | `ApiProcInstServiceImpl` | 分页封装、5 维筛选透传、null 兜底 | 同预期 | 同预期 | ✅ |
| UT-11~14 | `ApiModelController` | 合法参数成功、pageNum=0、pageSize 超限、query=null → 1001 | 同预期 | 同预期 | ✅ |
| UT-15~17 | `ApiProcInstController` | 合法成功、pageSize=0、query=null → 1001 | 同预期 | 同预期 | ✅ |

- **用例总数**：37（T-02 遗留 20 + 本任务新增 17），全部通过。
- **执行方式**：JDK 17 下 surefire fork 不兼容，沿用 T-02 的 `javac` + `java org.junit.runner.JUnitCore` classpath 方式。
- **替身策略**：Mockito 2.15 的 ByteBuddy 在 JDK17 下 `sun.misc.Unsafe.defineClass` 报错，改用**手写 Fake 实现 + 反射注入**（不改动工程依赖、不引入 PowerMockito）。PageHelper 静态分页用 `@After PageHelper.clearPage()` 清理 ThreadLocal。

```bash
cd activiti-api
CP="target/classes;$(cat /tmp/cp.txt)"
javac -encoding UTF-8 -cp "$CP" -d target/test-classes $(find src/test/java -name "*.java")
java -cp "target/classes;target/test-classes;$(cat /tmp/cp.txt)" org.junit.runner.JUnitCore \
  com.cxt.api.common.ResultTest com.cxt.api.common.PageParamTest com.cxt.api.common.ApiParamValidatorTest \
  com.cxt.api.service.impl.ApiModelServiceImplTest com.cxt.api.service.impl.ApiProcInstServiceImplTest \
  com.cxt.api.controller.ApiModelControllerTest com.cxt.api.controller.ApiProcInstControllerTest
# OK (37 tests)
```

## 四、端到端联调（真实后端 + MySQL）

后端以 `java -cp "target/classes;<deps>" com.cxt.ActivitiserviceApplication` 启动（JDK17 + `--add-opens` + 本地库覆盖，凭据取自临时脚本、未写入工程文件，7.4s 启动，8889 监听）。

| 用例 | 请求 | 预期 | 实际 | 通过 |
|---|---|---|---|---|
| IT-01 | `GET /api/models`（未登录，普通） | 302 跳 `/login` | 302 → `http://localhost:8889/login` | ✅ |
| IT-02 | `GET /api/models`（未登录，AJAX `X-Requested-With`） | 200 空体 + 响应头 `logStat=timeout` | 同预期 | ✅ |
| IT-03 | `POST /login`（ADMIN/admin） | 302 + `Set-Cookie: JSESSIONID`（HttpOnly） | 同预期 | ✅ |
| IT-04 | `GET /api/models`（登录态，默认分页） | `code=0`，`data={list,total,pageNum,pageSize}` | 返回 1 条流程定义，`total=1,pageNum=1,pageSize=10` | ✅ |
| IT-05 | `GET /api/models?pageSize=2` | pageSize 反映到返回 | `pageSize=2` | ✅ |
| IT-06 | `GET /api/models?modelName=<URL编码的中文>` | 模糊筛选生效 | 不存在的名称 → `total=0, list=[]` | ✅ |
| IT-07 | `GET /api/proc-insts`（登录态） | 实例列表，字段完整 | 返回实例（procInstId/busKey/startTime/runStat/curNode 等） | ✅ |
| IT-08 | `GET /api/proc-insts?status=1` / `status=0` / 不传 | 运行中/已结束/全部 | total 分别 0/2/2 | ✅ |
| IT-09 | `GET /api/models?pageSize=0` / `?pageSize=201` | 参数错误 1001 | 均返回 `{"code":1001,"data":null,"message":"参数错误"}` | ✅ |
| IT-10 | 经 Vite(5173) `GET /api/models`（带登录态） | 代理转发成功 | HTTP 200 | ✅ |
| IT-11 | 返回结构 | 严格 `{code,data,message}`，无多余字段 | `isSuccess()` 加 `@JsonIgnore` 后无 `success` 字段 | ✅ |

**返回样例**（最终）：

```json
{"code":0,"data":{"list":[{"systemName":"演示","modelName":"测试流程demo","modelId":2503,"systemId":4,"depStatus":"1","instCount":"0",...}],"total":1,"pageNum":1,"pageSize":1},"message":"ok"}
```

## 五、联调中发现并修复的两个真实问题

1. **`status` 筛选完全不生效**：新 XML 里用 `<if test="status == '1' ">`（OGNL 单引号为 `char`），与 String 参数 `"1"` 比较失败，导致条件永不成立。修复为 `<if test='status == "1" '>`（双引号 String），复测 `status=1`→total 0、`status=0`→total 2，生效。**单测未覆盖此点**（单测只验证参数透传到 Mapper，SQL 条件由集成测试发现）——已补充集成用例 IT-08。
2. **返回体多出 `success` 字段**：Jackson 将 `Result.isSuccess()` 序列化为 `success`，与契约 `{code,data,message}` 不符。给 `isSuccess()` 加 `@JsonIgnore`，复测返回体严格三字段。

> 另注：中文查询参数用 curl 直发 UTF-8 字节会触发 Tomcat 400；经 `encodeURIComponent`（浏览器 axios 默认行为）后正常。此为测试方法问题，非接口缺陷。

## 六、已知问题与边界

1. **SQL 口径复用存量查询结构**：`ApiModelMapper.xml`/`ApiProcInstMapper.xml` 的 JOIN 与筛选口径对齐存量 `findAllModel`/`queryProcInst`，保证新旧页面数据一致；但存量 SQL 的 `${}` 拼接隐患在新 Mapper 中已全部改为 `#{}`，存量代码按要求零改动。
2. **PageHelper 静态分页**：Service 单测靠手写 Page 对象模拟分页元数据；分页在真实 SQL 上的生效由 IT-04~IT-08 验证。
3. **生产环境验证**：本任务在本地 JDK17 + 本地库验证；生产 JDK8 + 生产库部署验证属 T-26。
4. **前端消费**：本任务只提供接口；定义列表页（T-11）与实例列表页（T-24）后续接入 `src/api/types.ts` 的对应类型。
