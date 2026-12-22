CREATE TABLE IF NOT EXISTS bpm_identity_config (
  id                       varchar(64)  NOT NULL,
  system_code              varchar(32)  NOT NULL,
  base_url                 varchar(512) NOT NULL,
  paths_json               varchar(1000) DEFAULT NULL,
  auth_type                varchar(16)  NOT NULL DEFAULT 'NONE',
  auth_username            varchar(128),
  auth_secret              varchar(1024),
  access_key               varchar(128),
  connect_timeout_ms       integer      NOT NULL DEFAULT 3000,
  read_timeout_ms          integer      NOT NULL DEFAULT 5000,
  retry_count              integer      NOT NULL DEFAULT 1,
  cache_ttl_seconds        integer      NOT NULL DEFAULT 60,
  cache_max_size           integer      NOT NULL DEFAULT 10000,
  negative_cache_seconds   integer      NOT NULL DEFAULT 5,
  failure_threshold        integer      NOT NULL DEFAULT 3,
  open_duration_seconds    integer      NOT NULL DEFAULT 30,
  empty_policy             varchar(32)  NOT NULL DEFAULT 'FAIL',
  fallback_admin           varchar(64),
  enabled                  smallint     NOT NULL DEFAULT 1,
  version                  integer      NOT NULL DEFAULT 1,
  created_by               varchar(64),
  created_at               timestamp    DEFAULT NULL,
  updated_by               varchar(64),
  updated_at               timestamp    DEFAULT NULL,
  CONSTRAINT pk_bpm_identity_config PRIMARY KEY (id),
  CONSTRAINT uk_bpm_identity_config_system UNIQUE (system_code)
);
CREATE TABLE IF NOT EXISTS bpm_identity_resolve_log (
  id              varchar(64)  NOT NULL,
  system_code     varchar(32)  NOT NULL,
  expression      varchar(512) NOT NULL,
  resolve_type    varchar(32)  NOT NULL,
  success         smallint     NOT NULL DEFAULT 1,
  degraded        smallint     NOT NULL DEFAULT 0,
  cache_hit       smallint     NOT NULL DEFAULT 0,
  result_count    integer      NOT NULL DEFAULT 0,
  duration_ms     bigint       NOT NULL DEFAULT 0,
  empty_policy    varchar(32),
  error_message   varchar(1000),
  created_at      timestamp    DEFAULT NULL,
  CONSTRAINT pk_bpm_identity_resolve_log PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_bpm_identity_log_system ON bpm_identity_resolve_log (system_code, created_at);
CREATE INDEX IF NOT EXISTS idx_bpm_identity_log_type ON bpm_identity_resolve_log (resolve_type, created_at);

