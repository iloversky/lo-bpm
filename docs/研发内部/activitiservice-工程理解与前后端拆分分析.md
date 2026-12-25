# activitiservice 工程理解与前后端拆分分析

> 文档性质：**历史分析稿**（架构理解与方案评估）。本文只描述现状、边界与方案取舍，不含代码改动。
> 目标：把工程拆成「前端 Vue3 + Naive UI」与「后端（逻辑/接口先不动）」两部分，重点是把**流程设计功能**搬迁到前端。
> 说明：你提到的 "native ui" 本文按 Vue3 生态的 **Naive UI** 理解，已确认。
>
> ⚠️ **重要：本文第八节关于 JWT 双轨的推荐是当时的评估意见，最终未被采纳。**
> 用户已确认：登录**沿用现有 Session + 同域反向代理，不引入 JWT**。
> 落地需求以 `docs/研发内部/PRD.md`、`docs/部署运维/生产部署配置说明.md` 为准；本节仅保留作为决策过程记录。

---

## 一、结论先行（架构师视角）

1. **这是一个"单体 + 服务端渲染表单 + 内嵌第三方设计器"的工程**。Spring Boot 2.0.6 单体应用，页面用 Thymeleaf 在服务端渲染，流程设计器是 Activiti 5.22 自带的 **AngularJS 1.2 + oryx** 前端整套搬进 `static/editor-app`。前后端并非分离架构。
2. **后端能力可以整体保留**，但"接口一个字不改"与"前端 Vue 化"存在**两处硬性冲突**，必须先决策（详见第七节）：
   - 列表类接口（`findAllModel`/`queryModel`/`findAllProcInst`/`queryProcInst`）返回的是**渲染好的 HTML（ModelAndView）**，不是 JSON，Vue 无法直接消费；
   - 管理类接口（`/procOperate`、`/modalService`）依赖 **HttpSession**，跨域调用会丢 session。
3. **流程设计器是本次最大难点**。后端保存接口要的是 Activiti 私有的 **oryx JSON（`json_xml`）+ SVG（`svg_xml`）**，而不是标准 BPMN XML。任何新设计器（bpmn-js 或自研）都必须产出后端 `BpmnJsonConverter` 能解析的 oryx JSON，这是成败关键。
4. 建议拆分方式：**前端独立成 Vue3 SPA，通过同域反向代理访问后端**（解决 session/跨域），后端**最小新增**几个 JSON 列表接口（只增不改），设计器技术路线单独决策。
5. **鉴权方案：双轨（Session + JWT 并存）**。经源码核对，系统对 Session 的耦合只有 4 处、改造成本极低，但设计器依赖同源 Cookie 不能直接换纯 JWT。推荐在登录处**同时**签发 JWT 供 Vue 端使用，Session 保留给设计器与旧页面——设计器侧改动为 0（详见第八节）。

---

## 二、工程现状概览

### 2.1 技术栈

| 层次 | 技术 | 版本/说明 |
|------|------|-----------|
| 基础框架 | Spring Boot | 2.0.6.RELEASE，Java 8 |
| Web | Spring MVC + Thymeleaf | 服务端渲染页面 |
| 流程引擎 | Activiti | 5.22.0（basic starter + modeler + explorer） |
| 持久层 | MyBatis + MyBatis-Plus + PageHelper | MySQL（`demo-mysql:3306/activiti`） |
| 安全/会话 | Spring Security **被排除**，自研 HttpSession 拦截器 | 登录态存 `session.loginUser` |
| 外部集成 | RestTemplate | OA（授权/代理）、EKP（统一待办）、邮件、通知 |
| 前端（页面） | Thymeleaf + jQuery + Bootstrap + layer + ACE 主题 | 服务端渲染，`home.html` 用 iframe 嵌套 |
| 前端（设计器） | AngularJS 1.2 + oryx + Bootstrap 3 | Activiti Modeler 原版，`static/editor-app`（约 500 个静态文件） |

运行方式：`mvn spring-boot:run` / 打包，端口 **8889**，context-path `/`。

### 2.2 目录结构（关键部分）

```
activitiservice/
├── src/main/java/com/cxt/
│   ├── ActivitiserviceApplication.java     # 启动类（排除 Security/Activiti 安全自动配置）
│   ├── controller/                          # 7 个控制器（接口层，见第四节）
│   ├── service/ + service/impl/             # 业务逻辑（ProcServiceImpl 1274 行为核心）
│   ├── dao/mapper/ + jdbcmapper/            # MyBatis Mapper
│   ├── entity/ + vo/                        # 实体与视图对象
│   ├── client/                              # OA / EKP / 邮件 / 通知 外部调用
│   ├── activiti/                            # 流程监听器（Assignee / Execution）
│   ├── interceptor/ + filter/               # 会话拦截
│   └── util/                                # 常量、业务异常、UUID、日期
└── src/main/resources/
    ├── application.yml                      # 数据源/邮件/Activiti/OA/EKP 配置
    ├── stencilset.json                      # ★设计器图元定义（45 个图元 + 属性包）
    ├── schema/*.xsd                         # BPMN 2.0 XSD（保存时校验 XML）
    ├── sql/create.sql / createora.sql       # 业务表建表脚本（MySQL/Oracle）
    ├── templates/                           # Thymeleaf 页面（见 3.1）
    └── static/
        ├── editor-app/                      # ★Activiti 设计器（AngularJS + oryx）
        │   ├── app.js / app3.js             # 编辑态 / 实例追踪态 应用入口
        │   ├── configuration/ + configuration2/  # 两套控件配置（config2 多了实例高亮接口）
        │   ├── stencil-controller*.js       # 图元面板
        │   ├── toolbar*controller.js        # 工具栏 / 保存动作
        │   └── properties-*.js + partials/  # 属性面板（分配/表单属性/多实例/监听器等）
        ├── diagram-viewer/                  # 流程实例轨迹查看器
        ├── css/ js/ layer/ images/          # 管理页面资源
```

---

## 三、前端现状分析（拆分对象）

### 3.1 页面与入口清单

| 页面模板 | 作用 | 当前渲染方式 |
|----------|------|--------------|
| `login.html` | 登录 | Thymeleaf |
| `home.html` | 主框架，左侧菜单 + **iframe** 嵌入子页面 | Thymeleaf |
| `welcome.html` | 首页占位 | Thymeleaf |
| `ProcDefManage.html` | **流程定义管理**（列表 + 10 个操作按钮） | Thymeleaf + jQuery AJAX |
| `procInstManage.html` | **流程实例管理**（列表 + 查询） | Thymeleaf + jQuery AJAX |
| `modeler.html` | **流程设计器（编辑态）** | Thymeleaf 壳 + AngularJS/oryx |
| `modeler2.html` | **流程图查看（只读态）** | 同上，用 `configuration2` + `editor2` |
| `showInstModeler.html` | **实例轨迹态**（设计图 + 审批意见 + 当前节点高亮） | 同上，用 `app3.js` + `showInstController.js` |
| `pagination.html` | 分页片段 | Thymeleaf fragment |
| `404/500/regist` | 错误与注册（regist 未见引用） | Thymeleaf |

导航：`home.html` 通过 `changeSrc('ProcDefManage' | 'ProcControl' | 'welcome')` 改 iframe src；`UserController` 的通用映射 `GET /{viewName}` 把任意名称转发到同名模板。

### 3.2 流程设计器剖析（重点）

**三套运行模式**，共用同一套 oryx 内核，差别在入口脚本与配置目录：

| 模式 | 页面 | 应用脚本 | 配置目录 | 关键能力 |
|------|------|----------|----------|----------|
| 编辑 | `modeler.html` | `app.js` | `configuration/` | 拖拽建模 + 属性编辑 + 保存 |
| 查看 | `modeler2.html` | `app.js` | `configuration2/` | 只读展示流程图 |
| 实例追踪 | `showInstModeler.html` | `app3.js` | `configuration2/` | 流程图 + 审批意见气泡 + 当前节点高亮（`hldiv`） |

**设计器数据契约（前后端之间唯一真正的接口）**：

| 方向 | 接口 | 数据 |
|------|------|------|
| 读图元 | `GET /modalService/editor/stencilset` | `stencilset.json` 全文（45 图元 + 属性包 + 规则） |
| 读模型 | `GET /modalService/model/{modelId}/json` | `{name, description, modelId, model:{oryx JSON}}` |
| 读模型+意见 | `GET /modalService/modelAndComment/{procInstId}:{modelId}/json` | 上述 + `comments[]` + `hldiv{activitiName}` |
| 存模型 | `PUT /modalService/model/{modelId}/save` | 表单：`name`、`description`、`json_xml`（画布 JSON 字符串）、`svg_xml`（画布 SVG） |

**保存时后端做了什么（`ProcServiceImpl.saveModal`）**，决定了前端必须提供什么：
1. 更新模型元数据（name/description/revision），写入 `ACT_RE_MODEL`；
2. `json_xml` 原样存入 **EDITOR_SOURCE_**（这是设计器的"真身"）；
3. `new BpmnJsonConverter().convertToBpmnModel(json)` → `BpmnXMLConverter().convertToXML()` → 用 `BPMN20.xsd` 做 **XSD 校验**（不合法直接报错）；
4. `svg_xml` 用 Batik 转 **PNG**，存入 **EDITOR_SOURCE_EXTRA_**（缩略图/预览）；
5. 已部署（`deploymentId != null`）的模型**禁止保存**。

**图元与属性面板（功能点的来源）**：
- `stencilset.json` 共 **45 个图元**：开始/结束事件类、用户任务/服务任务/脚本/业务规则/接收/手工/邮件等任务类、子流程/调用活动、4 类网关、边界事件、中间捕获/抛出事件、池/道、顺序流/消息流/关联/数据关联、文本标注/数据存储。
- 以 **UserTask** 为例，属性包包含：覆盖 ID、名称、文档、异步/独占、执行监听器、多实例（类型/基数/集合/变量/条件）、补偿、办理人分配（assignment）、**formKey（本工程用于参与者规则）**、到期时间、优先级、**表单属性（formProperties）**、任务监听器。
- 本工程把**参与者规则写在 `formKey` / `formProperties` 上**，由后端 `findParticipants` 解释，支持：`BPM`（业务参数指定人）、`DEPT`（部门领导，支持 Start/Submit/Bpm + 层级 L + 级联 CaseCade）、`ROLE`/`ROLEGRP`（角色/角色组）、`NODE`（指定节点审批人）、`CLAZZ`（业务系统类）。并支持 `skip=EMPTY/SAME` 自动跳过节点。这是本工程对设计器最重要的业务定制。

### 3.3 会话与鉴权机制

- `SessionInterceptor`（`MvcConfig` 注册，**唯一生效的鉴权关卡**）：除 `/login` 和 `/restOperate/**` 外，全部接口要求 `session.loginUser`；AJAX 请求超时返回响应头 `logStat=timeout`，页面请求 302 到 `/login`。
- 前端页面 AJAX 通过 `complete` 回调检查 `logStat` 头做跳登录。
- `/restOperate/**` 带 `@CrossOrigin` 且**不过滤 session**，靠参数 `userName` 传用户（业务运行类接口天然无状态）。

**深度剖析（源码级事实，对改造影响极大）：**

| 项 | 事实 | 位置 |
|---|---|---|
| 登录校验 | `user.getPassword().equals(password)` —— **明文比对** | `UserServiceImpl.login` |
| 密码存储 | `sa_user.password varchar(50)` —— **明文入库** | `sql/create.sql:35` |
| Session 写入 | `session.setAttribute("loginUser", user)` | `UserController:48` |
| **Session 消费点** | **全工程仅 3 处**，且都只取 `user.getUserName()` | `ProcController:59 / 89 / 293` |
| `SessionFilter` | **死代码** —— `FilterRegistrationBean` 注册块被整段注释，实际未生效 | `ActivitiserviceApplication:27-36` |
| Spring Security | 被**显式 exclude**（含 Activiti starter 的 `SecurityAutoConfiguration`），工程内**无 security/jwt/redis 依赖** | `ActivitiserviceApplication:13-15` |
| 登出 | `session.removeAttribute("loginUser")`，**未调用 `invalidate()`**，原 sessionId 仍存活 | `UserController:63` |
| 会话存储 | Tomcat 内存 `HttpSession`，**无 Redis**，多实例部署会随机掉登录态 | 无 `server.session` 配置 |
| 接口总量 | 57 个端点（`ProcRestController` 27 / `ProcController` 18 / `UserController` 5 / 模型三件套 7） | — |

> **架构含义**：系统对 Session 的耦合面**极窄**（1 写 + 3 读 + 1 删 + 1 拦截器），这决定了鉴权改造（Token 化）的技术成本很低；但"耦合面窄"也意味着 Session **不是当前的技术瓶颈**，改造的收益要另行论证（见第八节）。

---

## 四、后端能力全景（保留不改，作为前端对接契约）

### 4.1 接口清单

**A. 流程定义/模型管理 `ProcController`（`/procOperate`）**

| 接口 | 作用 | 返回形态 |
|------|------|----------|
| `/create` | 新建模型并跳设计器 | redirect |
| `/checkDupProcName` | 名称查重 | 字符串 |
| `/copyProc` | 复制模型 | redirect / forward |
| `/editModel` | 编辑入口 | redirect |
| `POST /checkModelStat` | 状态校验（删除/部署前置） | 字符串 |
| `/findAllModel` | 定义列表（默认） | **ModelAndView(HTML)** |
| `/queryModel` | 定义列表（条件+分页） | **ModelAndView(HTML)** |
| `/deployModels` | 批量部署 | 字符串 |
| `/offlineModel` | 下线 | 字符串 |
| `/showModelPic` | 查看流程图 | redirect(modeler2) |
| `/deleteModel` | 删除模型 | 字符串 |
| `/exportModel` | 导出 `.bpmn` | 二进制流 |
| `/importModel` | 导入 `.bpmn` | forward |
| `/findAllProcInst` | 实例列表（默认） | **ModelAndView(HTML)** |
| `/queryProcInst` | 实例列表（条件+分页） | **ModelAndView(HTML)** |
| `/showInst` | 查看实例轨迹 | redirect(showInstModeler) |

**B. 流程运行 REST `ProcRestController`（`/restOperate`，全部 JSON `{state, data, message}`）**

发起与流转：`startProc`、`submit`、`completeTask`、`back`、`delete`（终止）。
查询：`queryToDoTasks`、`todo`、`procInstInfo`、`findProcInstById`、`findHistory`、`findHistoryByBusKey`、`findHiTask`、`approved`、`getPreNodeInfo`、`getProcessModel`、`getNextNodeInfo`。
任务操作：`taskAssign`/`taskConsult`/`taskConsultResolve`、`assign`/`consult`/`consultResolve`、`deleteProcInst`。
其他：`timeout`（超时提醒）、`oa/agent`（代理人）。

**C. 设计器服务 `modalService`**：`GET /model/{id}/json`、`GET /modelAndComment/{inst}:{model}/json`、`GET /editor/stencilset`、`PUT /model/{id}/save`（见 3.2）。

**D. 用户 `UserController`**：`GET/POST /login`、`GET /logOut`、`GET /toHome`、`GET /{viewName}`（通用模板跳转）。

**E. `ExceptionController`**：全局异常处理，按 AJAX / JSON / 页面分别返回。

> 注意：约定参数大量使用**冒号拼接**，如 `modelIdAndName = "modelId:modelName"`、`modelIdAndInstId = "procInstId:modelId"`，前端必须保留该格式。
> 返回格式**不统一**：`state` 值同时存在 `S/F`、`success/error`、以及纯中文字符串三种，前端需逐接口适配。

### 4.2 业务数据模型（`sql/create.sql`）

| 表 | 含义 |
|----|------|
| `act_system` | 系统别（流程归属） |
| `model_detail` | 模型明细（modelId、创建/修改人、systemId、部署状态、数据状态） |
| `system_model` | 系统别-模型关联 |
| `sa_user` | 登录用户 |
| `act_hi_ispass` | 历史任务是否通过（1 通过 / 2 拒绝） |

其余流程数据全部落在 Activiti 自有表（`ACT_RE_MODEL`/`ACT_RE_PROCDEF`/`ACT_RU_*`/`ACT_HI_*`）。配置中 `history-level: full`、`database-schema-update: true`。

### 4.3 外部集成（后端内部，前端无感）

`OAClient`（授权代理、业务接口）、`EkpToDoClient`（发/办统一待办）、`NotifyClient`（待办/超时/结束通知）、`EmailClient`、流程监听器 `AssigneeListener`/`MyExecutionListener`。

---

## 五、目标架构与功能点拆分

### 5.1 拆分边界

```
浏览器（Vue3 SPA，独立工程）        后端 activitiservice（保持不动）
┌────────────────────────────┐      ┌──────────────────────────────┐
│ 路由 / 布局 / Naive UI      │      │ Controller → Service → Mapper │
│ 流程定义管理                │ HTTP │ Activiti 引擎                 │
│ 流程设计器（核心重建）      │ ───► │ OA/EKP/邮件/通知              │
│ 流程实例管理                │ 同域 │ MySQL + ACT_* 表              │
│ 运行时 API 封装             │ ◄─── │                              │
└────────────────────────────┘      └──────────────────────────────┘
        ↑ 静态资源由 Nginx/网关托管，/api 反代到 :8889（解决 session/CORS）
```

### 5.2 前端模块划分（建议）

| 模块 | 说明 | 主要对接接口 |
|------|------|--------------|
| 框架与登录 | 替代 `home.html`： vue-router + 菜单布局 + 登录态 | `/login`、`/logOut` |
| 流程定义管理 | 列表/分页/查询 + 10 个操作 | `/procOperate/*` + 需新增 JSON 列表接口 |
| **流程设计器** | 画布 + 图元面板 + 属性面板 + 工具栏 + 三态 | `/modalService/*` |
| 流程实例管理 | 实例列表/查询/详情/轨迹 | `/procOperate/findAllProcInst` 等 + `/restOperate` |
| 运行时 API 封装 | 发起/审批/退回/转办/委派/待办/已办/历史的统一封装 | `/restOperate/*` |
| 公共 | axios 封装（`withCredentials`、`state` 适配、`logStat` 超时跳登录）、系统别字典、权限/代理 | 全局 |

### 5.3 功能点清单（清晰版）

**① 流程定义管理**（对应 ProcDefManage.html 的 10 个按钮）
1. 列表（系统别/流程名称/部署状态 过滤，分页）——数据需 JSON 化
2. 新增（填系统别、名称、描述 → 进入设计器）
3. 复制新增（选原流程 → 填新名称/描述 → 进入设计器）
4. 编辑（校验状态后进入设计器编辑态）
5. 删除（已部署禁止删除）
6. 部署（多选，已部署禁止重复部署）
7. 下线（有运行中实例禁止下线）
8. 导入（`.bpmn`/`.bpmn20.xml`，校验名称重复与坐标信息）
9. 导出（下载 `.bpmn`）
10. 查看流程图（只读态进入设计器查看模式）

**② 流程设计器（核心，三态）**
- 编辑态：图元拖拽与连线（45 图元）、图元选择、对齐/缩放/撤销重做、属性面板编辑（通用属性 + 分配 + **formKey 参与者规则** + 表单属性 + 多实例 + 三类监听器 + 条件表达式 + 到期/优先级）、**保存**（产出 `json_xml`+`svg_xml`）、保存弹窗（名称/描述）、XML 合法性由后端校验并回显错误。
- 查看态：只读渲染流程图，禁用编辑与保存。
- 实例追踪态：只读渲染 + 审批意见列表/气泡 + 当前节点高亮（消费 `comments` 与 `hldiv`）。
- 公共：加载 stencilset、加载模型 JSON、错误提示（XSD 校验失败、模型已部署禁止保存等）。

**③ 流程实例管理**（procInstManage.html）
- 列表（系统别/流程名/业务单号/提交人/运行状态 过滤，分页）、查看详情、查看流程图轨迹。

**④ 业务运行时接口（供其他系统/本前端调用，后端已实现）**
- 发起/提交/审批/退回/终止/转办/委派/委派办结、待办/已办/我审批过的/历史/可退回节点/下一节点/流程节点序列/代理人、超时提醒。

---

## 六、流程设计器重建：三条技术路线（需决策）

> 前提：后端 `/save` 要 **oryx JSON**，不是标准 BPMN XML。这是所有方案的约束。

| 路线 | 做法 | 优点 | 代价/风险 |
|------|------|------|-----------|
| **A. 保留内核 + Vue 外壳** | 用 iframe/微前端保留原 AngularJS 设计器，Vue 只做外围管理 | 改动最小、100% 兼容 oryx JSON | 未真正 Vue 化；遗留库维护与浏览器兼容风险；体验割裂 |
| **B. bpmn-js 重建（推荐评估）** | Vue3 集成 bpmn-js 建模，做 **BPMN XML ↔ oryx JSON 双向转换** 适配 `/save` | 现代、体验好、生态活跃 | 转换层是主要工作量与风险；需逐图元/属性验证 `BpmnJsonConverter` 兼容性，尤其 formKey/多实例/监听器 |
| **C. 自研轻量化设计器** | Vue3 + SVG/画布库，只实现实际用到的图元与属性，直接产出 oryx JSON | 可控、体积轻 | 工作量最大；必须精确复刻 oryx JSON 结构并通过 XSD 校验；边界场景多 |

需要确认的问题：是否接受"只实现实际在用的图元/属性"以缩小范围？formKey 参与者规则是否要继续在设计器里可视化配置，还是改为独立表单页配置？

### 6.1 方案 B（bpmn-js）深度可行性分析（补充）

> 以下逐项来自对本工程 `stencilset.json`、`configuration/`+`configuration2/` 的 18 个属性控制器、工具栏、`app.js/app3.js` 及后端 `saveModal` 的源码核对，并联网核实了社区同类落地案例。

**一、不可回避的第一阻塞：数据契约格式不符**

- 后端 `PUT /model/{id}/save` 的参数是 `json_xml`（**oryx JSON**）+ `svg_xml`，`saveModal` 把 `json_xml` 原样写入 `EDITOR_SOURCE_`，并用 `BpmnJsonConverter.convertToBpmnModel()` 解析。
- bpmn-js 的 `saveXML()` 产出的是**标准 BPMN 2.0 XML**，既不是 oryx JSON，也无法被 `BpmnJsonConverter` 直接读取。
- 联网核实：Gitee `vue-activiti5-demo`、CSDN/程序员小站的同类实现，**全部在后端新增了转换**——前端传 `bpmn_xml`，后端用 `BpmnXMLConverter.convertToBpmnModel()` → 自定义 `BpmnJsonConverter.convertToJson()` 转回 oryx JSON 再存库；且为自定义属性还写了自定义 `UserTaskXMLConverter`。
- 结论：在"**后端接口一个字不改**"前提下，bpmn-js 保存链路**无法打通**。这是阻塞级（P0），不是工作量大小问题。

**二、功能覆盖度逐项清单（要达到"现有设计器全部元素和功能"）**

| 能力项 | 现状规模 | bpmn-js 覆盖情况 | 差距/工作量 |
|--------|----------|------------------|-------------|
| 图元 | 45 个（5 开始/结束事件、10 类任务、4 网关、6 边界、5 中间、结构/泳道/连接/注释等） | 标准 BPMN 图元大多原生支持 | Activiti 特有任务（Mail/Camel/Mule/BusinessRule/Script/Receive）需自定义 moddle + palette + 渲染 |
| 通用属性 | overrideid/name/documentation 等 | properties-panel 基础覆盖 | 需逐字段对齐 oryx JSON 键名 |
| 复杂属性面板 | 18 个控制器 + 弹窗 | 大部缺失 | **主要工作量**：分配(candidateUsers/Groups)、formProperties(含 enum/datePattern)、执行/任务/事件监听器(含 fields)、多实例(5 个子属性)、条件表达式、信号/消息定义、顺序流顺序 |
| 业务定制 formKey/参与者 | BPM/DEPT/ROLE/ROLEGRP/CLAZZ/NODE/START/SUBMIT/EMPTY/SAME/CASECADE/L + 级联/跳过 | 完全没有 | 需自研 Vue 属性组件并回写 oryx JSON，且必须与后端 `findParticipants` 规则逐条对齐 |
| 三态 | 编辑/查看/实例追踪 | 编辑、查看可用 Modeler/Viewer | 实例追踪态（高亮当前节点 + 审批意见气泡）无现成方案，需用 overlays/canvas 自研 |
| 编辑器交互 | 对齐、同尺寸、撤销重做、缩放、弯点增删、剪切复制粘贴、形态变换 | 大部分有对应 API | 弯点、形态变换行为需逐一验证等价 |
| 规则校验 | connection/containment/cardinality/morphing 4 类规则 | bpmn-js 有自有规则引擎 | 行为不完全一致，需回归验证 |
| SVG/PNG | 保存时 svg→PNG 缩略图 | saveSVG 可产出 | SVG 结构与 oryx 不同，需确认后端 PNG 转换兼容 |

**三、难度结论**

- **能否实现**：技术上能实现，但本质等于"重写一个 Activiti Modeler"，而非"接入一个画图库"。
- **在后端不改的前提下**：不可行（第一阻塞无法绕过）。前端自研 oryx JSON 序列化器去精确复刻 45 图元 × 多属性包的结构，风险极高，且任何字段偏差都会导致后端 XSD 校验失败或流程语义丢失。
- **若允许后端最小改动**：新增一个 `XML → oryx JSON` 转换接口（社区成熟做法），B 方案才具备落地条件；此时难度为"中高"——图元与画布中等，属性面板与业务规则重做是大头，三态追踪态需自研。
- **难度分级**：数据契约转换 = 极高/阻塞；复杂属性面板 = 高；业务 formKey 规则 = 高；三态还原 = 中高；图元与画布 = 中。

**四、与待确认项的关联（回应 A 方案提问）**

- 待确认项 5（三态是否首期全做）：**A 方案下确实无须确认**——原设计器三套页面（modeler/modeler2/showInstModeler）原样保留，三态天然具备。
- 待确认项 2（是否允许只新增 JSON 接口）：**A 方案下依然需要确认**——该项针对的是"流程定义/实例管理页列表返回 HTML、Vue 无法消费"，属于**管理页**问题，与设计器用 A 还是 B 无关。只有当你接受"连管理页也用 iframe 保留旧页面"时，项 2 才会消失，但那已不是真正的前端拆分。

### 6.2 设计器路线决策：A 方案（已确认）+ 未来升级路径

**决策：首期采用 A 方案，全功能拆分完成后再评估设计器升级。** 该选择更可靠，理由如下。

**一、可靠性的来源：把最高风险项推迟，而非消除**

| 维度 | 选 A（本期） | 直接选 B（本期） |
|------|-------------|----------------|
| oryx JSON 契约 | 天然吻合，零风险 | P0 阻塞，必须改后端 |
| 45 图元 + 18 属性面板 | 原样保留，零返工 | 全量重写，工期不可控 |
| 业务 formKey 参与者规则 | 旧面板已实现 | 需重研后端 `findParticipants` 规则并逐条对齐 |
| 三态（编辑/查看/追踪） | 三套旧页面直接可用 | 追踪态高亮+意见气泡需自研 |
| 交付确定性 | 高 | 低，核心链路 P0 未解 |
| 后端改动 | 0 | 必须新增转换接口（违背前提） |

**二、A 方案的落地要点（工程细节，决定成败）**

1. **嵌入方式**：推荐 `iframe` 指向后端原路径（`/modeler?modelId=xxx`、`/modeler2?modelId=xxx`、`/showInstModeler?modelIdAndInstId=xxx`），而非把 500 个静态文件搬进前端工程——搬进来等于复制一份 AngularJS 技术债到新仓库，后续仍要删除。
2. **通信机制**：现有设计器通过 `window.CloseOwnerWindow(action)` 与父窗口通信（见 `modeler.html` 底部 `CloseWindow` 函数）。iframe 嵌入后应改用 `postMessage`（跨文档通信更规范、且不受同源策略影响），需在设计器侧加一层薄适配（可只改 JS 模板，不动后端接口）。
3. **会话保持**：设计器内部所有请求（`/modalService/*`）都依赖 HttpSession。**必须同域部署**（同源 iframe 才能共享 Cookie），否则设计器会因 `SessionInterceptor` 拦截而白屏/401。这是 A 方案对部署形态的硬约束。
4. **登录态透传**：设计器在服务端渲染时从 `session.loginUser` 取当前用户；iframe 嵌在 Vue 页面里时需保证**先完成登录再加载设计器**，且不要走 `/login` 之外的独立鉴权路径。
5. **样式隔离**：旧设计器基于 Bootstrap 3 + 自定义 css，与 Naive UI 并存需注意容器样式互相污染（建议设计器区用独立容器 + reset 作用域）。
6. **返回与刷新**：Vue 路由离开设计器页时要能拿到"是否已保存"状态（旧页面用 `CloseWindow('ok')` 回传），需在 A 方案中补齐这一握手。

**三、未来升级到新设计器的可行性（这是 A 方案能"先做再升级"的前提）**

已核对源码验证：本工程使用的 Activiti 5.22 `BpmnJsonConverter` **双向可用**——
- `JSON → BpmnModel`：`convertToBpmnModel()`（`ProcServiceImpl` 412/592/649/715 行）
- `BpmnModel → JSON`：`convertToJson()`（`ProcServiceImpl` 781 行，导入 .bpmn 时使用）

由此可得升级路径的关键结论：

1. **存量流程模型不会成为包袱**。未来若切换到 bpmn-js（产出标准 BPMN XML），存量模型可在后端一次性用 `convertToBpmnModel → convertToXML` 批量导出为标准 `.bpmn`，再由新设计器导入；反向亦可。**迁移不需要人工重画流程**。
2. **本次 A 方案实施期间，无需为升级做任何预备改造**。但建议保留两件事：
   - 定期用现成的 `/procOperate/exportModel` 导出 `.bpmn` 备份（这是天然的迁移源，且已是标准 BPMN XML）；
   - 迁移时以 `BpmnJsonConverter` 双向能力为准做一次全量回归（重点：多实例、监听器、`formKey`、条件表达式、边界事件）。
3. **升级的真实成本主要在"业务语义"，不在"图形"**。`formKey` 承载的参与者规则（BPM/DEPT/ROLE/CLAZZ/NODE + 级联/跳过）是本工程自研逻辑，bpmn-js 无对应语义，需在升级时与后端 `findParticipants` 一一对齐——这项与 A/B 路线无关，早晚都要做。

**四、结论**

选 A 更可靠，且是**可逆**的：A 不锁定未来（存量模型可迁移、契约可桥接），只是把"是否重写设计器"这个决策推迟到功能拆分完成、真实需求与工期都更清晰的时候。代价是要在 iframe 通信与同域部署上做扎实，不能做成"能跑就行"的粗糙嵌入。

---

## 七、关键约束与风险（务必确认）

1. **页面接口返回 HTML**：4 个列表接口返回 ModelAndView。Vue 化需要 JSON 数据源。建议**后端最小新增** `/api/models`、`/api/proc-insts` 等 JSON 接口（**只新增、不改动现有**），或确认放宽"接口不改"约束。← **头号阻塞点**
2. **会话/CORS**：管理接口依赖 HttpSession。建议前端与后端**同域部署**（Nginx：`/` 托管静态、`/procOperate|/modalService|/restOperate|/login` 反代到 `:8889`），并 `axios` 开 `withCredentials`；如需真跨域，后端需加 CORS 凭证配置（与"不改"冲突）。→ 鉴权的替代方案与双轨设计见**第八节**。
3. **oryx JSON 兼容**：见第六节，决定设计器技术路线。
4. **返回格式不统一**：`state` 三种取值、部分接口返回纯字符串/HTML，前端需写适配层；建议约定新接口统一 `{code, data, message}`。
5. **冒号拼接参数**：`modelId:modelName`、`procInstId:modelId`，前端需严格按格式传。
6. **SVG 必传**：`/save` 需要 `svg_xml`，否则 PNG 缩略图缺失；设计器必须能导出画布 SVG。
7. **已部署不可改**：编辑保存/删除/下线均有状态前置校验，前端需先调 `checkModelStat` 并给出友好提示。
8. **配置含敏感信息**：`application.yml` 中数据库/邮箱密码为明文，拆分部署时建议外置配置（属运维项，非本次前端范围）。
9. **安全债（非前端范围，但影响拆分决策）**：密码明文入库 + 明文比对（`sa_user.password`）、`/restOperate/**` 27 个端点**完全免鉴权且 `@CrossOrigin` 全开**、登出未 `invalidate()`、`SessionFilter` 是死代码、Spring Security 被显式 exclude。完整清单与建议见 **8.6**，建议单独立项而非混入前端拆分。

---

## 八、登录与鉴权改造方案（JWT / Token 化可行性评估）

### 8.1 结论先行

**技术上完全可行，且成本比预期低得多（Session 耦合面只有 4 处）；但"改成 JWT"这个说法本身是个伪命题——真正该做的是"Token 化 + 双轨兼容层"，而不是把 Session 换成 JWT。**

三点判断：

1. **可行性：✅ 高。** 全工程对 Session 的读写只有 4 处（1 写 + 3 读 + 1 删），引入 `CurrentUser` 抽象后改造量极小，不需要引入 Spring Security 也能做。
2. **但纯 JWT 会打断 A 方案设计器**：现有设计器用 AngularJS `$http` 发请求，**不带 `Authorization` 头**（`toolbar-default-actions.js:369-385`），完全依赖同源 Cookie。改成纯 JWT 必须动 editor-app 的旧代码——这会把技术债搬进新前端仓，与 A 方案的初衷相悖。
3. **优先级：不应排在最前面。** 当前真正的阻塞是「列表接口返回 HTML」，不是鉴权方式。但有两个场景会让 Token 化变成**架构演进的必然**，建议本期就留好口子。

### 8.2 先厘清：要解决的是哪个问题？

"改 JWT"背后通常混着 4 个诉求，它们的解法完全不同：

| 诉求 | 当前是否已满足 | Session 够不够 | 是否必须改 |
|---|---|---|---|
| ① 前端 Vue 化后如何带身份 | 同域反代 + Cookie 可以 | **够** | 否（可选） |
| ② 多实例部署不掉登录态 | ❌ 内存 Session 会掉 | **不够** | 是（或改 Session 共享） |
| ③ 外部系统（EKP/OA）单点登录 | ❌ 待办跳转要重新登录 | **不够** | 是（需 SSO/Token 换 Session） |
| ④ 认证安全性（密码泄露、越权） | ❌ 明文密码、免鉴权接口 | 无关 | 是（属于安全加固） |

**关键判断：① 不构成改 JWT 的理由**（同域反代即可）；**②③ 才是**（且 ③ 正是本工程 `EkpToDoClient` 待办 `link` 跳转暴露出的真实缺口）；**④ 与 Token 化无关，是独立的安全债**。

### 8.3 四种主流方案对比

| 方案 | 与本工程适配度 | 改动量 | 对 A 方案设计器的影响 | 评价 |
|---|---|---|---|---|
| **A. 维持 Session（+同域反代）** | ✅ 天然适配 | 零 | 零 | 可行但不解 ②③ |
| **B. 纯 JWT（替换 Session）** | ⚠️ 需改 editor-app | 中 | **有**：需给旧 `$http` 加拦截器 | 不推荐（污染旧代码） |
| **C. 双轨：Session 保留 + 新增 JWT** | ✅ 最佳 | 小 | **零** | **推荐** |
| **D. Spring Security 全量接管** | ⚠️ 需重写安全配置 | 大 | 中（放行规则易漏） | 见下方说明 |

**关于 D 的坑**：工程显式 exclude 了 `SecurityAutoConfiguration`（`ActivitiserviceApplication:13-15`）——当初这么写是为了让 Activiti starter 不自动加 Basic Auth。若重新引入 Spring Security 5.0.x（Spring Boot 2.0.6 对应版本），必须手写 `WebSecurityConfigurerAdapter` 并**逐条放行**：`/static/**`、`/login`、`/restOperate/**`（对外免鉴权）、设计器相关路径（`/modeler`、`/modalService`、`/stencilset`）。**放行规则配错 = 设计器直接白屏**，且这类错误在本地 Session 方案下根本不存在。

### 8.4 推荐方案：渐进双轨（方案 C）

核心思想：**一次登录，两种凭证并存**——Vue 前端用 JWT，旧页面（含设计器）继续用 Session。

```
POST /api/auth/login  {username, password}
        │
        ├─→ 校验通过
        │     ├─→ 签发 JWT（HS256，claims: userId/userName/exp）→ 返回给 Vue 前端
        │     └─→ 同时 session.setAttribute("loginUser", user) → 供设计器/旧页面使用
        │
        └─→ 失败 → 401

请求路由：
  /api/**            → JWT 拦截器（Authorization: Bearer xxx）→ 解析出 CurrentUser
  /procOperate/**    → SessionInterceptor（保持不变）
  /modalService/**   → SessionInterceptor（保持不变，设计器依赖）
  /restOperate/**    → 免鉴权（保持不变）
```

**设计器的 JWT 兼容层（若未来需要从 Vue 直接带 token 进设计器）：**

```
GET /modeler?modelId=xxx&token=yyy
  → 校验 JWT → 有效则建 Session → 302 到 /modeler?modelId=xxx（去掉 token）
  → 设计器侧完全无感知，editor-app 一行不改
```

### 8.5 改造清单（精确到文件）

**新增（4 个类，不动任何现有接口）：**

| 文件 | 职责 |
|---|---|
| `auth/JwtTokenProvider` | 签发/校验 JWT（jjwt 或 Sa-Token） |
| `auth/JwtAuthInterceptor` | 只拦 `/api/**`，解析后写入 `CurrentUserHolder` |
| `auth/CurrentUser`（值对象） | `userId / userName`，替代散落的 `session.getAttribute("loginUser")` |
| `controller/AuthRestController` | `POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/auth/me` |

**改动（4 处调用点 + 1 处拦截器链）：**

| 位置 | 现状 | 改为 |
|---|---|---|
| `UserController:48` | `session.setAttribute` | 同时 `session.setAttribute` + 签发 JWT |
| `ProcController:59` | `session.getAttribute("loginUser")` | `currentUser.get()` |
| `ProcController:89` | 同上 | 同上 |
| `ProcController:293` | 同上 | 同上 |
| `MvcConfig` | 注册 `SessionInterceptor` | 追加注册 `JwtAuthInterceptor`（仅 `/api/**`） |

**依赖：** 引入 `jjwt`（`0.9.1`，Java 8 兼容）或 **Sa-Token**（国产轻量框架，自带 JWT/单点登录模式、Spring Boot 2 兼容、代码量小——若倾向"少写代码 + 支持后续 SSO"，Sa-Token 更契合本项目）。

**设计器侧改动：0 行。**

### 8.6 必须一并还的安全债（与前端拆分解耦，建议独立排期）

改 Token **不会自动修复**以下问题，它们需单独处理：

1. **密码明文存储 + 明文比对** → BCrypt（Spring Security 的 `BCryptPasswordEncoder` 可独立使用，不需引入 Security 全家桶），并做存量密码迁移（可加"首次登录时自动升级"）。
2. **`/restOperate/**` 完全免鉴权 + `@CrossOrigin` 全开** → 任意第三方站点可调用流程启动/审批接口；应加签名 Token（HMAC 时间戳+nonce）或网关层鉴权，并收敛 CORS 白名单。**这是当前系统最大的暴露面**。
3. **登出未 `invalidate()`** → Token 化后需引入 Refresh Token 黑名单（Redis）或短有效期 + 单点登出接口。
4. **无登录失败锁定/限流** → 补验证码或失败计数。
5. **无 CSRF 防护** → 若走 Cookie 方案必须补；走 Authorization 头则天然规避。
6. **`application.yml` 明文数据库/邮箱密码** → 外置环境变量。

### 8.7 时机建议

| 阶段 | 动作 | 触发条件 |
|---|---|---|
| **本期（前端拆分）** | 保持 Session 不动；仅在 `Login` 处**同时**签发 JWT 备用（成本 1 个类 + 4 行改动），Vue 端即可脱离 Cookie 束缚 | 拆分启动时 |
| **部署形态确定时** | 若同域反代 → 维持现状，JWT 作为预留；若多实例 → 补 Redis Session 或全面 Token 化 | 部署方案定稿 |
| **SSO 需求出现时** | 上 `/modeler?token=` 兼容层 + 外部系统 token 换 Session | EKP/OA 待办跳转优化 |
| **独立排期** | 安全加固清单（8.6） | 建议单独立项 |

> **一句话结论**：JWT 不是当前的前端拆分前置条件，但**在登录处顺手签发一个 JWT**（成本极低）能让你在部署形态、SSO 这两个尚未定稿的点上**保留全部选择权**——这是现在就该做的部分。

---

## 九、待你确认事项（确认后再出下一步计划）

### 9.0 已确认结论

- **设计器路线：选 A**（保留现有 oryx 内核，Vue3 以 iframe/组件方式嵌入）。理由与升级路径见 6.2。
- 因设计器选 A，**原待确认项 5（三态是否首期全做）自动消解**：三套旧页面原样保留，三态天然具备。
- **原待确认项 4（设计器路线）已完成决策**，随之产生的"是否只实现在用图元/属性"问题在 A 方案下不适用。
- **鉴权路线：选方案 C（双轨）**——Session 保留给设计器与旧页面，登录处同时签发 JWT 供 Vue 端使用；不引入 Spring Security 全量接管，不改 editor-app。详见第八节。

### 9.1 仍需确认

1. 组件库是否为 **Naive UI**？
2. "后端接口不改动"是否允许**只新增**必要的 JSON 列表接口？（否则列表页无法 Vue 化）——**此项与设计器路线无关，A 方案下依然必须确认**
3. 部署形态：**同域反代**（推荐）还是允许真跨域、后端配合改 CORS？→ **这一项直接决定鉴权方案 C 的落地范围**（见 8.7）
4. `formKey` 参与者规则是否需要在新设计器中可视化配置？（A 方案下由旧设计器承担，此项可延后到升级设计器时再定）
5. 是否需要保留 OA/EKP/邮件/通知等集成的**前端触发入口**，还是它们对前端完全透明？
6. 目标交付形态：独立前端仓库，还是放在本工作区新建前端工程目录？（当前工作区已存在空目录 `activiti-vue3/`、`activiti-api/`）
7. **JWT 库选型**：`jjwt`（纯 JWT，功能少、依赖少）还是 **Sa-Token**（内置 JWT + 单点登录 + 踢人，代码量小，更适合后续 SSO 演进）？是否同意"本期只在登录处顺手签发 JWT、不动设计器"的最小改法？
8. **安全加固（8.6）是否纳入本次范围**，还是单独立项？（其中 `/restOperate/**` 免鉴权暴露面最大，建议优先）

---

## 十、下一步计划（待确认后展开）

确认上述事项后，我会输出可执行的分阶段计划，大致为：
① 前端脚手架与同域代理/登录框架 → ② 公共请求适配层 → ③ 流程定义管理（JSON 接口对齐）→ ④ 流程设计器（技术路线定稿后分图元/属性/三态）→ ⑤ 流程实例管理与运行时封装 → ⑥ 联调与兼容验证（重点：oryx JSON 往返 + XSD 校验）。

**本稿仅为理解对齐，未做任何代码改动，等待你的确认。**
