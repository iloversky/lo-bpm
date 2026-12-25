# deploy/ — 生产部署产物

> 对应任务：T-26（同域反代配置 + 敏感配置外置）
> 配套文档：`docs/部署运维/生产部署配置说明.md`、`docs/部署运维/环境配置与切换说明.md`、`docs/研发内部/测试/T-26-生产部署验证.md`

## 文件清单

| 文件 | 用途 |
|---|---|
| `nginx/bpm-vue3.conf` | Nginx 同域反向代理配置（前端 SPA + 后端 `/api/**`、登录、设计器三态、存量接口） |
| `bpm-api.env.example` | 后端生产环境变量模板（`PROD_*` 占位符，无真实凭证） |
| `systemd/bpm-api.service` | 后端 systemd 服务单元模板（`EnvironmentFile` 注入敏感配置） |

## 部署步骤（概要）

### 1. 后端（bpm-api）

```bash
# 构建（JDK 21；Spring Boot 3.5 + Flowable 7.2）
cd bpm-api && mvn -B -DskipTests package

# 部署 JAR 与目录
mkdir -p /opt/bpm-api && cp target/bpm-api-0.0.1.jar /opt/bpm-api/

# 准备外置敏感配置（仓库仅提供模板，真实值由密钥管理/CI Secret 注入）
mkdir -p /etc/bpm
cp deploy/bpm-api.env.example /etc/bpm/bpm-api.env
chmod 600 /etc/bpm/bpm-api.env
# 编辑 /etc/bpm/bpm-api.env，将 REPLACE_WITH_* 替换为真实值

# systemd 托管
cp deploy/systemd/bpm-api.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now bpm-api
systemctl status bpm-api
```

> `application-prod.yml` 中所有 `${PROD_*}` 均无默认值，敏感变量缺失时启动直接失败（fail-fast）；生产必须使用 JDK 21。

### 2. 前端（bpm-vue3）

```bash
cd bpm-vue3
npm ci
npm run build        # 生成 dist/（production：无代理、同域相对路径）
mkdir -p /opt/bpm-vue3
cp -r dist /opt/bpm-vue3/
```

### 3. Nginx

```bash
cp deploy/nginx/bpm-vue3.conf /etc/nginx/conf.d/
# 按实际环境修改：server_name、证书路径、root 路径、后端 upstream 地址
nginx -t
systemctl reload nginx
```

配置要点：

- 前端 SPA 与后端必须**同域**，浏览器自动携带 `JSESSIONID`，不使用 JWT / CORS（仅保留 `/api/**` 白名单 CORS）。
- `GET /login` 返回 Vue 登录页，`POST /login` 代理到后端现有 `UserController.checkLogin`。
- 四期起经典设计器与旧接口已下线：不再反代 `/editor-app/`、`/modalService/`、`/modeler*`、`/showInstModeler.html`、`/procOperate/`、`/restOperate/`；仅保留 `/static/`、`/api/`。
- 新版设计器入口为 `/designer-v2`，接口为 `/api/designer/**`。
- `/api/v1/**` 鉴权：`Authorization: Bearer <accessToken>`（`/api/v1/auth/token` 公开）；`/api/v1/flow/**` 额外允许已登录浏览器 Session。
- `proxy_redirect` 把后端 302 的绝对地址改写为当前协议 + 同域 Host，HTTPS 下不降级、不暴露后端端口。
- 状态变更 `/api/**` 接口启用 CSRF 双提交（`XSRF-TOKEN` Cookie + `X-XSRF-TOKEN` 请求头），前端已自动注入。
- 生产必须开启 HTTPS 并设置 `SESSION_COOKIE_SECURE=true`；Nginx 已加基础安全响应头。
- `client_max_body_size 20m` 覆盖导入 `.bpmn` 与设计器保存。
- 多实例部署时开启 upstream `ip_hash`（本期 Session 存 Tomcat 内存，未引入 Redis）。

## 上线验证

按 `docs/部署运维/生产部署配置说明.md` 第五节逐项验证，预期结果与本地实测记录见 `docs/研发内部/测试/T-26-生产部署验证.md`、`docs/研发内部/测试/T-27-全量联调.md`。
