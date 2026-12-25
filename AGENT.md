# AGENT.md — lo-bpm 工作区 AI 入口

> 本文件是 AI 工具在整个 `lo-bpm` 工作区的**顶层入口约定**。
> 任何 AI 编码/文档工作开始前，先读本文件，再按任务性质加载对应子工程规则。

## 一、工作区结构

| 目录 | 角色 | AI 规则入口 |
|---|---|---|
| `docs/` | 公共文档（PRD、开发计划、部署、测试规范） | 直接阅读对应文档 |
| `bpm-api/` | 新后端工程（Java） | `bpm-api/AGENTS.md`、`CLAUDE.md`、`.trae/rules/alibaba-java.md` |
| `bpm-vue3/` | 新前端工程（Vue3） | `bpm-vue3/AGENTS.md`、`.cursorrules` |

> 原参考工程 `activitiservice/` 已于 2026-12-21 清理；历史架构说明仍保留在 `docs/研发内部/activitiservice-工程理解与前后端拆分分析.md`，当前实现以 `bpm-api/` 与 `bpm-vue3/` 为准。

## 二、必读顺序

1. 先读 `README.md`（总索引）了解文档体系。
2. 判断任务归属：
   - **需求/计划/进度/部署/测试** → 读 `docs/` 下对应公共文档。
   - **后端代码** → 进入 `bpm-api/`，按该目录 `AGENTS.md` 加载规约（alibaba-java 黄山版）。
   - **前端代码** → 进入 `bpm-vue3/`，按该目录 `AGENTS.md` 与 `.cursorrules` 执行（awesome-cursorrules 风格）。
3. 跨端任务（如联调、接口契约变更）同时读两端契约与 `docs/研发内部/PRD.md`。

## 三、全局硬性约定

- 交流、注释、文档一律**简体中文**。
- 现有后端接口（`/api/**`、`/api/v1/**`、`/api/designer/**`、`/api/admin/**`）对外口径**零破坏**；只允许 PRD 列出的最小新增。（`/restOperate/**`、`/procOperate/**` 已于四期删除，不再作为约束对象）
- 流程设计器采用**方案 A**（iframe 嵌入旧设计器），不得重写画布、不得复制 `editor-app` 静态文件。
- 每个功能完成后必须归档测试说明到 `docs/研发内部/测试/T-XX-*.md`，并更新 `docs/研发内部/开发计划与进度追踪.md`。
- 不主动修改未被要求的文件；发现旧代码问题在交付说明中提示。
- 不读取、不传播明文凭证（原工程 `buildDockerImageDev.sh`、`application.yml` 含明文密码/token，视为敏感信息）。

## 四、公共文档清单

- `docs/研发内部/activitiservice-工程理解与前后端拆分分析.md` — 源头架构分析
- `docs/研发内部/PRD.md` — 需求基线（FR-01~FR-05、验收标准）
- `docs/研发内部/开发计划与进度追踪.md` — 唯一进度源（28 个任务）
- `docs/部署运维/生产部署配置说明.md` — 同域反代 + 现有 Session（无 JWT）
- `docs/研发内部/测试规范与说明.md` — 测试规范与模板

## 五、变更记录

| 日期 | 内容 |
|---|---|
| 2026-12-14 | 初版，补齐此前空文件，建立工作区级 AI 入口 |
