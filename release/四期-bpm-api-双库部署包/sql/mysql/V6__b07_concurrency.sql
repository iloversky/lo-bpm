-- 三期 B-07：集群锁 / Idempotency-Key 幂等表（MySQL 8 / PostgreSQL）
CREATE TABLE IF NOT EXISTS bpm_cluster_lock (
  lock_key     varchar(160) NOT NULL,
  owner_id     varchar(64)  DEFAULT NULL,
  lease_until  datetime     DEFAULT NULL,
  updated_at   datetime     DEFAULT NULL,
  PRIMARY KEY (lock_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='集群互斥锁（B-07）';

CREATE TABLE IF NOT EXISTS bpm_idempotency_key (
  idempotency_key varchar(160) NOT NULL,
  system_code     varchar(32)  NOT NULL,
  request_hash    varchar(64)  NOT NULL,
  status          varchar(16)  NOT NULL DEFAULT 'PROCESSING' COMMENT 'PROCESSING / COMPLETED',
  response_json   longtext     DEFAULT NULL,
  expires_at      datetime     NOT NULL,
  created_at      datetime     DEFAULT NULL,
  updated_at      datetime     DEFAULT NULL,
  PRIMARY KEY (system_code, idempotency_key),
  KEY idx_bpm_idem_expire (expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='接口幂等键（B-07）';

