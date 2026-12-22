package com.cxt.service.impl;

import java.util.UUID;

import org.flowable.task.api.Task;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.client.EmailClient;
import com.cxt.service.ActCuNotifierHistoryService;
import com.cxt.service.INotifyService;
import com.cxt.util.ConstantUtil;
import com.cxt.vo.ActCuNotifierHistory;
import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;

@Service
public class NotifyServiceImpl implements INotifyService {

    protected static final Logger LOGGER = LoggerFactory.getLogger(NotifyServiceImpl.class);

    @Autowired
    private EmailClient emailClient;

    @Autowired
    private ActCuNotifierHistoryService actCuNotifierHistoryService;

    public void send(NotifierUser user, ActCuNotifierProc notifierProc, Task task, JSONObject variables) {
        if(user == null) {
            LOGGER.error("发送通知时，没有找到用户信息 {}", task.getProcessInstanceId());
            return;
        }
        JSONObject response = new JSONObject();
        response.put("state", "S");
        String procInstId = task.getProcessInstanceId();
        String procDefId = notifierProc.getProcDefId();
        String email = user.getEmail();
        // 解析模板数据
        String templateTitle = notifierProc.getNotifyTitle();
        String templateContent = notifierProc.getNotifyTemplate();
        String subject = templateTitle;
        if(StringUtils.isNotBlank(templateTitle)) {
            subject = ConstantUtil.replacePlaceholder(templateTitle, variables);
        }
        String content = ConstantUtil.replacePlaceholder(templateContent, variables);
        LOGGER.info("发送流程 {} -> {}通知 {}, 邮箱 {}, 标题 {}, 内容 {}", procDefId, procInstId, notifierProc.getNotifyType(), email, subject, content);
        try {
        	emailClient.send(email, subject, content);
        } catch (Exception e) {
        	e.printStackTrace();
        	response.put("state", "E");
        	response.put("message", e.getMessage());
		}
        // 发送之后保存到历史记录
        ActCuNotifierHistory history = new ActCuNotifierHistory();
        history.setId(UUID.randomUUID().toString());
        history.setNodeId(task.getTaskDefinitionKey());
        history.setContent(content);
        history.setNodeName(ConstantUtil.replaceNull(task.getName()));
        history.setNotifyBean(ConstantUtil.replaceNull(notifierProc.getNotifyBean()));
        history.setNotifyMethod(notifierProc.getNotifyMethod());
        history.setNotifyTitle(ConstantUtil.replaceNull(subject));
        history.setNotifyType(notifierProc.getNotifyType());
        history.setUsername(user.getUsername());
        history.setNotifyUser(ConstantUtil.replaceNull(user.getEmail()));
        history.setProcDefId(notifierProc.getProcDefId());
        history.setProcDefName(notifierProc.getProcDefName());
        history.setProcInstId(task.getProcessInstanceId());
        history.setNotifyExpression(ConstantUtil.replaceNull(notifierProc.getNotifyExpression()));
        history.setVariables(JSONObject.toJSONString(variables));
        history.setTaskId(task.getId());
        history.setResposne(response.toString());
        actCuNotifierHistoryService.saveActCuNotifierHistory(history);
    }

}
