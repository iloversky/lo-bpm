-- 四期单库收口：BPM 自定义扩展表/存量业务兼容表统一建在 flowable7 库（与 Flowable 7 引擎表同库）
-- 适用于 MySQL 8；新建独立库与存量库执行均幂等（IF NOT EXISTS / INSERT IGNORE）

CREATE TABLE IF NOT EXISTS sa_user (
  id INT NOT NULL AUTO_INCREMENT,
  username VARCHAR(30) DEFAULT NULL,
  password VARCHAR(100) NOT NULL DEFAULT '',
  usernum VARCHAR(20) NOT NULL,
  datastatus VARCHAR(4) NOT NULL DEFAULT '1',
  PRIMARY KEY (id),
  UNIQUE KEY uk_sa_user_usernum (usernum)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS act_system (
  id INT NOT NULL AUTO_INCREMENT,
  sysname VARCHAR(64) NOT NULL,
  syscode VARCHAR(32) NOT NULL,
  datastatus VARCHAR(4) DEFAULT '1',
  PRIMARY KEY (id),
  UNIQUE KEY uk_act_system_syscode (syscode)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS model_detail (
  id INT NOT NULL AUTO_INCREMENT,
  modelid VARCHAR(64) NOT NULL,
  creuserid VARCHAR(20) NOT NULL,
  moduserid VARCHAR(20) NOT NULL,
  systemid INT NOT NULL,
  depstatus VARCHAR(4) NOT NULL,
  datastatus VARCHAR(4) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_model_detail_modelid (modelid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS system_model (
  id INT NOT NULL AUTO_INCREMENT,
  systemid INT NOT NULL,
  modelid VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_system_model_modelid (modelid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS act_hi_ispass (
  id INT NOT NULL AUTO_INCREMENT,
  taskid VARCHAR(64) NOT NULL,
  ispass INT DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_act_hi_ispass_taskid (taskid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS act_cu_read_record (
  id VARCHAR(64) NOT NULL,
  title VARCHAR(255) DEFAULT NULL,
  cc_type VARCHAR(20) DEFAULT NULL,
  cc_value VARCHAR(255) DEFAULT NULL,
  proc_inst_id VARCHAR(64) DEFAULT NULL,
  task_id VARCHAR(64) DEFAULT NULL,
  node_id VARCHAR(255) DEFAULT NULL,
  node_name VARCHAR(255) DEFAULT NULL,
  bus_key VARCHAR(255) DEFAULT NULL,
  sender VARCHAR(255) DEFAULT NULL,
  receiver VARCHAR(255) NOT NULL,
  read_flag CHAR(1) NOT NULL DEFAULT 'N',
  create_time DATETIME DEFAULT NULL,
  read_time DATETIME DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_read_record (proc_inst_id, node_id, receiver),
  KEY idx_read_receiver (receiver, read_flag, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 新库初始数据：默认管理员 ADMIN/admin（BCrypt）与默认系统别「演示/Demo」
INSERT IGNORE INTO sa_user (username, password, usernum, datastatus)
VALUES ('ADMIN', '$2a$10$ejQGGoDmP8qj4c9ABF0UNOu5EWhtKBm6U8.CnM88dnIbqnAhbBcwC', 'admin', '1');

INSERT IGNORE INTO act_system (id, sysname, syscode, datastatus)
VALUES (4, '演示', 'Demo', '1');