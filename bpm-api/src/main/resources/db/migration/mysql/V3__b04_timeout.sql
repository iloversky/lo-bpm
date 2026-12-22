-- 三期 B-04：工作日历 / 任务超时 / 超时事件 / 调度租约（MySQL 8 / PostgreSQL）
-- 约定：日历按 calendar_code + scope + version 不可变存储；任务创建时写入 calendar_snapshot，后续计算只用快照，
-- 保证“按任务创建时日历版本计算”。MySQL 段可直接执行，PG 段按 B-01 约定注释。

-- ============================================================
-- MySQL 8
-- ============================================================
CREATE TABLE IF NOT EXISTS bpm_work_calendar (
  id                 varchar(64)  NOT NULL COMMENT '主键 UUID',
  calendar_code      varchar(64)  NOT NULL COMMENT '日历编码，如 DEFAULT / CN_STD',
  scope              varchar(32)  NOT NULL DEFAULT 'GLOBAL' COMMENT '作用域：GLOBAL 或业务系统编码',
  name               varchar(100) NOT NULL COMMENT '日历名称',
  version            int          NOT NULL COMMENT '版本号（同一 code+scope 递增）',
  workdays           varchar(32)  NOT NULL DEFAULT '1,2,3,4,5' COMMENT '工作日（ISO：1=周一..7=周日）',
  morning_start      varchar(5)   NOT NULL DEFAULT '09:00' COMMENT '上午开始',
  morning_end        varchar(5)   NOT NULL DEFAULT '12:00' COMMENT '上午结束',
  afternoon_start    varchar(5)   NOT NULL DEFAULT '13:00' COMMENT '下午开始',
  afternoon_end      varchar(5)   NOT NULL DEFAULT '18:00' COMMENT '下午结束',
  holidays_json      varchar(4000) DEFAULT NULL COMMENT '法定节假日日期数组 JSON：["2026-10-01"]',
  extra_workdays_json varchar(4000) DEFAULT NULL COMMENT '调休补班日期数组 JSON',
  status             varchar(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / ARCHIVED',
  created_by         varchar(64)  DEFAULT NULL,
  created_at         datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_calendar_ver (calendar_code, scope, version),
  KEY idx_bpm_calendar_active (calendar_code, scope, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='工作日历（B-04）';

CREATE TABLE IF NOT EXISTS bpm_task_timeout (
  id                       varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code              varchar(32)  NOT NULL COMMENT '业务系统编码',
  task_id                  varchar(64)  NOT NULL COMMENT '引擎任务 ID',
  proc_inst_id             varchar(64)  DEFAULT NULL COMMENT '流程实例 ID',
  node_id                  varchar(128) DEFAULT NULL COMMENT '节点 ID',
  node_name                varchar(255) DEFAULT NULL COMMENT '节点名称',
  assignee                 varchar(64)  DEFAULT NULL COMMENT '当前办理人',
  calendar_id              varchar(64)  DEFAULT NULL COMMENT '创建时日历 ID',
  calendar_code            varchar(64)  NOT NULL COMMENT '创建时日历编码',
  calendar_version         int          NOT NULL COMMENT '创建时日历版本（快照版本）',
  calendar_snapshot        text         NOT NULL COMMENT '创建时日历快照 JSON',
  start_at                 datetime     NOT NULL COMMENT '任务创建时间',
  timeout_at               datetime     NOT NULL COMMENT '按工作日历计算的超时时间',
  next_action_at           datetime     DEFAULT NULL COMMENT '下一次提醒/处理时间',
  status                   varchar(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / COMPLETED / AUTO_PASSED',
  remind_enabled           tinyint      NOT NULL DEFAULT 0 COMMENT '是否提醒',
  remind_max_count         int          NOT NULL DEFAULT 0 COMMENT '最大提醒次数，0 表示不限制',
  remind_interval_minutes  int          NOT NULL DEFAULT 60 COMMENT '重复提醒间隔（分钟）',
  remind_count             int          NOT NULL DEFAULT 0 COMMENT '已提醒次数',
  last_remind_at           datetime     DEFAULT NULL,
  escalate_enabled         tinyint      NOT NULL DEFAULT 0 COMMENT '是否升级通知领导',
  escalation_done          tinyint      NOT NULL DEFAULT 0 COMMENT '是否已升级',
  escalation_expression    varchar(255) DEFAULT NULL COMMENT '升级对象解析表达式，默认 deptLeader:<assignee>',
  auto_pass_enabled        tinyint      NOT NULL DEFAULT 0 COMMENT '超时是否自动通过',
  version                  int          NOT NULL DEFAULT 1 COMMENT '乐观锁版本号',
  created_at               datetime     DEFAULT NULL,
  updated_at               datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_task_timeout_task (task_id),
  KEY idx_bpm_timeout_due (status, timeout_at, next_action_at),
  KEY idx_bpm_timeout_system (system_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='任务超时状态（B-04）';

CREATE TABLE IF NOT EXISTS bpm_timeout_event (
  id               varchar(64)  NOT NULL COMMENT '主键 UUID',
  system_code      varchar(32)  NOT NULL,
  task_id          varchar(64)  NOT NULL,
  event_type       varchar(32)  NOT NULL COMMENT 'REMIND / ESCALATE / AUTO_PASS / AUTO_PASS_FAILED',
  event_round            int          NOT NULL DEFAULT 0 COMMENT '提醒轮次（非提醒为 0/1）',
  target_user      varchar(64)  DEFAULT NULL COMMENT '通知 / 升级目标',
  message          varchar(1000) DEFAULT NULL,
  idempotency_key  varchar(160) NOT NULL COMMENT '幂等键：taskId:EVENT_TYPE:event_round',
  created_at       datetime     DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bpm_timeout_event_idem (idempotency_key),
  KEY idx_bpm_timeout_event_task (task_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='超时事件与通知幂等记录（B-04）';

CREATE TABLE IF NOT EXISTS bpm_scheduler_lease (
  lock_key     varchar(128) NOT NULL COMMENT '锁键',
  owner_id     varchar(64)  DEFAULT NULL COMMENT '持有节点 / 实例 ID',
  lease_until  datetime     DEFAULT NULL COMMENT '租约到期时间',
  updated_at   datetime     DEFAULT NULL,
  PRIMARY KEY (lock_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='分布式任务租约锁（B-04）';

-- ============================================================
