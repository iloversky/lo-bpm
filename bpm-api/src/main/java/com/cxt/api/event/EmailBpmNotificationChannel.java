package com.cxt.api.event;

import com.cxt.api.identity.BpmIdentityModels;
import com.cxt.api.identity.BpmIdentityProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * B-05 邮件通知通道。
 *
 * <p>优先使用“消息通知 → 通知渠道配置”中的全局 SMTP 配置；未配置时回退 spring.mail.*。
 * 收件人支持直接填写邮箱地址，或填写系统用户名后通过人员组织接口解析邮箱。</p>
 */
@Component
public class EmailBpmNotificationChannel implements BpmNotificationChannel {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailBpmNotificationChannel.class);

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired(required = false)
    private BpmNotifyChannelConfigService channelConfig;

    @Autowired(required = false)
    private BpmIdentityProvider identityProvider;

    @Autowired(required = false)
    private com.cxt.api.identity.BpmIdentityInterfaceService identityInterfaceService;

    @Value("${spring.mail.from:}")
    private String legacyFrom = "";

    public void setMailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void setChannelConfig(BpmNotifyChannelConfigService channelConfig) {
        this.channelConfig = channelConfig;
    }

    public void setIdentityProvider(BpmIdentityProvider identityProvider) {
        this.identityProvider = identityProvider;
    }

    public void setLegacyFrom(String legacyFrom) {
        this.legacyFrom = legacyFrom;
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public void send(BpmRenderedNotification notification) {
        BpmNotifyChannelConfigService.EmailConfig cfg =
                channelConfig == null ? null : channelConfig.getEmailConfig();
        JavaMailSender sender;
        String from;
        if (cfg != null && cfg.configured) {
            sender = buildMailSender(cfg);
            from = cfg.from;
        } else {
            sender = mailSender;
            from = legacyFrom;
        }
        if (sender == null) {
            throw new IllegalStateException("邮件通道未配置：请在“消息通知 → 通知渠道配置”中配置 SMTP，或检查 spring.mail.*");
        }
        String[] recipients = resolveRecipients(notification);
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(recipients);
        if (notBlank(from)) {
            message.setFrom(from.trim());
        }
        message.setSubject(notification.title == null ? "" : notification.title);
        String text = notification.content == null ? "" : notification.content;
        if (notification.actionUrl != null && !notification.actionUrl.trim().isEmpty()) {
            text = text + "\n处理地址：" + notification.actionUrl;
        }
        message.setText(text);
        sender.send(message);
    }

    private JavaMailSender buildMailSender(BpmNotifyChannelConfigService.EmailConfig cfg) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(cfg.host);
        sender.setPort(cfg.port);
        sender.setDefaultEncoding("UTF-8");
        if (notBlank(cfg.username)) {
            sender.setUsername(cfg.username);
            sender.setPassword(cfg.password == null ? "" : cfg.password);
        }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", notBlank(cfg.username) ? "true" : "false");
        props.put("mail.smtp.ssl.enable", String.valueOf(cfg.sslEnabled));
        props.put("mail.smtp.starttls.enable", String.valueOf(cfg.starttlsEnabled));
        props.put("mail.smtp.starttls.required", String.valueOf(cfg.starttlsEnabled));
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "5000");
        props.put("mail.smtp.writetimeout", "5000");
        return sender;
    }

    private String[] resolveRecipients(BpmRenderedNotification notification) {
        String target = notification.target == null ? "" : notification.target.trim();
        if (target.isEmpty()) {
            throw new IllegalArgumentException("邮件收件人不能为空");
        }
        String[] parts = target.split("[,;]");
        List<String> recipients = new ArrayList<String>();
        for (String part : parts) {
            String value = part.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (value.contains("@")) {
                recipients.add(value);
            } else {
                String email = lookupEmail(notification.systemCode, value);
                if (!notBlank(email)) {
                    throw new IllegalArgumentException("无法解析收件人邮箱：" + value
                            + "（请填写邮箱地址，或检查人员组织接口返回的 email 字段）");
                }
                recipients.add(email.trim());
            }
        }
        if (recipients.isEmpty()) {
            throw new IllegalArgumentException("邮件收件人不能为空");
        }
        return recipients.toArray(new String[0]);
    }

    private String lookupEmail(String systemCode, String username) {
        if (!notBlank(username)) {
            return null;
        }
        // 1) 优先按“系统设置 → 人员组织接口”的 USER_LOOKUP 配置向业务系统查询邮箱
        if (identityInterfaceService != null) {
            try {
                String email = identityInterfaceService.lookupUserEmail(systemCode, username);
                if (notBlank(email)) {
                    return email;
                }
            } catch (Exception e) {
                LOGGER.debug("人员组织接口解析邮箱失败 system={} user={}: {}", systemCode, username, e.getMessage());
            }
        }
        // 2) 回退到外部身份 SPI（identity.providers.* 配置的数据源）
        if (identityProvider == null) {
            return null;
        }
        List<String> codes = new ArrayList<String>();
        if (notBlank(systemCode) && !"GLOBAL".equalsIgnoreCase(systemCode.trim())) {
            codes.add(systemCode.trim());
        }
        codes.add("GLOBAL");
        for (String code : codes) {
            try {
                BpmIdentityModels.User user = identityProvider.getUser(code, username);
                if (user != null && notBlank(user.email)) {
                    return user.email;
                }
            } catch (Exception e) {
                LOGGER.debug("通过人员组织接口解析邮箱失败 system={} user={}: {}", code, username, e.getMessage());
            }
        }
        return null;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }
}