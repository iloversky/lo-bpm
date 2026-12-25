# AGENTS.md — bpm-api 后端工程 AI 入口

> 本文件是 AI 编码工具在本工程的**入口约定**。动手前必须读完下列规则源。

## 必读规则源（按顺序）

1. `docs/AI技术契约.md` — 工程级 AI 技术契约（分层、新增接口、测试、审查流程）
2. `.ai-rules/dev-standard.md` — 编码强制规范（《阿里巴巴 Java 开发手册》黄山版）
3. `.ai-rules/review/` — 完整规约细则（按主题：naming-format / oop-collections / concurrency / exception-log / mysql-security / unit-test-design）

## 一句话约定

- 本工程遵循《阿里巴巴 Java 开发手册》黄山版，所有新增代码逐条遵守【强制】项。
- 现有业务接口零改动；只新增 `docs/AI技术契约.md` 第五节列出的接口。
- 每个功能完成后必须提供测试说明文档（模板见 `../docs/研发内部/测试规范与说明.md`）。
- 交流、注释、文档使用简体中文。

详细规则见上述文件，此处不重复。
