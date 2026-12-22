-- 业务系统 / Token 资源级授权（引擎系统别 + 流程模板）
-- subject_type: SYSTEM / TOKEN；grant_type: CATEGORY（act_system.id）/ PROCESS（流程 processKey）
CREATE TABLE IF NOT EXISTS bpm_resource_grant (
  id VARCHAR(64) NOT NULL PRIMARY KEY,
  subject_type VARCHAR(16) NOT NULL,
  subject_id VARCHAR(64) NOT NULL,
  grant_type VARCHAR(16) NOT NULL,
  grant_value VARCHAR(128) NOT NULL,
  created_by VARCHAR(64),
  created_at TIMESTAMP NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_resource_grant ON bpm_resource_grant (subject_type, subject_id, grant_type, grant_value);
CREATE INDEX IF NOT EXISTS idx_bpm_resource_grant_subject ON bpm_resource_grant (subject_type, subject_id);