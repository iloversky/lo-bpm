# T-07 axios 请求层 — 测试说明

> 对应任务：T-07（见 `docs/研发内部/开发计划与进度追踪.md`）　|　对应需求：FR-05.1 / AC-05.1 / AC-01.5
> 测试人：AI 辅助（架构拆分实施）　|　测试日期：2026-12-15　|　环境：本地 Windows（Git Bash）+ Node v22 + npm 10 + 后端 :8889 + Vite :5173

## 一、测试范围

**测了**：axios 实例同域配置与 Cookie 携带、请求头 `X-Requested-With` 注入、后端三种 state 风格（S/F、success/error、纯中文）与新 `{code,data,message}` 的统一适配、会话过期两条判定路径（logStat 响应头 / 302→/login）与回调、网络/超时/HTTP 错误的归一化、单测 + 类型检查 + lint + 生产构建、真实后端端到端联调。

**没测**：T-10 统一 NMessage 错误提示（本任务只产出 `ApiError`，提示 UI 由 T-10 接）；设计器 iframe 内的会话过期（属 T-24，靠 iframe URL 变化检测）；系统别字典（T-09）；生产 Nginx 实机（T-26）。

## 二、实现要点与边界

- **后端行为为依据（零改动）**：`SessionInterceptor.preHandle` 仅对带 `X-Requested-With: XMLHttpRequest` 的 AJAX 请求写 `logStat=timeout` 响应头并返回 200；否则 302 到 `/login`。因此请求层在**请求拦截器统一注入该头**，否则会话过期会走 302，XHR 被静默跟随拿回登录 HTML。
- **无 token 逻辑**：`withCredentials: true` + 同域 `baseURL`，JSESSIONID 由浏览器自动携带；不注入 Authorization、不读写 Cookie/localStorage。
- **state 三态适配**：`S/F`、`success/error`、纯中文（含"成功"/"失败"/"错误"）统一映射为 `Result.code`；额外兼容 `NotifyServiceImpl` 的 `E` 失败态与 `message/msg/resMsg` 三种文案字段。未知 state 保守判失败，避免业务失败被静默当成功。
- **会话过期解耦**：请求层通过 `setSessionTimeoutHandler` 接收回调，在 `main.ts` 注入「清 Pinia 登录态 + 跳 `/login`」，避免 request 与 store/router 循环依赖。成功响应解包 data，失败统一抛 `ApiError(code, message)` 供 T-10 提示。
- **关键类型处理**：axios 1.x 响应拦截器要求返回 `AxiosResponse`，解包 data 处用类型断言；`AxiosHeaders.get` 与裸对象两种响应头形态均兼容。

## 三、新增/修改文件清单

| 类别 | 文件 |
|---|---|
| 请求层 | `src/utils/request.ts`（axios 实例、拦截器、`normalizeResponse`、`isSessionTimeoutResponse`、`ApiError`、回调注入、`get/post/put/del/request`） |
| 接线 | `src/main.ts`（注入会话过期处理器：reset + 跳 `/login`） |
| 单测 | `src/utils/request.test.ts`（25 用例） |

## 四、测试执行与结果

| 用例ID | 命令 / 步骤 | 预期 | 实际 | 通过 |
|---|---|---|---|---|
| UT-01 | `npm run test` | 全部单测通过 | 5 文件 45 用例通过（request 25 / auth 9 / store 5 / 登录页 3 / compat 3） | ✅ |
| UT-02 | `npm run typecheck` | vue-tsc 无类型错误 | 无输出，退出码 0 | ✅ |
| UT-03 | `npm run lint` | ESLint 无违规 | 无输出，退出码 0 | ✅ |
| UT-04 | `npm run build` | 生产构建成功 | 2747 模块，退出码 0 | ✅ |
| IT-01 | 未登录 + AJAX 头访问 `:8889/api/models` | 200 + `logStat: timeout` | `HTTP/1.1 200`，`logStat: timeout`，无 302 | ✅ |
| IT-02 | 未登录 + 无 AJAX 头访问 `:8889/api/models` | 302 → /login | `HTTP/1.1 302`，`Location: /login` | ✅ |
| IT-03 | 经 Vite `POST /login`（ADMIN/admin） | 302 + JSESSIONID | 302，`Set-Cookie: JSESSIONID=...`，`Location: /home;jsessionid=...` | ✅ |
| IT-04 | 带 Cookie + AJAX 头经 Vite 访问 `/api/models` | 标准 `Result` JSON | `{"code":0,"data":{"list":[...],"total":1,...},"message":"ok"}` | ✅ |

## 五、单测覆盖明细（request.test.ts，25 用例）

- **实例配置**：同域 baseURL、`withCredentials=true`、默认 timeout。
- **normalizeResponse**：新 Result 成功/失败；state `S/success/成功/F/error/失败` 三态映射；`E` 失败态；未知 state 兜底；`msg/resMsg` 文案；裸数据/null/字符串透传。
- **isSessionTimeoutResponse**：logStat 头、responseURL→/login、普通响应不误判。
- **拦截器（自定义 adapter mock）**：请求头注入 AJAX 标识；成功解包 data；code 非 0 抛 ApiError；旧 state=F 透传中文；logStat=timeout 触发回调 + 401；302→/login 触发回调；网络超时/异常友好提示；HTTP 500 透传后端 message。

## 六、已知问题与后续

1. **未知 state 保守判失败**：后端若新增成功态取值（非 S/success/中文"成功"），需在 `STATE_SUCCESS_VALUES` 补充；这是刻意的安全默认（宁可提示失败，不静默吞错）。
2. **错误提示 UI 待 T-10**：本任务只规范化 `ApiError`，NMessage 全局提示在 T-10「统一错误处理与提示」接入。
3. **iframe 会话过期属 T-24**：设计器 iframe 内 302 到登录页的场景由 iframe URL 变化检测，不在本请求层范围。
4. **会话过期回调在 main.ts 注入**：若将来脱离 `main.ts` 单独使用请求层（如微前端子应用），需重新注入 handler，否则过期仅抛错不跳转。
