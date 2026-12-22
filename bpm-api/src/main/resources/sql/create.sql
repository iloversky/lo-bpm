CREATE TABLE `act_hi_ispass` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `taskid` varchar(64) NOT NULL,
  `ispass` int(11) DEFAULT NULL COMMENT '是否通过  1：通过    2：拒绝',
  PRIMARY KEY (`id`),
  UNIQUE KEY `id_UNIQUE` (`id`),
  UNIQUE KEY `taskId_UNIQUE` (`taskid`)
) ENGINE=InnoDB AUTO_INCREMENT=104 DEFAULT CHARSET=utf8 COMMENT='记录历史任务对应的审批是否通过';

CREATE TABLE `act_system` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `sysName` varchar(64) NOT NULL,
  `sysCode` varchar(32) NOT NULL,
  `datastatus` varchar(4) DEFAULT NULL COMMENT '数据状态',
  PRIMARY KEY (`id`),
  UNIQUE KEY `id_UNIQUE` (`id`),
  UNIQUE KEY `sysCode_UNIQUE` (`sysCode`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8 COMMENT='系统别';

CREATE TABLE `model_detail` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `modelid` varchar(64) NOT NULL,
  `creuserid` varchar(20) NOT NULL,
  `moduserid` varchar(20) NOT NULL,
  `systemid` int(11) NOT NULL COMMENT '系统别id',
  `depstatus` varchar(4) NOT NULL COMMENT '部署状态 ',
  `datastatus` varchar(4) NOT NULL COMMENT '数据状态',
  PRIMARY KEY (`id`),
  UNIQUE KEY `id_UNIQUE` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=111 DEFAULT CHARSET=utf8 COMMENT='模型明细表';

CREATE TABLE `sa_user` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `userName` varchar(30) DEFAULT NULL COMMENT '用户名',
  `password` varchar(50) NOT NULL COMMENT '密码',
  `userNum` varchar(20) NOT NULL COMMENT '用户代码',
  `datastatus` varchar(4) NOT NULL COMMENT '数据状态',
  PRIMARY KEY (`id`),
  UNIQUE KEY `id_UNIQUE` (`id`),
  UNIQUE KEY `userNum_UNIQUE` (`userNum`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8 COMMENT='用户信息表';

CREATE TABLE `system_model` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `systemid` int(11) NOT NULL COMMENT '系统别id',
  `modelid` varchar(64) NOT NULL COMMENT '模型',
  PRIMARY KEY (`id`),
  UNIQUE KEY `id_UNIQUE` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COMMENT='系统别模型关联表'