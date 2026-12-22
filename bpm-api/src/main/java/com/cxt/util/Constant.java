package com.cxt.util;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.List;

public interface Constant {

    SimpleDateFormat YYYY_MM_DD = new SimpleDateFormat("yyyy-MM-dd");
    SimpleDateFormat YYYY_MM_DD_HH_MM_SS = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    String STATE_S = "S"; // 成功
    String STATE_F = "F"; // 失败

    // 流程操作类型，与前端操作按钮保持一致, 顺序不能改变，有新的加在后面
    List<String> BPM_TYPE = Arrays.asList(new String[] {"Recall", "Submit", "Approve", "Assign", "Consult", "Reject", "Delete"});

    enum NotifyType {
        TODO, // 产生待办时，通知指定对象
        TIMEOUT, // 节点超时未处理时，通知指定对象
        END, // 流程结束时，通知指定对象
        CUSTOM, // 根据配置的条件，通知指定对象
        UNITE_TODO; // 统一待办
    }

    enum NotifyObject {
        APPLIER, // 申请人
        APPROVED, // 所有审批者
        CUSTOM; // 自定义通知清单
    }
    // 通知用户根据该字段从业务参数中取值
    String NOTIFY_USERS = "notifyUsers";
    
 // 流程节点参与者类型，定义在环节 formKey上
 	enum ParticipantType {
 		BPM, // BPM参数中获取，如 Guardian环节是在第一步由用户选择
 		DEPT, // 部门
 		ROLE, // 角色
 		ROLEGRP, // 角色组
 		CLAZZ, // 通过类查询
 		NODE, // 通过获取指定节点的已审批人

 		START, // 启动人
 		SUBMIT, // 提交人(默认)

 		EMPTY, // 参与者为空
 		SAME, // 参与者相同
 		CASECADE, // 级联查找领导
 		L; // 组织层级
 	}
 	
 	enum EkpTodoReturnStatus {
		NO_OPERATION("0"), FAILURE("1"), SUCCESSFUL("2");

		private String code;

		EkpTodoReturnStatus(String code) {
			this.code = code;
		}

		public String getCode() {
			return this.code;
		}
	}
 	
 	String TYPE_1 = "1"; // 待办
	String TYPE_2 = "2"; // 待阅
}
