-- 三期 B-01：鉴权与租户底座建表脚本（MySQL 8 / PostgreSQL）
-- 约定：
--   1) 新表统一 bpm_ 前缀；字段/时间由 Java 传入，不使用方言函数；
--   2) 主键使用 varchar(64)（服务端生成 UUID），避免 MySQL / PG 自增差异；
--   3) 敏感信息：bpm_system.app_secret_hash 仅存 PBKDF2 哈希，bpm_api_token.token_hash 仅存 SHA-256 哈希，
--      明文 Token / AppSecret 只在创建 / 轮换响应中返回一次。
--   4) CREATE TABLE IF NOT EXISTS，可重复执行。

-- ============================================================
-- MySQL 8
-- ============================================================
CREATE TABLE IF NOT EXISTS bpm_system (
  id                varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code       varchar(32)  NOT NULL COMMENT '业务系统编码（同时作为流程模板分类与租户隔离键）',
  system_name       varchar(100) NOT NULL COMMENT '业务系统名称',
  process_category  varchar(64)  NOT NULL COMMENT '流程模板分类（默认等同 system_code）',
  contact           varchar(100) DEFAULT NULL COMMENT '联系人',
  status            varchar(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  app_key           varchar(64)  NOT NULL COMMENT '接入账号 appKey',
  app_secret_hash   varchar(255) NOT NULL COMMENT 'appSecret 的 PBKDF2 哈希',
  allowed_scopes    varchar(512) NOT NULL DEFAULT '*' COMMENT '允许的接口权限范围（逗号分隔）',
  token_ttl_minutes int          NOT NULL DEFAULT 60 COMMENT 'Access Token 有效期（分钟）',
  ip_whitelist      varchar(1000) DEFAULT NULL COMMENT 'IP 白名单（逗号分隔，Q-19 启用）',
  created_by        varchar(64)  DEFAULT NULL COMMENT '创建人',
  created_at        datetime     DEFAULT NULL COMMENT '创建时间',
  updated_at        datetime     DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_system_code (system_code),
  UNIQUE KEY uk_bpm_system_app_key (app_key),
  KEY idx_bpm_system_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='业务系统注册（B-01）';

CREATE TABLE IF NOT EXISTS bpm_api_token (
  id           varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code  varchar(32)  NOT NULL COMMENT '所属业务系统编码',
  token_type   varchar(16)  NOT NULL COMMENT 'ACCESS（短期换取）/ STATIC（静态 API Token）',
  token_prefix varchar(32)  NOT NULL COMMENT 'Token 前缀（脱敏展示 / 排查用）',
  token_hash   varchar(64)  NOT NULL COMMENT 'Token 明文 SHA-256 哈希',
  scopes       varchar(512) NOT NULL DEFAULT '*' COMMENT '权限范围（逗号分隔）',
  status       varchar(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / REVOKED',
  expires_at   datetime     DEFAULT NULL COMMENT '过期时间，NULL 表示长期有效',
  created_by   varchar(64)  DEFAULT NULL COMMENT '签发人',
  created_at   datetime     DEFAULT NULL COMMENT '创建时间',
  last_used_at datetime     DEFAULT NULL COMMENT '最近使用时间',
  revoked_at   datetime     DEFAULT NULL COMMENT '吊销时间',
  rotated_from varchar(64)  DEFAULT NULL COMMENT '轮换来源 Token id',
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_api_token_hash (token_hash),
  KEY idx_bpm_api_token_system (system_code, status),
  KEY idx_bpm_api_token_prefix (token_prefix)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='业务系统 API Token（B-01）';

CREATE TABLE IF NOT EXISTS bpm_api_audit_log (
  id             varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code    varchar(32)  DEFAULT NULL COMMENT '业务系统编码',
  token_id       varchar(64)  DEFAULT NULL COMMENT 'Token id（不记录明文）',
  action         varchar(64)  NOT NULL COMMENT '动作：SYSTEM_REGISTER / TOKEN_ISSUE / TOKEN_EXCHANGE / TOKEN_ROTATE / TOKEN_REVOKE / API_ACCESS / AUTH_DENIED 等',
  target         varchar(255) DEFAULT NULL COMMENT '操作目标（系统编码 / Token id / 请求路径）',
  result         varchar(32)  NOT NULL COMMENT 'SUCCESS / DENIED / SHADOW_DENIED / ERROR',
  request_uri    varchar(512) DEFAULT NULL COMMENT '请求路径（脱敏，无查询串）',
  request_method varchar(16)  DEFAULT NULL COMMENT 'HTTP 方法',
  client_ip      varchar(64)  DEFAULT NULL COMMENT '客户端 IP',
  detail         varchar(1000) DEFAULT NULL COMMENT '补充信息（禁止写入明文 Token / Secret）',
  created_at     datetime     DEFAULT NULL COMMENT '记录时间',
  PRIMARY KEY (id),
  KEY idx_bpm_audit_system_time (system_code, created_at),
  KEY idx_bpm_audit_action_time (action, created_at),
  KEY idx_bpm_audit_token (token_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='BPM 接口鉴权与操作审计日志（B-01）';

-- ============================================================
-- PostgreSQL（DB_TYPE=pgsql）
-- ============================================================
-- CREATE TABLE IF NOT EXISTS bpm_system (
--   id varchar(64) NOT NULL PRIMARY KEY,
--   system_code varchar(32) NOT NULL,
--   system_name varchar(100) NOT NULL,
--   process_category varchar(64) NOT NULL,
--   contact varchar(100),
--   status varchar(16) NOT NULL DEFAULT 'ENABLED',
--   app_key varchar(64) NOT NULL,
--   app_secret_hash varchar(255) NOT NULL,
--   allowed_scopes varchar(512) NOT NULL DEFAULT '*',
--   token_ttl_minutes integer NOT NULL DEFAULT 60,
--   ip_whitelist varchar(1000),
--   created_by varchar(64),
--   created_at timestamp,
--   updated_at timestamp
-- );
-- CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_system_code ON bpm_system (system_code);
-- CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_system_app_key ON bpm_system (app_key);
-- CREATE INDEX IF NOT EXISTS idx_bpm_system_status ON bpm_system (status);
--
-- CREATE TABLE IF NOT EXISTS bpm_api_token (
--   id varchar(64) NOT NULL PRIMARY KEY,
--   system_code varchar(32) NOT NULL,
--   token_type varchar(16) NOT NULL,
--   token_prefix varchar(32) NOT NULL,
--   token_hash varchar(64) NOT NULL,
--   scopes varchar(512) NOT NULL DEFAULT '*',
--   status varchar(16) NOT NULL DEFAULT 'ACTIVE',
--   expires_at timestamp,
--   created_by varchar(64),
--   created_at timestamp,
--   last_used_at timestamp,
--   revoked_at timestamp,
--   rotated_from varchar(64)
-- );
-- CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_api_token_hash ON bpm_api_token (token_hash);
-- CREATE INDEX IF NOT EXISTS idx_bpm_api_token_system ON bpm_api_token (system_code, status);
-- CREATE INDEX IF NOT EXISTS idx_bpm_api_token_prefix ON bpm_api_token (token_prefix);
--
-- CREATE TABLE IF NOT EXISTS bpm_api_audit_log (
--   id varchar(64) NOT NULL PRIMARY KEY,
--   system_code varchar(32),
--   token_id varchar(64),
--   action varchar(64) NOT NULL,
--   target varchar(255),
--   result varchar(32) NOT NULL,
--   request_uri varchar(512),
--   request_method varchar(16),
--   client_ip varchar(64),
--   detail varchar(1000),
--   created_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_audit_system_time ON bpm_api_audit_log (system_code, created_at);
-- CREATE INDEX IF NOT EXISTS idx_bpm_audit_action_time ON bpm_api_audit_log (action, created_at);
-- CREATE INDEX IF NOT EXISTS idx_bpm_audit_token ON bpm_api_audit_log (token_id);