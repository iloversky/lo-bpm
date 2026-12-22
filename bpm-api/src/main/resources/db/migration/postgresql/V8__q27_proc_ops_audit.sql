-- 四期 Q-27：管理员流程运维审计（PostgreSQL）
CREATE TABLE IF NOT EXISTS bpm_proc_ops_audit (
  id            varchar(64) PRIMARY KEY,
  operator      varchar(64) NOT NULL,
  proc_inst_id  varchar(64),
  proc_def_id   varchar(128),
  task_id       varchar(64),
  action        varchar(32) NOT NULL,
  target        varchar(255),
  reason        varchar(500) NOT NULL,
  result        varchar(16) NOT NULL,
  error_message varchar(1000),
  client_ip     varchar(64),
  created_at    timestamp NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_proc_ops_audit_inst ON bpm_proc_ops_audit (proc_inst_id, created_at);
CREATE INDEX IF NOT EXISTS idx_proc_ops_audit_time ON bpm_proc_ops_audit (created_at);