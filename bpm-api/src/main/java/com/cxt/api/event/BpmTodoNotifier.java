package com.cxt.api.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 待办通知器：新任务产生时按 TODO_NOTIFY 模板向当前处理人发送通知。
 *
 * <p>复用 Q-21 的通知策略（渠道、处理地址）与通知模板，发送记录统一写入 bpm_notify_log。</p>
 */
@Component
public class BpmTodoNotifier {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTodoNotifier.class);

    private final BpmNotifyConfigService notifyConfigService;

    public BpmTodoNotifier(BpmNotifyConfigService notifyConfigService) {
        this.notifyConfigService = notifyConfigService;
    }

    /**
     * 发送待办创建通知。
     *
     * @param systemCode           流程所属系统编码，缺省 GLOBAL
     * @param taskId               任务 ID
     * @param taskName             任务/节点名称
     * @param nodeId               节点定义 Key
     * @param processInstanceId    流程实例 ID
     * @param processDefinitionKey 流程定义 Key
     * @param assignee             当前处理人
     * @param dueDate              到期时间，可空
     * @param processName          流程名称，可空
     */
    public void notifyTaskCreated(String systemCode, String taskId, String taskName, String nodeId,
                                  String processInstanceId, String processDefinitionKey,
                                  String assignee, Date dueDate, String processName) {
        String safeSystem = isBlank(systemCode) ? "GLOBAL" : systemCode.trim();
        String target = isBlank(assignee) ? null : assignee.trim();
        if (isBlank(taskId) || target == null) {
            LOGGER.debug("待办通知跳过（任务或处理人为空）：taskId={} assignee={}", taskId, assignee);
            return;
        }
        Map<String, Object> policy = notifyConfigService.getPolicy(safeSystem, processDefinitionKey);
        List<String> channels = channelsFrom(policy);
        if (channels.isEmpty()) {
            return;
        }
        String processUrl = notifyConfigService.processUrl(safeSystem, processDefinitionKey, taskId);
        String nodeLabel = isBlank(taskName) ? (isBlank(nodeId) ? "待办任务" : nodeId) : taskName.trim();
        String processLabel = isBlank(processName) ? (isBlank(processDefinitionKey) ? "" : processDefinitionKey) : processName.trim();
        Map<String, Object> variables = new LinkedHashMap<String, Object>();
        variables.put("taskId", taskId);
        variables.put("taskName", nodeLabel);
        variables.put("nodeName", nodeLabel);
        variables.put("processInstanceId", processInstanceId == null ? "" : processInstanceId);
        variables.put("processDefinitionKey", processDefinitionKey == null ? "" : processDefinitionKey);
        variables.put("processName", processLabel);
        variables.put("assignee", target);
        variables.put("targetUser", target);
        variables.put("dueDate", formatDate(dueDate));
        variables.put("processUrl", processUrl == null ? "" : processUrl);
        variables.put("eventType", "TASK_CREATED");
        variables.put("message", "您有新的待办任务【" + nodeLabel + "】，请及时处理");

        String bizId = "todo:" + taskId + ":created";
        for (String channel : channels) {
            try {
                Map<String, Object> log = notifyConfigService.sendWithVariables(
                        safeSystem, BpmNotifyTemplateType.TODO_NOTIFY.code(), channel, target, bizId, variables);
                if ("SKIPPED".equals(String.valueOf(log.get("status")))) {
                    LOGGER.info("待办通知跳过（模板缺失或停用）：template={} channel={} taskId={}",
                            BpmNotifyTemplateType.TODO_NOTIFY.code(), channel, taskId);
                }
            } catch (Exception e) {
                LOGGER.warn("待办通知发送失败 channel={} taskId={}: {}", channel, taskId, e.getMessage());
            }
        }
    }

    private static List<String> channelsFrom(Map<String, Object> policy) {
        List<String> channels = new ArrayList<String>();
        if (policy == null) {
            return channels;
        }
        Object chObj = policy.get("channels");
        if (chObj instanceof Iterable) {
            for (Object o : (Iterable<?>) chObj) {
                if (o != null && !String.valueOf(o).trim().isEmpty()) {
                    channels.add(String.valueOf(o).trim().toUpperCase());
                }
            }
        } else if (chObj != null && !String.valueOf(chObj).trim().isEmpty()) {
            channels.add(String.valueOf(chObj).trim().toUpperCase());
        }
        return channels;
    }

    private static String formatDate(Date date) {
        if (date == null) {
            return "";
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(date);
        } catch (Exception e) {
            return String.valueOf(date.getTime());
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}