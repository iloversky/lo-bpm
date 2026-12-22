package com.cxt.service.impl;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import jakarta.annotation.Resource;

import org.springframework.stereotype.Service;

import com.cxt.dao.mapper.NotifierMapper;
import com.cxt.service.NotifierService;
import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;
import com.cxt.vo.TaskVo;

@Service
public class NotifierServiceImpl implements NotifierService {

    @Resource
    private NotifierMapper notifierMapper;

    public List<ActCuNotifierProc> findActCuNotifierProc(String notifyType) {
        return notifierMapper.findActCuNotifierProc(notifyType);
    }

    public List<ActCuNotifierProc> findActCuNotifierProcByProcInstId(String procInstId) {
        return notifierMapper.findActCuNotifierProcByProcInstId(procInstId);
    }

    /**
     * Q-11：超时条件改为 Java 侧统一计算，SQL 不依赖 SYSDATE/to_number 等数据库方言。
     * 条件：已等待小时数 >= timeout * (已提醒次数 + 1)。
     */
    public List<TaskVo> findTodoForTimeout(String procDefId, int timeout) {
        List<TaskVo> tasks = notifierMapper.findTodoForTimeout(procDefId, timeout);
        if (tasks == null || tasks.isEmpty()) {
            return tasks;
        }
        long now = System.currentTimeMillis();
        List<TaskVo> result = new ArrayList<TaskVo>();
        for (TaskVo task : tasks) {
            Date createTime = task.getCreateTime();
            if (createTime == null) {
                continue;
            }
            int count = task.getTimeoutCount() == null ? 1 : task.getTimeoutCount();
            double elapsedHours = (now - createTime.getTime()) / 3600000.0;
            if (elapsedHours >= timeout * count) {
                result.add(task);
            }
        }
        return result;
    }

    public NotifierUser findNotifierUser(String username) {
        return notifierMapper.findNotifierUser(username);
    }

    public List<NotifierUser> findNotifierUsers(List<String> usernames) {
        return notifierMapper.findNotifierUsers(usernames);
    }

    public List<NotifierUser> findNotifierRoleUsers(List<String> roles) {
        return notifierMapper.findNotifierRoleUsers(roles);
    }

    public int findActCuNotifierHistoryByTaskId(String taskId, String username) {
        return notifierMapper.findActCuNotifierHistoryByTaskId(taskId, username);
    }
}