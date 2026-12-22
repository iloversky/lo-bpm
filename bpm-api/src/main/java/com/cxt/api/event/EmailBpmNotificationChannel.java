package com.cxt.api.event;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * B-05 邮件通知通道。spring.mail.* 未配置时发送会抛出明确错误并记录通知失败日志。
 */
@Component
public class EmailBpmNotificationChannel implements BpmNotificationChannel {
    @Autowired(required = false)
    private JavaMailSender mailSender;

    public void setMailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public void send(BpmRenderedNotification notification) {
        if (mailSender == null) {
            throw new IllegalStateException("邮件通道未配置 JavaMailSender（请检查 spring.mail.*）");
        }
        if (notification.target == null || notification.target.trim().isEmpty()) {
            throw new IllegalArgumentException("邮件收件人不能为空");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(notification.target);
        message.setSubject(notification.title == null ? "" : notification.title);
        String text = notification.content == null ? "" : notification.content;
        if (notification.actionUrl != null && !notification.actionUrl.trim().isEmpty()) {
            text = text + "\n处理地址：" + notification.actionUrl;
        }
        message.setText(text);
        mailSender.send(message);
    }
}