package com.cxt.service;

import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;
import com.cxt.vo.TaskVo;

import java.util.List;

public interface NotifierService {

    /**
     * 获取流程通知配置
     */
    List<ActCuNotifierProc> findActCuNotifierProc(String notifyType);

    /**
     * 根据流程实例 ID获取流程通知配置
     */
    List<ActCuNotifierProc> findActCuNotifierProcByProcInstId(String procInstId);

    /**
     * 获取符合超时条件的待办数据
     */
    List<TaskVo> findTodoForTimeout(String procDefId, int timeout);

    /**
     * 根据员工号获取用户信息
     */
    NotifierUser findNotifierUser(String username);

    /**
     * 根据员工号查询用户信息
     */
    List<NotifierUser> findNotifierUsers(List<String> usernames);

    /**
     * 获取流程配置的角色用户清单
     */
    List<NotifierUser> findNotifierRoleUsers(List<String> roles);

    /**
     * 查询通知历史记录，判断任务和用户是否已经发送过通知
     */
    int findActCuNotifierHistoryByTaskId(String taskId, String username);
}
