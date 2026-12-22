-- 四期 Q-19~Q-25：独立 BPM 服务配置中心（MySQL 8）
CREATE TABLE IF NOT EXISTS bpm_config_item (
  id          varchar(64)  NOT NULL,
  scope_type  varchar(16)  NOT NULL COMMENT 'GLOBAL / SYSTEM / PROCESS / NODE',
  scope_key   varchar(128) NOT NULL DEFAULT 'GLOBAL',
  config_key  varchar(128) NOT NULL,
  config_value text        NOT NULL,
  value_type  varchar(16)  NOT NULL DEFAULT 'STRING' COMMENT 'STRING / JSON / NUMBER / BOOLEAN / SECRET',
  secret      tinyint      NOT NULL DEFAULT 0,
  description varchar(500) DEFAULT NULL,
  version     int          NOT NULL DEFAULT 1,
  enabled     tinyint      NOT NULL DEFAULT 1,
  created_by  varchar(64)  DEFAULT NULL,
  created_at  datetime     DEFAULT NULL,
  updated_by  varchar(64)  DEFAULT NULL,
  updated_at  datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_config_scope_key (scope_type, scope_key, config_key),
  KEY idx_bpm_config_key (config_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='系统配置中心配置项（Q-20）';

CREATE TABLE IF NOT EXISTS bpm_config_audit (
  id          varchar(64)  NOT NULL,
  item_id     varchar(64)  DEFAULT NULL,
  scope_type  varchar(16)  NOT NULL,
  scope_key   varchar(128) NOT NULL,
  config_key  varchar(128) NOT NULL,
  action      varchar(16)  NOT NULL COMMENT 'CREATE / UPDATE / ROLLBACK / DELETE',
  old_value   text         DEFAULT NULL,
  new_value   text         DEFAULT NULL,
  operator    varchar(64)  DEFAULT NULL,
  created_at  datetime     NOT NULL,
  PRIMARY KEY (id),
  KEY idx_bpm_config_audit_key (config_key, created_at),
  KEY idx_bpm_config_audit_item (item_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='系统配置中心变更审计（Q-20）';

CREATE TABLE IF NOT EXISTS bpm_identity_interface (
  id                 varchar(64)  NOT NULL,
  system_code        varchar(32)  NOT NULL DEFAULT 'GLOBAL',
  interface_code     varchar(32)  NOT NULL COMMENT 'USER_LOOKUP / ORG_TREE / USER_LEADER / ORG_LEADER / ROLE_USERS',
  name               varchar(100) DEFAULT NULL,
  base_url           varchar(512) NOT NULL,
  path               varchar(512) NOT NULL,
  http_method        varchar(10)  NOT NULL DEFAULT 'GET',
  auth_type          varchar(16)  NOT NULL DEFAULT 'NONE',
  auth_username      varchar(128) DEFAULT NULL,
  auth_secret        varchar(1024) DEFAULT NULL,
  connect_timeout_ms int          NOT NULL DEFAULT 3000,
  read_timeout_ms    int          NOT NULL DEFAULT 5000,
  cache_ttl_seconds  int          NOT NULL DEFAULT 60,
  field_mapping_json varchar(2000) DEFAULT NULL,
  enabled            tinyint      NOT NULL DEFAULT 1,
  version            int          NOT NULL DEFAULT 1,
  created_by         varchar(64)  DEFAULT NULL,
  created_at         datetime     DEFAULT NULL,
  updated_by         varchar(64)  DEFAULT NULL,
  updated_at         datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_identity_iface (system_code, interface_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='外部身份五类接口配置（Q-24）';