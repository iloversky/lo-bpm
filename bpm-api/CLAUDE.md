# CLAUDE.md

本项目遵循《阿里巴巴Java开发手册》（黄山版）。工作前必须阅读：

- `.ai-rules/dev-standard.md` — 编码强制规范，编写/修改任何 Java 代码时逐条遵守。
- `.ai-rules/review/` — 完整规约细则，复杂场景写法确认与代码审查时按主题加载（naming-format / oop-collections / concurrency / exception-log / mysql-security / unit-test-design）。

用户要求代码审查时，按 `AGENTS.md` 中「审查代码时（Review 态）」的流程执行（圈定范围 → 可选运行 `python3 .ai-rules/scan.py` 预扫描 → 逐条对照规约 → 输出分级报告，每条违规含文件:行号、规则编号、修复示例）。报告用简体中文。
