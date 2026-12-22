package com.cxt.dao.mapper;

import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;
import com.cxt.vo.TaskVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 流程通知
 */
public interface NotifierMapper {

    List<ActCuNotifierProc> findActCuNotifierProc(@Param("notifyType") String notifyType);

    List<ActCuNotifierProc> findActCuNotifierProcByProcInstId(@Param("procInstId") String procInstId);

    List<TaskVo> findTodoForTimeout(@Param("procDefId") String procDefId, @Param("timeout") int timeout);

    NotifierUser findNotifierUser(@Param("username") String username);

    List<NotifierUser> findNotifierUsers(@Param("usernameList") List<String> usernameList);

    List<NotifierUser> findCustomUser(@Param("procDefId") String procDefId, @Param("nodeId") String nodeId);

    int findActCuNotifierHistoryByTaskId(@Param("taskId") String taskId, @Param("username") String username);
    
    List<NotifierUser> findNotifierRoleUsers(@Param("roleList") List<String> roleList);
}
