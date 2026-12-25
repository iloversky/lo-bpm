# AGENTS.md — bpm-vue3 前端工程 AI 入口

> 本文件是 AI 编码工具在本工程的入口约定。动手前必须读完下列规则源。

## 必读规则源（按顺序）

1. `.cursorrules` — Cursor/通用 AI 规则（技术栈、编码规范、iframe 通信、禁止事项）
2. `docs/AI技术契约.md` — 工程级 AI 技术契约（完整版：目录、类型、测试、变更记录）

## 一句话约定

- Vue 3 Composition API + TypeScript strict + Naive UI（唯一组件库）+ Vite + Pinia + Vue Router 4。
- 现有后端接口零改动；只消费 `../docs/研发内部/PRD.md` 列出的接口与新增 JSON 列表接口。
- 设计器用同域 iframe（方案 A），`postMessage` 通信，绝不复制 editor-app 静态文件。
- 每个功能完成后必须提供测试说明（模板见 `../docs/研发内部/测试规范与说明.md`）。
- 交流、注释、文档使用简体中文。

详细规则见上述文件，此处不重复。
