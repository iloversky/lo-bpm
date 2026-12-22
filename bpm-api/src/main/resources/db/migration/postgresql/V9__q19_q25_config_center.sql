-- 四期 Q-19~Q-25：独立 BPM 服务配置中心（PostgreSQL）
CREATE TABLE IF NOT EXISTS bpm_config_item (
  id varchar(64) PRIMARY KEY,
  scope_type varchar(16) NOT NULL,
  scope_key varchar(128) NOT NULL DEFAULT 'GLOBAL',
  config_key varchar(128) NOT NULL,
  config_value text NOT NULL,
  value_type varchar(16) NOT NULL DEFAULT 'STRING',
  secret smallint NOT NULL DEFAULT 0,
  description varchar(500),
  version integer NOT NULL DEFAULT 1,
  enabled smallint NOT NULL DEFAULT 1,
  created_by varchar(64),
  created_at timestamp,
  updated_by varchar(64),
  updated_at timestamp,
  CONSTRAINT uk_bpm_config_scope_key UNIQUE (scope_type, scope_key, config_key)
);
CREATE INDEX IF NOT EXISTS idx_bpm_config_key ON bpm_config_item (config_key);
CREATE TABLE IF NOT EXISTS bpm_config_audit (
  id varchar(64) PRIMARY KEY,
  item_id varchar(64),
  scope_type varchar(16) NOT NULL,
  scope_key varchar(128) NOT NULL,
  config_key varchar(128) NOT NULL,
  action varchar(16) NOT NULL,
  old_value text,
  new_value text,
  operator varchar(64),
  created_at timestamp NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bpm_config_audit_key ON bpm_config_audit (config_key, created_at);
CREATE INDEX IF NOT EXISTS idx_bpm_config_audit_item ON bpm_config_audit (item_id, created_at);
CREATE TABLE IF NOT EXISTS bpm_identity_interface (
  id varchar(64) PRIMARY KEY,
  system_code varchar(32) NOT NULL DEFAULT 'GLOBAL',
  interface_code varchar(32) NOT NULL,
  name varchar(100),
  base_url varchar(512) NOT NULL,
  path varchar(512) NOT NULL,
  http_method varchar(10) NOT NULL DEFAULT 'GET',
  auth_type varchar(16) NOT NULL DEFAULT 'NONE',
  auth_username varchar(128),
  auth_secret varchar(1024),
  connect_timeout_ms integer NOT NULL DEFAULT 3000,
  read_timeout_ms integer NOT NULL DEFAULT 5000,
  cache_ttl_seconds integer NOT NULL DEFAULT 60,
  field_mapping_json varchar(2000),
  enabled smallint NOT NULL DEFAULT 1,
  version integer NOT NULL DEFAULT 1,
  created_by varchar(64),
  created_at timestamp,
  updated_by varchar(64),
  updated_at timestamp,
  CONSTRAINT uk_bpm_identity_iface UNIQUE (system_code, interface_code)
);