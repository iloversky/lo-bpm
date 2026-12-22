CREATE TABLE IF NOT EXISTS bpm_system (
  id varchar(64) NOT NULL PRIMARY KEY,
  system_code varchar(32) NOT NULL,
  system_name varchar(100) NOT NULL,
  process_category varchar(64) NOT NULL,
  contact varchar(100),
  status varchar(16) NOT NULL DEFAULT 'ENABLED',
  app_key varchar(64) NOT NULL,
  app_secret_hash varchar(255) NOT NULL,
  allowed_scopes varchar(512) NOT NULL DEFAULT '*',
  token_ttl_minutes integer NOT NULL DEFAULT 60,
  ip_whitelist varchar(1000),
  created_by varchar(64),
  created_at timestamp,
  updated_at timestamp
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_system_code ON bpm_system (system_code);
CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_system_app_key ON bpm_system (app_key);
CREATE INDEX IF NOT EXISTS idx_bpm_system_status ON bpm_system (status);
CREATE TABLE IF NOT EXISTS bpm_api_token (
  id varchar(64) NOT NULL PRIMARY KEY,
  system_code varchar(32) NOT NULL,
  token_type varchar(16) NOT NULL,
  token_prefix varchar(32) NOT NULL,
  token_hash varchar(64) NOT NULL,
  scopes varchar(512) NOT NULL DEFAULT '*',
  status varchar(16) NOT NULL DEFAULT 'ACTIVE',
  expires_at timestamp,
  created_by varchar(64),
  created_at timestamp,
  last_used_at timestamp,
  revoked_at timestamp,
  rotated_from varchar(64)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_bpm_api_token_hash ON bpm_api_token (token_hash);
CREATE INDEX IF NOT EXISTS idx_bpm_api_token_system ON bpm_api_token (system_code, status);
CREATE INDEX IF NOT EXISTS idx_bpm_api_token_prefix ON bpm_api_token (token_prefix);
CREATE TABLE IF NOT EXISTS bpm_api_audit_log (
  id varchar(64) NOT NULL PRIMARY KEY,
  system_code varchar(32),
  token_id varchar(64),
  action varchar(64) NOT NULL,
  target varchar(255),
  result varchar(32) NOT NULL,
  request_uri varchar(512),
  request_method varchar(16),
  client_ip varchar(64),
  detail varchar(1000),
  created_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_audit_system_time ON bpm_api_audit_log (system_code, created_at);
CREATE INDEX IF NOT EXISTS idx_bpm_audit_action_time ON bpm_api_audit_log (action, created_at);
CREATE INDEX IF NOT EXISTS idx_bpm_audit_token ON bpm_api_audit_log (token_id);

