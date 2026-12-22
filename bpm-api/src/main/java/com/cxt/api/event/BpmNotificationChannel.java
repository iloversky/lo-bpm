package com.cxt.api.event;

/**
 * 通知分发通道 SPI（B-05）。首批实现 EMAIL / DINGTALK，后续短信、企业微信按此扩展。
 */
public interface BpmNotificationChannel {
    /** 通道编码（大写），如 EMAIL / DINGTALK。 */
    String channel();

    void send(BpmRenderedNotification notification) throws Exception;
}