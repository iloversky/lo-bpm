package com.cxt.api.timeout;

import com.cxt.api.event.BpmNotifyConfigService;
import com.cxt.api.event.BpmNotifyTemplateType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四期 Q-22：超时通知器——按 Q-21 通知渠道（邮件/钉钉）与模板发送超时提醒、升级、自动通过通知。
 */
@Component
public class BpmNotifyTimeoutNotifier implements BpmTimeoutNotifier {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmNotifyTimeoutNotifier.class);

    private final BpmNotifyConfigService notifyConfigService;

    public BpmNotifyTimeoutNotifier(BpmNotifyConfigService notifyConfigService) {
        this.notifyConfigService = notifyConfigService;
    }

    @Override
    public void notify(BpmTimeoutModels.Notification notification) {
        if (notification == null) {
            return;
        }
        String systemCode = notification.systemCode == null ? "GLOBAL" : notification.systemCode;
        String templateCode = templateCodeOf(notification.eventType);
        Map<String, Object> policy = notifyConfigService.getPolicy(systemCode, notification.processKey);
        List<String> channels = new ArrayList<String>();
        Object chObj = policy.get("channels");
        if (chObj instanceof Iterable) {
            for (Object o : (Iterable<?>) chObj) {
                if (o != null && !String.valueOf(o).trim().isEmpty()) {
                    channels.add(String.valueOf(o).trim().toUpperCase());
                }
            }
        }
        if (channels.isEmpty()) {
            return;
        }
        String target = notification.targetUser == null ? "" : notification.targetUser;
        String bizId = "timeout:" + notification.taskId + ":" + notification.eventType + ":" + notification.round;
        Map<String, Object> variables = new LinkedHashMap<String, Object>();
        variables.put("taskId", notification.taskId);
        variables.put("taskName", notification.nodeName);
        variables.put("nodeName", notification.nodeName);
        variables.put("processInstanceId", notification.procInstId);
        variables.put("assignee", notification.assignee);
        variables.put("targetUser", target);
        variables.put("eventType", notification.eventType);
        variables.put("round", notification.round);
        variables.put("message", notification.message);
        variables.put("processUrl", notifyConfigService.processUrl(systemCode, notification.processKey, notification.taskId));
        for (String channel : channels) {
            try {
                Map<String, Object> log = notifyConfigService.sendWithVariables(
                        systemCode, templateCode, channel, target, bizId, variables);
                if ("SKIPPED".equals(String.valueOf(log.get("status")))) {
                    LOGGER.info("超时通知跳过（模板缺失或停用）：template={} channel={} taskId={}",
                            templateCode, channel, notification.taskId);
                }
            } catch (Exception e) {
                LOGGER.warn("超时通知发送失败 channel={} taskId={}: {}", channel, notification.taskId, e.getMessage());
            }
        }
    }

    private static String templateCodeOf(String eventType) {
        if ("ESCALATE".equalsIgnoreCase(eventType)) {
            return BpmNotifyTemplateType.TIMEOUT_ESCALATE.code();
        }
        if ("AUTO_PASS".equalsIgnoreCase(eventType)) {
            return BpmNotifyTemplateType.TIMEOUT_AUTO_PASS.code();
        }
        return BpmNotifyTemplateType.TIMEOUT_REMIND.code();
    }
}