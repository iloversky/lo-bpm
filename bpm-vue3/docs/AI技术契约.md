# bpm-vue3 前端 AI 技术契约

> 版本：v1.0　|　日期：2026-12-14
> 适用范围：`bpm-vue3/` 工程内**所有新增/修改的前端代码**（AI 与人协作均须遵守）
> 规范风格：参考社区 [awesome-cursorrules](https://github.com/PatrickJS/awesome-cursorrules) 的 `.cursorrules` 结构（技术栈 / 编码规范 / 最佳实践 / AI 行为）
> 上游依据：`docs/研发内部/PRD.md`、`docs/部署运维/生产部署配置说明.md`

---

## 一、AI 行为契约（You are an expert Vue 3 developer）

**角色设定**：You are an expert Vue 3 + TypeScript developer. Follow these rules for all code in this project.

- 使用 **Vue 3 Composition API**（`<script setup lang="ts">`），不使用 Options API。
- 使用 **TypeScript strict 模式**，所有 props/emits/接口响应必须有类型，禁止 `any`（确需时用 `unknown` + 类型守卫）。
- UI 组件**只使用 Naive UI**（`naive-ui`），不引入 Element Plus/Ant Design Vue 等其他组件库；不混用原生 HTML 表单控件（除特殊场景并注释说明）。
- 使用 **Vite** 构建，**Pinia** 状态管理，**Vue Router 4** 路由。
- 使用简体中文交流、注释与文档。
- **不主动修改未被要求的文件**；发现旧代码问题在交付说明中提示，不擅自改动。
- 每个功能完成后必须提供测试说明（模板见 `../docs/研发内部/测试规范与说明.md`）。

---

## 二、技术栈（Technology Stack）

| 项 | 选型 | 约定 |
|---|---|---|
| 框架 | Vue 3.4+ | Composition API，`<script setup>` |
| 语言 | TypeScript 5+ | strict、noImplicitAny、路径别名 `@/` |
| 构建 | Vite 5+ | 开发期 proxy 指向 `:8889`，生产同域无 proxy |
| UI | Naive UI | 按需引入 + 主题定制（`NConfigProvider`） |
| 状态 | Pinia | 登录态、系统别字典、用户信息 |
| 路由 | Vue Router 4 | history 模式，与 Nginx `try_files` 配合 |
| HTTP | Axios | 统一封装：withCredentials 携带 Session Cookie、state 适配、timeout 跳登录 |
| 测试 | Vitest + @vue/test-utils | 组件与请求层单测 |
| 规范 | ESLint + Prettier | 提交前检查通过 |

---

## 三、工程目录结构（Project Structure）

```
src/
├── api/              # 接口封装（按业务域分文件：auth.ts / model.ts / procInst.ts）
│   └── types.ts      # 接口请求/响应类型定义
├── components/       # 通用组件（ PascalCase 文件名）
│   └── ModelerIframe.vue   # 设计器 iframe 容器（FR-03）
├── views/            # 页面组件（按路由分目录）
│   ├── Login/
│   ├── ModelManage/  # 流程定义管理（FR-02）
│   └── ProcInstManage/ # 流程实例管理（FR-04）
├── router/           # 路由配置
├── stores/           # Pinia stores（auth / dict）
├── utils/            # 工具函数（request.ts / compat.ts）
├── composables/      # 组合式函数（useXxx）
├── App.vue
└── main.ts
```

**约定**
- 文件名：组件 PascalCase，其他 kebab-case。
- 一个文件一个组件；组件 props/emits 用 `defineProps`/`defineEmits` + 类型。
- 接口封装按业务域分文件，不把所有请求堆在一个文件。

---

## 四、编码规范（Code Style）

| 类别 | 规范 |
|---|---|
| 组件 | `<script setup lang="ts">` + `<template>` + `<style scoped>` 顺序 |
| 响应式 | `ref` 用于基本类型，`reactive` 用于对象；解构用 `toRefs`/`storeToRefs` |
| 类型 | 接口响应统一用 `Result<T>`；禁止 `any`；联合类型替代松散 string |
| 命名 | 变量/函数 camelCase；常量 UPPER_SNAKE_CASE；组件/类型 PascalCase；布尔用 `is`/`has`/`can` 前缀 |
| 样式 | scoped 或 CSS Modules；Naive UI 主题通过 `NConfigProvider` 统一配置，不写全局覆盖 |
| 注释 | 复杂逻辑写 JSDoc；iframe 通信协议等关键约定必须注释 |
| 错误处理 | 请求异常统一在 request 层拦截并提示，不在组件内散落 try-catch |
| 安全 | 前端不读写 Cookie（JSESSIONID 由浏览器自动携带）；v-html 仅用于可信内容（设计器由 iframe 隔离） |

---

## 五、最佳实践（Best Practices）

1. **请求层（FR-05.1）**
   - axios 实例：`baseURL` 为空（同域），`withCredentials: true`（浏览器自动携带 JSESSIONID）。**不注入 Authorization 头，无 token 逻辑**。
   - `state` 适配：后端返回 `S/F`、`success/error`、纯中文字符串三种，统一转换为 `Result<T>` 的 `code/message`。
   - 响应拦截器识别响应头 `logStat=timeout` → 清除登录态 → 跳登录页。
2. **登录态（FR-01）**
   - 登录表单直接提交到同域 `/login`（复用后端现有接口），成功后后端重定向，前端接管路由。
   - 登出调用现有 `/logOut`；Pinia 仅缓存用户展示信息，不缓存任何凭证。
3. **设计器 iframe（FR-03）**
   - iframe `src` 指向**同域后端原路径**（`/modeler?modelId=xxx` 等），**不复制 editor-app 静态文件**。
   - 用 `postMessage` 接收保存/关闭/错误事件；`origin` 校验，只接受同域消息。
   - 三态通过路由参数切换：`mode=edit|view|trace`（trace 对应 `showInstModeler.html?modelIdAndInstId=procInstId:modelId`）。
   - Session 过期时 iframe 被 302 到 `/login`，前端检测 iframe URL 变化并引导重新登录（无 token 兼容层）。
3. **类型契约**
   - 接口类型集中在 `src/api/types.ts`，后端新增列表接口字段与之一一对应。
   - 冒号拼接参数（如 `modelId:modelName`）封装为工具函数，不在组件里手写字符串拼接。
4. **性能**
   - 列表页分页；路由懒加载 `() => import(...)`；Pinia 字典缓存避免重复请求。
5. **可访问性**
   - 表单控件配 label；按钮有明确文案；错误提示用 `NMessage` 可见反馈。

---

## 六、iframe ↔ Vue 通信协议（关键约定）

| 方向 | 事件 | payload | 处理 |
|---|---|---|---|
| iframe → Vue | `model-saved` | `{modelId, name}` | 刷新列表、提示成功 |
| iframe → Vue | `editor-close` | `{}` | 关闭 iframe、返回列表 |
| iframe → Vue | `editor-error` | `{message}` | 用 `NMessage` 显示错误 |
| iframe → Vue | `session-expired` | `{}` | 清登录态并跳登录页（iframe 内 `logStat=timeout` 或 302→`/login`） |
| Vue → iframe | （无需主动下发，靠 URL 参数 + Session） | — | — |

> 消息信封为 `{ source: 'activiti-designer', event, payload }`，宿主必须校验 `origin` 同域且 `event.source === iframe.contentWindow`。
> 旧设计器页面不改源码：iframe 加载后由前端注入桥接脚本（`utils/designerBridge.ts`），把 `KISBPM.eventBus` 保存事件、关闭按钮、`alert(errMsg)` 与 XHR `logStat=timeout` 转成上述消息。
> 协议在 `src/utils/compat.ts` 集中定义常量与类型，禁止散落魔法字符串。

---

## 七、测试约定

| 项 | 要求 |
|---|---|
| 框架 | Vitest + @vue/test-utils |
| 位置 | 与源文件同级的 `__tests__/` 目录或 `*.test.ts` |
| 范围 | 请求层（state 适配/Cookie 携带/timeout）、iframe 通信层、关键组件（列表/表单）必须有单测 |
| 原则 | 不依赖真实后端，用 mock；组件测试断言渲染与交互 |
| 命名 | `xxx.test.ts`，测试用 `describe/it` 中文描述 |
| 交付 | 每个任务完成归档测试说明到 `../docs/研发内部/测试/T-XX-*.md` |

---

## 八、变更记录

| 日期 | 版本 | 变更内容 |
|---|---|---|
| 2026-12-14 | v1.0 | 初版，基于 D1（Naive UI）+ awesome-cursorrules 结构 + PRD |
| 2026-12-14 | v1.1 | 按用户确认修正：移除 JWT/token 逻辑，登录复用现有 /login + 同域 Cookie |
