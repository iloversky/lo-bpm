-- 二期 U-15b：待阅 / 已阅阅读记录表（唯一一张自建表）
-- 用途：act_cu_read_record 为「阅读记录」，TASK_CREATED 钩子按节点知会配置生成待阅行，
--       用户标记后置为已阅。
-- 说明：知会配置不落库——配置只存在流程定义 BPMN 的节点属性里（与任务派遣 formKey 同思路），
--       运行时由 CcNodeConfigResolver 按任务所属流程定义版本读取：
--         ① 节点 extensionElements：<activiti:ccConfig ccType="USER" ccValue="LISI"/>（正式载体，三期设计器面板产出）
--         ② 节点 documentation：cc:[{"ccType":"USER","ccValue":"LISI"}]（过渡兜底，旧设计器「文档」框可直接填）
--       通过设计器保存并重新部署流程后生效；无需手工插配置数据。
-- 幂等：CREATE TABLE IF NOT EXISTS，可重复执行。
-- 方言：下方为 MySQL 8 语句；文末附 PostgreSQL 变体（DB_TYPE=pgsql 时使用）。

CREATE TABLE IF NOT EXISTS act_cu_read_record (
  id           varchar(64)  NOT NULL COMMENT '主键',
  title        varchar(255) DEFAULT NULL COMMENT '标题（流程名 + 业务单号）',
  cc_type      varchar(20)  DEFAULT NULL COMMENT '知会来源类型',
  cc_value     varchar(255) DEFAULT NULL COMMENT '知会来源值（追溯用）',
  proc_inst_id varchar(64)  DEFAULT NULL COMMENT '来源流程实例',
  task_id      varchar(64)  DEFAULT NULL COMMENT '来源任务',
  node_id      varchar(255) DEFAULT NULL COMMENT '来源节点 id',
  node_name    varchar(255) DEFAULT NULL COMMENT '来源节点名称',
  bus_key      varchar(255) DEFAULT NULL COMMENT '业务单号',
  sender       varchar(255) DEFAULT NULL COMMENT '触发知会的办理人',
  receiver     varchar(255) NOT NULL COMMENT '知会对象（登录名）',
  read_flag    char(1)      NOT NULL DEFAULT 'N' COMMENT 'N 未阅 / Y 已阅',
  create_time  datetime     DEFAULT NULL COMMENT '生成时间',
  read_time    datetime     DEFAULT NULL COMMENT '已阅时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_read_record (proc_inst_id, node_id, receiver),
  KEY idx_read_receiver (receiver, read_flag, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='知会阅读记录（待阅 / 已阅）';

-- ============================================================
-- PostgreSQL 变体（DB_TYPE=pgsql）
-- ============================================================
-- CREATE TABLE IF NOT EXISTS act_cu_read_record (
--   id varchar(64) NOT NULL PRIMARY KEY,
--   title varchar(255),
--   cc_type varchar(20),
--   cc_value varchar(255),
--   proc_inst_id varchar(64),
--   task_id varchar(64),
--   node_id varchar(255),
--   node_name varchar(255),
--   bus_key varchar(255),
--   sender varchar(255),
--   receiver varchar(255) NOT NULL,
--   read_flag char(1) NOT NULL DEFAULT 'N',
--   create_time timestamp,
--   read_time timestamp
-- );
-- CREATE UNIQUE INDEX IF NOT EXISTS uk_read_record ON act_cu_read_record (proc_inst_id, node_id, receiver);
-- CREATE INDEX IF NOT EXISTS idx_read_receiver ON act_cu_read_record (receiver, read_flag, create_time);