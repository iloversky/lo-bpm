CREATE TABLE IF NOT EXISTS bpm_work_calendar (
  id varchar(64) NOT NULL, calendar_code varchar(64) NOT NULL, scope varchar(32) NOT NULL DEFAULT 'GLOBAL',
  name varchar(100) NOT NULL, version integer NOT NULL, workdays varchar(32) NOT NULL DEFAULT '1,2,3,4,5',
  morning_start varchar(5) NOT NULL DEFAULT '09:00', morning_end varchar(5) NOT NULL DEFAULT '12:00',
  afternoon_start varchar(5) NOT NULL DEFAULT '13:00', afternoon_end varchar(5) NOT NULL DEFAULT '18:00',
  holidays_json varchar(4000), extra_workdays_json varchar(4000), status varchar(16) NOT NULL DEFAULT 'ACTIVE',
  created_by varchar(64), created_at timestamp, PRIMARY KEY (id),
  CONSTRAINT uk_bpm_calendar_ver UNIQUE (calendar_code, scope, version)
);
CREATE INDEX IF NOT EXISTS idx_bpm_calendar_active ON bpm_work_calendar (calendar_code, scope, status);
CREATE TABLE IF NOT EXISTS bpm_task_timeout (
  id varchar(64) NOT NULL, system_code varchar(32) NOT NULL, task_id varchar(64) NOT NULL,
  proc_inst_id varchar(64), node_id varchar(128), node_name varchar(255), assignee varchar(64),
  calendar_id varchar(64), calendar_code varchar(64) NOT NULL, calendar_version integer NOT NULL,
  calendar_snapshot text NOT NULL, start_at timestamp NOT NULL, timeout_at timestamp NOT NULL,
  next_action_at timestamp, status varchar(16) NOT NULL DEFAULT 'ACTIVE',
  remind_enabled smallint NOT NULL DEFAULT 0, remind_max_count integer NOT NULL DEFAULT 0,
  remind_interval_minutes integer NOT NULL DEFAULT 60, remind_count integer NOT NULL DEFAULT 0,
  last_remind_at timestamp, escalate_enabled smallint NOT NULL DEFAULT 0,
  escalation_done smallint NOT NULL DEFAULT 0, escalation_expression varchar(255),
  auto_pass_enabled smallint NOT NULL DEFAULT 0, version integer NOT NULL DEFAULT 1,
  created_at timestamp, updated_at timestamp, PRIMARY KEY (id), CONSTRAINT uk_bpm_task_timeout_task UNIQUE (task_id)
);
CREATE INDEX IF NOT EXISTS idx_bpm_timeout_due ON bpm_task_timeout (status, timeout_at, next_action_at);
CREATE INDEX IF NOT EXISTS idx_bpm_timeout_system ON bpm_task_timeout (system_code, status);
CREATE TABLE IF NOT EXISTS bpm_timeout_event (
  id varchar(64) NOT NULL, system_code varchar(32) NOT NULL, task_id varchar(64) NOT NULL,
  event_type varchar(32) NOT NULL, event_round integer NOT NULL DEFAULT 0, target_user varchar(64),
  message varchar(1000), idempotency_key varchar(160) NOT NULL, created_at timestamp,
  PRIMARY KEY (id), CONSTRAINT uk_bpm_timeout_event_idem UNIQUE (idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_bpm_timeout_event_task ON bpm_timeout_event (task_id, created_at);
CREATE TABLE IF NOT EXISTS bpm_scheduler_lease (
  lock_key varchar(128) NOT NULL, owner_id varchar(64), lease_until timestamp, updated_at timestamp,
  PRIMARY KEY (lock_key)
);

