CREATE TABLE IF NOT EXISTS bpm_outbox_event (
  id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, event_type varchar(64) NOT NULL,
  aggregate_type varchar(64), aggregate_id varchar(64), payload_json text NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING', retry_count integer NOT NULL DEFAULT 0,
  max_retry integer NOT NULL DEFAULT 5, next_retry_at timestamp, last_error varchar(1000),
  idempotency_key varchar(160) NOT NULL UNIQUE, locked_by varchar(64), locked_until timestamp,
  created_at timestamp, updated_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_outbox_due ON bpm_outbox_event (status, next_retry_at);
CREATE INDEX IF NOT EXISTS idx_bpm_outbox_system ON bpm_outbox_event (system_code, status);
CREATE TABLE IF NOT EXISTS bpm_webhook_subscription (
  id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, name varchar(100) NOT NULL,
  url varchar(500) NOT NULL, secret varchar(255) NOT NULL, events varchar(1000) NOT NULL DEFAULT '*',
  enabled smallint NOT NULL DEFAULT 1, timeout_ms integer NOT NULL DEFAULT 3000,
  max_retry integer NOT NULL DEFAULT 5, created_at timestamp, updated_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_webhook_sub_system ON bpm_webhook_subscription (system_code, enabled);
CREATE TABLE IF NOT EXISTS bpm_webhook_delivery (
  id varchar(64) PRIMARY KEY, event_id varchar(64) NOT NULL, subscription_id varchar(64) NOT NULL,
  system_code varchar(32) NOT NULL, url varchar(500) NOT NULL, event_type varchar(64), payload_json text NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING', attempt_count integer NOT NULL DEFAULT 0,
  max_retry integer NOT NULL DEFAULT 5, next_retry_at timestamp, last_status_code varchar(16),
  last_error varchar(1000), last_attempt_at timestamp, created_at timestamp, updated_at timestamp,
  CONSTRAINT uk_bpm_delivery_event_sub UNIQUE (event_id, subscription_id)
);
CREATE INDEX IF NOT EXISTS idx_bpm_delivery_due ON bpm_webhook_delivery (status, next_retry_at);
CREATE INDEX IF NOT EXISTS idx_bpm_delivery_system ON bpm_webhook_delivery (system_code, status);
CREATE TABLE IF NOT EXISTS bpm_notify_template (
  id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, template_code varchar(64) NOT NULL,
  name varchar(100) NOT NULL, channel varchar(16) NOT NULL, title_template varchar(255),
  content_template text NOT NULL, action_url_template varchar(500), enabled smallint NOT NULL DEFAULT 1,
  created_at timestamp, updated_at timestamp, CONSTRAINT uk_bpm_notify_tpl UNIQUE (system_code, template_code, channel)
);
CREATE TABLE IF NOT EXISTS bpm_notify_log (
  id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, template_code varchar(64), channel varchar(16),
  target varchar(255), title varchar(255), content text, biz_id varchar(64), status varchar(16) NOT NULL,
  error_message varchar(1000), created_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_notify_log_biz ON bpm_notify_log (system_code, biz_id);
CREATE TABLE IF NOT EXISTS bpm_external_call_log (
  id varchar(64) PRIMARY KEY, system_code varchar(32), call_type varchar(32) NOT NULL, target varchar(255),
  method varchar(10), url varchar(500), success smallint NOT NULL DEFAULT 0, status_code varchar(16),
  duration_ms bigint NOT NULL DEFAULT 0, error_message varchar(1000), created_at timestamp
);
CREATE INDEX IF NOT EXISTS idx_bpm_ext_call_system ON bpm_external_call_log (system_code, call_type, created_at);

