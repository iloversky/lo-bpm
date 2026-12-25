package com.cxt.api.event;

import org.junit.Test;

import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 待办创建通知单测：按 TODO_NOTIFY 模板和策略渠道发送。
 */
public class BpmTodoNotifierTest {

    @Test
    public void notifyTaskCreatedSendsByConfiguredChannelsWithFixedTemplateType() {
        BpmNotifyConfigService config = mock(BpmNotifyConfigService.class);
        Map<String, Object> policy = new HashMap<String, Object>();
        policy.put("channels", Arrays.asList("EMAIL", "DINGTALK"));
        when(config.getPolicy("S1", "PROC_KEY")).thenReturn(policy);
        when(config.processUrl("S1", "PROC_KEY", "T1"))
                .thenReturn("/task/todo?taskId=T1");
        Map<String, Object> sent = new HashMap<String, Object>();
        sent.put("status", "SUCCESS");
        when(config.sendWithVariables(eq("S1"), eq(BpmNotifyTemplateType.TODO_NOTIFY.code()), anyString(),
                eq("ZHANGSAN"), eq("todo:T1:created"), any())).thenReturn(sent);

        BpmTodoNotifier notifier = new BpmTodoNotifier(config);
        notifier.notifyTaskCreated("S1", "T1", "经理审批", "userTask1", "PI1", "PROC_KEY",
                "ZHANGSAN", new Date(1700000000000L), "请假流程");

        verify(config).sendWithVariables(eq("S1"), eq("TODO_NOTIFY"), eq("EMAIL"), eq("ZHANGSAN"),
                eq("todo:T1:created"), any());
        verify(config).sendWithVariables(eq("S1"), eq("TODO_NOTIFY"), eq("DINGTALK"), eq("ZHANGSAN"),
                eq("todo:T1:created"), any());
    }

    @Test
    public void notifyTaskCreatedSkipsWhenAssigneeMissing() {
        BpmNotifyConfigService config = mock(BpmNotifyConfigService.class);
        BpmTodoNotifier notifier = new BpmTodoNotifier(config);

        notifier.notifyTaskCreated("S1", "T1", "经理审批", "userTask1", "PI1", "PROC_KEY",
                null, null, null);

        verify(config, never()).sendWithVariables(anyString(), anyString(), anyString(), anyString(), anyString(), any());
    }
}