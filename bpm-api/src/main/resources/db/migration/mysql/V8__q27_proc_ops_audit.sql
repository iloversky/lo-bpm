-- 四期 Q-27：管理员流程运维审计（MySQL 8）
CREATE TABLE IF NOT EXISTS bpm_proc_ops_audit (
  id            varchar(64)  NOT NULL,
  operator      varchar(64)  NOT NULL,
  proc_inst_id  varchar(64)  DEFAULT NULL,
  proc_def_id   varchar(128) DEFAULT NULL,
  task_id       varchar(64)  DEFAULT NULL,
  action        varchar(32)  NOT NULL COMMENT 'TERMINATE / REASSIGN / JUMP / START_AT',
  target        varchar(255) DEFAULT NULL,
  reason        varchar(500) NOT NULL,
  result        varchar(16)  NOT NULL COMMENT 'SUCCESS / FAIL',
  error_message varchar(1000) DEFAULT NULL,
  client_ip     varchar(64)  DEFAULT NULL,
  created_at    datetime     NOT NULL,
  PRIMARY KEY (id),
  KEY idx_proc_ops_audit_inst (proc_inst_id, created_at),
  KEY idx_proc_ops_audit_time (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='管理员流程运维审计（Q-27~Q-30）';