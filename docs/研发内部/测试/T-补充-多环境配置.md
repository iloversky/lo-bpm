# 多环境配置补充 — 测试说明

> 对应变更：前后端多环境配置补充（用户追加需求）　|　测试日期：2026-12-14
> 环境：本地 Windows（Git Bash）+ Node v22.23.4 + npm 10.9.9；后端仅做静态配置验证（本机 JDK17，无生产库，完整启动留 T-26）
> 依据文档：`docs/部署运维/环境配置与切换说明.md`

## 一、测试范围

**测了**：后端四份 YAML 的语法、profile 覆盖合并结果、敏感数据零残留、生产 fail-fast 占位符；前端三环境构建、标题随环境切换、代理开关随环境切换、类型检查与单测。

**没测**：后端在 prod profile 下连真实库启动（无生产库、本机 JDK17 需兼容参数）——属 T-26 生产部署验证范围。

## 二、变更文件清单

**后端**（`activiti-api/src/main/resources/`）
- 改写 `application.yml`：全部环境相关项改为 `${ENV:示例默认值}` 占位符，示例值均为 `change-me`/`localhost`/`example.com` 等非真实值。
- 新增 `application-dev.yml` / `application-test.yml` / `application-prod.yml`。
  - prod 敏感项（数据库/邮箱/OA/EKP）占位符**无默认值** → fail-fast。
  - prod `debug: false`、`database-schema-update: false`、`oa.mock: false`、Session cookie 参数。

**前端**（`activiti-vue3/`）
- 新增 `.env.development` / `.env.test` / `.env.production`。
- 改写 `vite.config.ts`：`loadEnv(mode)` 读取 `VITE_USE_PROXY` / `VITE_PROXY_TARGET`，prod 不生成代理；代理路径集中在 `PROXY_PATHS`。
- `index.html` 标题改用 `%VITE_APP_TITLE%`；`env.d.ts` 补 `ImportMetaEnv` 类型；`package.json` 加 `dev:test`/`build:dev`/`build:test` 脚本。
- 注意：`defineConfig` 从 `vitest/config` 导入（保留 test 字段类型），`loadEnv` 必须从 `vite` 导入（vitest/config 未重新导出，曾因此构建失败，已修正）。

**文档**
- 新增 `docs/部署运维/环境配置与切换说明.md`（环境矩阵、变量清单、切换命令、生产发布清单）。
- 更新 `README.md`（工程结构/导航）、`docs/部署运维/生产部署配置说明.md` 3.1 节（指向实际配置键名）。

## 三、测试执行与结果

| 用例ID | 命令 / 步骤 | 预期 | 实际 | 通过 |
|---|---|---|---|---|
| CFG-01 | PyYAML 解析 4 个 yml | 语法正确 | 4 文件全部 OK，顶层键正确 | ✅ |
| CFG-02 | 模拟 Spring profile 合并 | dev/test/prod 覆盖项正确 | dev `oa.mock=true`、test/prod `oa.mock=false`、prod `db.url=${PROD_DB_URL}` 无默认值 | ✅ |
| CFG-03 | 敏感数据扫描（IP/域名/常见口令） | 无真实数据 | 仅命中 RFC 保留示例域 `example.com`（非真实），无 IP/真实口令 | ✅ |
| CFG-04 | prod 安全开关检查 | schema-update/debug/http 关闭 | prod `database-schema-update=false`、`debug=false`、`oa.mock=false` | ✅ |
| FE-01 | `npm run typecheck` | 无类型错误 | 退出码 0 | ✅ |
| FE-02 | `npm run test` | 3 条单测通过 | 1 文件 3 用例通过 | ✅ |
| FE-03 | `npx vite build --mode development/test` + `npm run build` | 三环境构建成功 | 三次均 `built` 成功 | ✅ |
| FE-04 | 检查三环境产物 `dist/index.html` 标题 | 标题随环境区分 | dev「（开发）」/ test「（测试）」/ prod 无后缀 | ✅ |
| FE-05 | `loadEnv` 读取三模式代理开关 | dev/test 代理开、prod 关 | dev→127.0.0.1:8889、test→test-backend:8889、prod→禁用 | ✅ |

关键输出（FE-04）：

```
[development] <title>Activiti 流程管理（开发）</title>
[test]        <title>Activiti 流程管理（测试）</title>
[production]  <title>Activiti 流程管理</title>
```

## 四、已知问题与遗留

1. **后端未做真实启动验证**：本机仅 JDK17、无生产数据库，prod 启动留到 T-26。配置结构已通过静态解析验证。
2. **示例值均为占位**：`change-me`/`localhost`/`example.com` 不是真实凭证，生产必须注入 `PROD_*` 环境变量，否则 fail-fast 启动失败。
3. **前端环境切换的边界**：生产产物不含代理/API 地址，切后端靠 Nginx `proxy_pass`，不在前端配置里改（已在说明文档强调）。

## 五、结论

☑ **通过**（后端为静态验证，生产启动留 T-26）

前后端多环境配置已就位且无真实凭证残留。环境切换方式、完整变量清单与生产发布清单见 `docs/部署运维/环境配置与切换说明.md`。
