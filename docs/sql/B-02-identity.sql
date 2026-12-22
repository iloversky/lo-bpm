-- 三期 B-02：参与者解析（外部身份接口）配置与解析日志（MySQL 8 / PostgreSQL）
-- 约定：
--   1) 业务系统身份接口配置按 system_code 唯一；auth_secret 使用 AES-GCM 加密后存储（密文前缀 enc:v1:）；
--   2) 解析日志只记录表达式与结果摘要，不落人员敏感明细；写入失败不阻断业务；
--   3) 不使用方言函数，主键服务端 UUID，CREATE TABLE IF NOT EXISTS 可重复执行。

-- ============================================================
-- MySQL 8
-- ============================================================
CREATE TABLE IF NOT EXISTS bpm_identity_config (
  id                       varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code              varchar(32)  NOT NULL COMMENT '所属业务系统编码',
  base_url                 varchar(512) NOT NULL COMMENT '外部身份系统基础地址',
  paths_json               varchar(1000) DEFAULT NULL,
  auth_type                varchar(16)  NOT NULL DEFAULT 'NONE' COMMENT 'NONE / BASIC / BEARER / AK_SK / HMAC',
  auth_username            varchar(128) DEFAULT NULL COMMENT 'Basic 用户名',
  auth_secret              varchar(1024) DEFAULT NULL COMMENT '加密后的凭据（密码 / Token / SecretKey）',
  access_key               varchar(128) DEFAULT NULL COMMENT 'AK-SK / HMAC 的 AccessKey',
  connect_timeout_ms       int          NOT NULL DEFAULT 3000 COMMENT '连接超时（毫秒）',
  read_timeout_ms          int          NOT NULL DEFAULT 5000 COMMENT '读取超时（毫秒）',
  retry_count              int          NOT NULL DEFAULT 1 COMMENT '失败重试次数',
  cache_ttl_seconds        int          NOT NULL DEFAULT 60 COMMENT '正向缓存 TTL（秒）',
  cache_max_size           int          NOT NULL DEFAULT 10000 COMMENT '本地缓存最大条目',
  negative_cache_seconds   int          NOT NULL DEFAULT 5 COMMENT '失败负缓存 TTL（秒）',
  failure_threshold        int          NOT NULL DEFAULT 3 COMMENT '熔断失败阈值',
  open_duration_seconds    int          NOT NULL DEFAULT 30 COMMENT '熔断打开时长（秒）',
  empty_policy             varchar(32)  NOT NULL DEFAULT 'FAIL' COMMENT '空审批人策略：FAIL / AUTO_PASS / ADMIN_FALLBACK',
  fallback_admin           varchar(64)  DEFAULT NULL COMMENT 'ADMIN_FALLBACK 兜底账号',
  enabled                  tinyint      NOT NULL DEFAULT 1 COMMENT '是否启用 1/0',
  version                  int          NOT NULL DEFAULT 1 COMMENT '乐观锁版本号',
  created_by               varchar(64)  DEFAULT NULL COMMENT '创建人',
  created_at               datetime     DEFAULT NULL COMMENT '创建时间',
  updated_by               varchar(64)  DEFAULT NULL COMMENT '更新人',
  updated_at               datetime     DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_identity_config_system (system_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='业务系统外部身份接口配置（B-02）';

CREATE TABLE IF NOT EXISTS bpm_identity_resolve_log (
  id              varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code     varchar(32)  NOT NULL COMMENT '业务系统编码',
  expression      varchar(512) NOT NULL COMMENT '参与者表达式（脱敏截断）',
  resolve_type    varchar(32)  NOT NULL COMMENT 'USER / ROLE / DEPT_LEADER / ORG_LEADER / INITIATOR_LEADER / EXPRESSION / CUSTOM',
  success         tinyint      NOT NULL DEFAULT 1 COMMENT '是否解析成功 1/0',
  degraded        tinyint      NOT NULL DEFAULT 0 COMMENT '是否降级结果 1/0',
  cache_hit       tinyint      NOT NULL DEFAULT 0 COMMENT '是否缓存命中 1/0',
  result_count    int          NOT NULL DEFAULT 0 COMMENT '解析出的人员数量',
  duration_ms     bigint       NOT NULL DEFAULT 0 COMMENT '解析耗时（毫秒）',
  empty_policy    varchar(32)  DEFAULT NULL COMMENT '生效的空审批人策略',
  error_message   varchar(1000) DEFAULT NULL COMMENT '失败 / 降级原因',
  created_at      datetime     DEFAULT NULL COMMENT '记录时间',
  PRIMARY KEY (id),
  KEY idx_bpm_identity_log_system (system_code, created_at),
  KEY idx_bpm_identity_log_type (resolve_type, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='参与者解析审计日志（B-02）';

-- ============================================================
-- -- PostgreSQL
-- -- ============================================================
-- CREATE TABLE IF NOT EXISTS bpm_identity_config (
--   id                       varchar(64)  NOT NULL,
--   system_code              varchar(32)  NOT NULL,
--   base_url                 varchar(512) NOT NULL,
--   paths_json               varchar(1000) DEFAULT NULL,
--   auth_type                varchar(16)  NOT NULL DEFAULT 'NONE',
--   auth_username            varchar(128),
--   auth_secret              varchar(1024),
--   access_key               varchar(128),
--   connect_timeout_ms       integer      NOT NULL DEFAULT 3000,
--   read_timeout_ms          integer      NOT NULL DEFAULT 5000,
--   retry_count              integer      NOT NULL DEFAULT 1,
--   cache_ttl_seconds        integer      NOT NULL DEFAULT 60,
--   cache_max_size           integer      NOT NULL DEFAULT 10000,
--   negative_cache_seconds   integer      NOT NULL DEFAULT 5,
--   failure_threshold        integer      NOT NULL DEFAULT 3,
--   open_duration_seconds    integer      NOT NULL DEFAULT 30,
--   empty_policy             varchar(32)  NOT NULL DEFAULT 'FAIL',
--   fallback_admin           varchar(64),
--   enabled                  smallint     NOT NULL DEFAULT 1,
--   version                  integer      NOT NULL DEFAULT 1,
--   created_by               varchar(64),
--   created_at               timestamp    DEFAULT NULL,
--   updated_by               varchar(64),
--   updated_at               timestamp    DEFAULT NULL,
--   CONSTRAINT pk_bpm_identity_config PRIMARY KEY (id),
--   CONSTRAINT uk_bpm_identity_config_system UNIQUE (system_code)
-- );
-- 
-- CREATE TABLE IF NOT EXISTS bpm_identity_resolve_log (
--   id              varchar(64)  NOT NULL,
--   system_code     varchar(32)  NOT NULL,
--   expression      varchar(512) NOT NULL,
--   resolve_type    varchar(32)  NOT NULL,
--   success         smallint     NOT NULL DEFAULT 1,
--   degraded        smallint     NOT NULL DEFAULT 0,
--   cache_hit       smallint     NOT NULL DEFAULT 0,
--   result_count    integer      NOT NULL DEFAULT 0,
--   duration_ms     bigint       NOT NULL DEFAULT 0,
--   empty_policy    varchar(32),
--   error_message   varchar(1000),
--   created_at      timestamp    DEFAULT NULL,
--   CONSTRAINT pk_bpm_identity_resolve_log PRIMARY KEY (id)
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_identity_log_system ON bpm_identity_resolve_log (system_code, created_at);
-- CREATE INDEX IF NOT EXISTS idx_bpm_identity_log_type ON bpm_identity_resolve_log (resolve_type, created_at);
-- 
