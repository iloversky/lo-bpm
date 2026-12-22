CREATE TABLE IF NOT EXISTS bpm_process_definition_meta (
  id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, process_key varchar(128) NOT NULL,
  process_name varchar(255), definition_id varchar(64) NOT NULL UNIQUE, deployment_id varchar(64),
  version integer NOT NULL, status varchar(16) NOT NULL DEFAULT 'ACTIVE', bpmn_xml_hash varchar(64),
  change_log varchar(1000), created_by varchar(64), created_at timestamp, updated_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_def_meta_owner ON bpm_process_definition_meta (system_code, process_key, version);
CREATE INDEX IF NOT EXISTS idx_bpm_def_meta_status ON bpm_process_definition_meta (system_code, status);

