-- 身份解耦：本地 sa_user 测试用户初始化脚本
-- 用途：独立部署/dev 环境下，identity.providers.lookupUser=local 时供 login 与参与者解析使用
-- 密码为明文（与 UserServiceImpl.login 的明文比对保持一致），仅用于测试环境
-- 幂等：先删后插，避免重复运行产生冲突

DELETE FROM sa_user WHERE userName IN ('ADMIN','TESTLEADER','ZHANGSAN','LISI','WANGWU');

INSERT INTO sa_user (userName, password, userNum, datastatus) VALUES
  ('ADMIN',      'admin', 'admin',        '1'),
  ('TESTLEADER', 'admin', '测试部门领导', '1'),
  ('ZHANGSAN',   'admin', '张三',         '1'),
  ('LISI',       'admin', '李四',         '1'),
  ('WANGWU',     'admin', '王五',         '1');

-- 说明：
-- 1. userNum 作为 ParticipantVo.realname 的展示兜底（sa_user 无真实姓名字段）
-- 2. 组织/部门领导关系不落 BPM，由业务系统 findLeader 接口返回
-- 3. 生产环境请勿使用本脚本，用户数据以业务系统为准
