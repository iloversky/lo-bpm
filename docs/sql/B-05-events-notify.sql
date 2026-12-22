-- 三期 B-05：事务 Outbox / Webhook 订阅与投递 / 通知模板与日志 / 外部调用日志（MySQL 8 / PostgreSQL）
-- MySQL 段可直接执行；PG 段按 B-01 约定整段注释。

CREATE TABLE IF NOT EXISTS bpm_outbox_event (
  id               varchar(64)  NOT NULL,
  system_code      varchar(32)  NOT NULL,
  event_type       varchar(64)  NOT NULL,
  aggregate_type   varchar(64)  DEFAULT NULL,
  aggregate_id     varchar(64)  DEFAULT NULL,
  payload_json     text         NOT NULL,
  status           varchar(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PROCESSING / SUCCESS / DEAD',
  retry_count      int          NOT NULL DEFAULT 0,
  max_retry        int          NOT NULL DEFAULT 5,
  next_retry_at    datetime     DEFAULT NULL,
  last_error       varchar(1000) DEFAULT NULL,
  idempotency_key  varchar(160) NOT NULL,
  locked_by        varchar(64)  DEFAULT NULL,
  locked_until     datetime     DEFAULT NULL,
  created_at       datetime     DEFAULT NULL,
  updated_at       datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_outbox_idem (idempotency_key),
  KEY idx_bpm_outbox_due (status, next_retry_at),
  KEY idx_bpm_outbox_system (system_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='事务 Outbox 事件（B-05）';

CREATE TABLE IF NOT EXISTS bpm_webhook_subscription (
  id            varchar(64)  NOT NULL,
  system_code   varchar(32)  NOT NULL,
  name          varchar(100) NOT NULL,
  url           varchar(500) NOT NULL,
  secret        varchar(255) NOT NULL,
  events        varchar(1000) NOT NULL DEFAULT '*' COMMENT '订阅事件类型，逗号分隔，* 表示全部',
  enabled       tinyint      NOT NULL DEFAULT 1,
  timeout_ms    int          NOT NULL DEFAULT 3000,
  max_retry     int          NOT NULL DEFAULT 5,
  created_at    datetime     DEFAULT NULL,
  updated_at    datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_bpm_webhook_sub_system (system_code, enabled)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='Webhook 订阅（B-05）';

CREATE TABLE IF NOT EXISTS bpm_webhook_delivery (
  id              varchar(64)  NOT NULL,
  event_id        varchar(64)  NOT NULL,
  subscription_id varchar(64)  NOT NULL,
  system_code     varchar(32)  NOT NULL,
  url             varchar(500) NOT NULL,
  event_type      varchar(64)  DEFAULT NULL,
  payload_json    text         NOT NULL,
  status          varchar(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / SENDING / SUCCESS / DEAD',
  attempt_count   int          NOT NULL DEFAULT 0,
  max_retry       int          NOT NULL DEFAULT 5,
  next_retry_at   datetime     DEFAULT NULL,
  last_status_code varchar(16) DEFAULT NULL,
  last_error      varchar(1000) DEFAULT NULL,
  last_attempt_at datetime     DEFAULT NULL,
  created_at      datetime     DEFAULT NULL,
  updated_at      datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_delivery_event_sub (event_id, subscription_id),
  KEY idx_bpm_delivery_due (status, next_retry_at),
  KEY idx_bpm_delivery_system (system_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='Webhook 投递记录（B-05，死信为 DEAD）';

CREATE TABLE IF NOT EXISTS bpm_notify_template (
  id                  varchar(64)  NOT NULL,
  system_code         varchar(32)  NOT NULL COMMENT '业务系统编码，GLOBAL 表示全局模板',
  template_code       varchar(64)  NOT NULL,
  name                varchar(100) NOT NULL,
  channel             varchar(16)  NOT NULL COMMENT 'EMAIL / DINGTALK',
  title_template      varchar(255) DEFAULT NULL,
  content_template    text         NOT NULL,
  action_url_template varchar(500) DEFAULT NULL,
  enabled             tinyint      NOT NULL DEFAULT 1,
  created_at          datetime     DEFAULT NULL,
  updated_at          datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_notify_tpl (system_code, template_code, channel)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='通知模板（B-05）';

CREATE TABLE IF NOT EXISTS bpm_notify_log (
  id            varchar(64)  NOT NULL,
  system_code   varchar(32)  NOT NULL,
  template_code varchar(64)  DEFAULT NULL,
  channel       varchar(16)  DEFAULT NULL,
  target        varchar(255) DEFAULT NULL,
  title         varchar(255) DEFAULT NULL,
  content       text         DEFAULT NULL,
  biz_id        varchar(64)  DEFAULT NULL,
  status        varchar(16)  NOT NULL COMMENT 'SUCCESS / FAILED / SKIPPED',
  error_message varchar(1000) DEFAULT NULL,
  created_at    datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_bpm_notify_log_biz (system_code, biz_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='通知发送日志（B-05）';

CREATE TABLE IF NOT EXISTS bpm_external_call_log (
  id            varchar(64)  NOT NULL,
  system_code   varchar(32)  DEFAULT NULL,
  call_type     varchar(32)  NOT NULL COMMENT 'WEBHOOK / DINGTALK / IDENTITY 等',
  target        varchar(255) DEFAULT NULL,
  method        varchar(10)  DEFAULT NULL,
  url           varchar(500) DEFAULT NULL,
  success       tinyint      NOT NULL DEFAULT 0,
  status_code   varchar(16)  DEFAULT NULL,
  duration_ms   bigint       NOT NULL DEFAULT 0,
  error_message varchar(1000) DEFAULT NULL,
  created_at    datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_bpm_ext_call_system (system_code, call_type, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='外部调用日志（B-05）';

-- PostgreSQL 段（默认注释）
-- CREATE TABLE IF NOT EXISTS bpm_outbox_event (
--   id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, event_type varchar(64) NOT NULL,
--   aggregate_type varchar(64), aggregate_id varchar(64), payload_json text NOT NULL,
--   status varchar(16) NOT NULL DEFAULT 'PENDING', retry_count integer NOT NULL DEFAULT 0,
--   max_retry integer NOT NULL DEFAULT 5, next_retry_at timestamp, last_error varchar(1000),
--   idempotency_key varchar(160) NOT NULL UNIQUE, locked_by varchar(64), locked_until timestamp,
--   created_at timestamp, updated_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_outbox_due ON bpm_outbox_event (status, next_retry_at);
-- CREATE INDEX IF NOT EXISTS idx_bpm_outbox_system ON bpm_outbox_event (system_code, status);
-- CREATE TABLE IF NOT EXISTS bpm_webhook_subscription (
--   id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, name varchar(100) NOT NULL,
--   url varchar(500) NOT NULL, secret varchar(255) NOT NULL, events varchar(1000) NOT NULL DEFAULT '*',
--   enabled smallint NOT NULL DEFAULT 1, timeout_ms integer NOT NULL DEFAULT 3000,
--   max_retry integer NOT NULL DEFAULT 5, created_at timestamp, updated_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_webhook_sub_system ON bpm_webhook_subscription (system_code, enabled);
-- CREATE TABLE IF NOT EXISTS bpm_webhook_delivery (
--   id varchar(64) PRIMARY KEY, event_id varchar(64) NOT NULL, subscription_id varchar(64) NOT NULL,
--   system_code varchar(32) NOT NULL, url varchar(500) NOT NULL, event_type varchar(64), payload_json text NOT NULL,
--   status varchar(16) NOT NULL DEFAULT 'PENDING', attempt_count integer NOT NULL DEFAULT 0,
--   max_retry integer NOT NULL DEFAULT 5, next_retry_at timestamp, last_status_code varchar(16),
--   last_error varchar(1000), last_attempt_at timestamp, created_at timestamp, updated_at timestamp,
--   CONSTRAINT uk_bpm_delivery_event_sub UNIQUE (event_id, subscription_id)
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_delivery_due ON bpm_webhook_delivery (status, next_retry_at);
-- CREATE INDEX IF NOT EXISTS idx_bpm_delivery_system ON bpm_webhook_delivery (system_code, status);
-- CREATE TABLE IF NOT EXISTS bpm_notify_template (
--   id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, template_code varchar(64) NOT NULL,
--   name varchar(100) NOT NULL, channel varchar(16) NOT NULL, title_template varchar(255),
--   content_template text NOT NULL, action_url_template varchar(500), enabled smallint NOT NULL DEFAULT 1,
--   created_at timestamp, updated_at timestamp, CONSTRAINT uk_bpm_notify_tpl UNIQUE (system_code, template_code, channel)
-- );
-- CREATE TABLE IF NOT EXISTS bpm_notify_log (
--   id varchar(64) PRIMARY KEY, system_code varchar(32) NOT NULL, template_code varchar(64), channel varchar(16),
--   target varchar(255), title varchar(255), content text, biz_id varchar(64), status varchar(16) NOT NULL,
--   error_message varchar(1000), created_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_notify_log_biz ON bpm_notify_log (system_code, biz_id);
-- CREATE TABLE IF NOT EXISTS bpm_external_call_log (
--   id varchar(64) PRIMARY KEY, system_code varchar(32), call_type varchar(32) NOT NULL, target varchar(255),
--   method varchar(10), url varchar(500), success smallint NOT NULL DEFAULT 0, status_code varchar(16),
--   duration_ms bigint NOT NULL DEFAULT 0, error_message varchar(1000), created_at timestamp
-- );
-- CREATE INDEX IF NOT EXISTS idx_bpm_ext_call_system ON bpm_external_call_log (system_code, call_type, created_at);