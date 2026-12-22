CREATE TABLE IF NOT EXISTS bpm_cluster_lock (
  lock_key varchar(160) PRIMARY KEY, owner_id varchar(64), lease_until timestamp, updated_at timestamp
);
CREATE TABLE IF NOT EXISTS bpm_idempotency_key (
  idempotency_key varchar(160) NOT NULL, system_code varchar(32) NOT NULL, request_hash varchar(64) NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PROCESSING', response_json text, expires_at timestamp NOT NULL,
  created_at timestamp, updated_at timestamp, PRIMARY KEY (system_code, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_bpm_idem_expire ON bpm_idempotency_key (expires_at);

