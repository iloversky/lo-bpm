package com.cxt.api.timeout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * B-04 默认通知实现：仅记录日志，B-05 接入邮件 / 钉钉等真实通道。
 */
@Component
public class LoggingBpmTimeoutNotifier implements BpmTimeoutNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingBpmTimeoutNotifier.class);

    @Override
    public void notify(BpmTimeoutModels.Notification notification) {
        log.info("[B-04] 超时通知 type={} round={} taskId={} target={} message={}",
                notification.eventType, notification.round, notification.taskId,
                notification.targetUser, notification.message);
    }}
