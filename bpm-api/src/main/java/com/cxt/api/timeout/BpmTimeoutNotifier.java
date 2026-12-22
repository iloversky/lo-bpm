package com.cxt.api.timeout;

/**
 * 超时通知投递 SPI（B-04）。默认仅记日志 / 写超时事件，B-05 的邮件、钉钉等通道通过实现本接口接入。
 */
public interface BpmTimeoutNotifier {
    void notify(BpmTimeoutModels.Notification notification);
}