-- 三期 B-06：流程定义治理归属元数据（MySQL 8 / PostgreSQL）
CREATE TABLE IF NOT EXISTS bpm_process_definition_meta (
  id             varchar(64)  NOT NULL,
  system_code    varchar(32)  NOT NULL COMMENT '归属业务系统编码（流程模板分类）',
  process_key    varchar(128) NOT NULL COMMENT '流程定义 KEY',
  process_name   varchar(255) DEFAULT NULL,
  definition_id  varchar(64)  NOT NULL COMMENT '引擎流程定义 ID',
  deployment_id  varchar(64)  DEFAULT NULL,
  version        int          NOT NULL COMMENT '发布版本号',
  status         varchar(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / SUPERSEDED / OFFLINE / DELETED',
  bpmn_xml_hash  varchar(64)  DEFAULT NULL,
  change_log     varchar(1000) DEFAULT NULL,
  created_by     varchar(64)  DEFAULT NULL,
  created_at     datetime     DEFAULT NULL,
  updated_at     datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_def_meta_def (definition_id),
  KEY idx_bpm_def_meta_owner (system_code, process_key, version),
  KEY idx_bpm_def_meta_status (system_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='流程定义治理元数据（B-06）';

-- PostgreSQL 段（默认注释）
-- CREATE TABLE IF NOT EXISTS bpm_process_definition_meta (
--   id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, process_key varchar(128) NOT NULL,
--   process_name varchar(255), definition_id varchar(64) NOT NULL UNIQUE, deployment_id varchar(64),
--   version integer NOT NULL, status varchar(16) NOT NULL DEFAULT 'ACTIVE', bpmn_xml_hash varchar(64),
--   change_log varchar(1000), created_by varchar(64), created_at timestamp, updated_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_def_meta_owner ON bpm_process_definition_meta (system_code, process_key, version);
-- CREATE INDEX IF NOT EXISTS idx_bpm_def_meta_status ON bpm_process_definition_meta (system_code, status);