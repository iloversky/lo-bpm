package com.cxt.api.event;

/**
 * 已渲染的通知消息（B-05）。
 */
public class BpmRenderedNotification {
    public String systemCode;
    public String templateCode;
    public String channel;
    public String target;
    public String title;
    public String content;
    public String actionUrl;
    public String bizId;
}