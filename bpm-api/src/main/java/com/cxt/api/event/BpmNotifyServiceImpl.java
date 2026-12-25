package com.cxt.api.event;

import com.cxt.api.mapper.BpmEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * B-05 通知分发：模板保存、${var} 渲染、按通道 SPI 发送并记录通知日志。
 */
@Service
public class BpmNotifyServiceImpl {
    private static final Logger log = LoggerFactory.getLogger(BpmNotifyServiceImpl.class);
    private static final Pattern VAR = Pattern.compile("\\$\\{([A-Za-z0-9_.-]+)\\}");

    private final BpmEventMapper mapper;
    private final Map<String, BpmNotificationChannel> channels = new LinkedHashMap<String, BpmNotificationChannel>();

    public BpmNotifyServiceImpl(BpmEventMapper mapper, List<BpmNotificationChannel> channelList) {
        this.mapper = mapper;
        if (channelList != null) {
            for (BpmNotificationChannel c : channelList) {
                channels.put(normalizeChannel(c.channel()), c);
            }
        }
    }

    public Map<String, Object> saveTemplate(Map<String, Object> req) {
        if (req == null) {
            throw new IllegalArgumentException("模板请求不能为空");
        }
        String systemCode = BpmEventMaps.str(req, "systemCode", "GLOBAL");
        String rawTemplateCode = BpmEventMaps.str(req, "templateCode");
        BpmNotifyTemplateType templateType = BpmNotifyTemplateType.fromCode(rawTemplateCode);
        if (rawTemplateCode == null || templateType == null) {
            throw new IllegalArgumentException("模板类型不支持：" + rawTemplateCode
                    + "，可选值：" + BpmNotifyTemplateType.supportedCodes());
        }
        String templateCode = templateType.code();
        String channel = normalizeChannel(BpmEventMaps.str(req, "channel"));
        String content = BpmEventMaps.str(req, "contentTemplate");
        if (channel == null || content == null || content.trim().isEmpty()) {
            throw new IllegalArgumentException("channel、contentTemplate 不能为空");
        }
        Map<String, Object> existing = mapper.selectTemplate(systemCode, templateCode, channel);
        Date now = new Date();
        Map<String, Object> t = new LinkedHashMap<String, Object>();
        t.put("id", existing != null ? BpmEventMaps.str(existing, "id") : UUID.randomUUID().toString());
        t.put("system_code", systemCode);
        t.put("template_code", templateCode.trim());
        t.put("name", BpmEventMaps.str(req, "name", templateCode));
        t.put("channel", channel);
        t.put("title_template", BpmEventMaps.str(req, "titleTemplate", ""));
        t.put("content_template", content);
        t.put("action_url_template", BpmEventMaps.str(req, "actionUrlTemplate", ""));
        Object enabled = req.containsKey("enabled") ? req.get("enabled") : Boolean.TRUE;
        t.put("enabled", BpmEventMaps.isTrue(enabled) ? 1 : 0);
        t.put("created_at", existing != null ? BpmEventMaps.date(existing, "created_at") : now);
        t.put("updated_at", now);
        if (existing != null) {
            mapper.updateTemplate(t);
        } else {
            mapper.insertTemplate(t);
        }
        return t;
    }

    public List<Map<String, Object>> listTemplates(String systemCode) {
        return mapper.selectTemplates(systemCode);
    }

    public String render(String template, Map<String, ?> variables) {
        if (template == null) {
            return "";
        }
        Matcher m = VAR.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            Object v = variables == null ? null : variables.get(m.group(1));
            String rep = v == null ? "" : String.valueOf(v);
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public Map<String, Object> send(String systemCode, String templateCode, String channel, String target,
                                    String bizId, Map<String, ?> variables) {
        String ch = normalizeChannel(channel);
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = systemCode;
        n.templateCode = templateCode;
        n.channel = ch;
        n.target = target;
        n.bizId = bizId;
        BpmNotificationChannel sender = ch == null ? null : channels.get(ch);
        if (sender == null) {
            return writeLog(n, null, null, "FAILED", "通知通道未实现: " + channel);
        }
        Map<String, Object> template = templateCode == null ? null : mapper.selectTemplate(systemCode, templateCode, ch);
        if (template == null) {
            template = templateCode == null ? null : mapper.selectTemplate("GLOBAL", templateCode, ch);
        }
        if (template == null) {
            return writeLog(n, null, null, "SKIPPED", "通知模板不存在");
        }
        if (BpmEventMaps.intVal(template, "enabled", 1) != 1) {
            n.title = "";
            return writeLog(n, n.title, "", "SKIPPED", "通知模板已停用");
        }
        n.title = render(BpmEventMaps.str(template, "title_template", templateCode), variables);
        n.content = render(BpmEventMaps.str(template, "content_template", ""), variables);
        n.actionUrl = render(BpmEventMaps.str(template, "action_url_template", ""), variables);
        try {
            sender.send(n);
            return writeLog(n, n.title, n.content, "SUCCESS", null);
        } catch (Exception e) {
            log.warn("[B-05] 通知发送失败 template={} channel={} target={}: {}", templateCode, ch, target, e.getMessage());
            return writeLog(n, n.title, n.content, "FAILED",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    /** 按已渲染内容重新发送（Q-21 通知日志失败重试）。 */
    public Map<String, Object> sendRendered(String systemCode, String templateCode, String channel, String target,
                                            String bizId, String title, String content, String actionUrl) {
        String ch = normalizeChannel(channel);
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = systemCode;
        n.templateCode = templateCode;
        n.channel = ch;
        n.target = target;
        n.bizId = bizId;
        n.title = title;
        n.content = content;
        n.actionUrl = actionUrl == null ? "" : actionUrl;
        BpmNotificationChannel sender = ch == null ? null : channels.get(ch);
        if (sender == null) {
            return writeLog(n, n.title, n.content, "FAILED", "通知通道未实现: " + channel);
        }
        try {
            sender.send(n);
            return writeLog(n, n.title, n.content, "SUCCESS", null);
        } catch (Exception e) {
            log.warn("[B-05] 通知重试失败 template={} channel={} target={}: {}", templateCode, ch, target, e.getMessage());
            return writeLog(n, n.title, n.content, "FAILED",
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    public List<Map<String, Object>> logs(String systemCode, int limit) {
        return mapper.selectNotifyLogs(systemCode, limit <= 0 ? 100 : Math.min(limit, 500));
    }

    private Map<String, Object> writeLog(BpmRenderedNotification n, String title, String content,
                                         String status, String error) {
        Map<String, Object> l = new LinkedHashMap<String, Object>();
        l.put("id", UUID.randomUUID().toString());
        l.put("system_code", n.systemCode);
        l.put("template_code", n.templateCode);
        l.put("channel", n.channel);
        l.put("target", n.target);
        l.put("title", title);
        l.put("content", content);
        l.put("biz_id", n.bizId);
        l.put("status", status);
        l.put("error_message", BpmExternalCallLogger.truncate(error, 1000));
        l.put("created_at", new Date());
        try {
            mapper.insertNotifyLog(l);
        } catch (Exception e) {
            log.warn("[B-05] 写通知日志失败: {}", e.getMessage());
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>(l);
        out.put("title", title);
        out.put("content", content);
        out.put("actionUrl", n.actionUrl);
        out.put("status", status);
        out.put("errorMessage", error);
        return out;
    }

    public static String normalizeChannel(String channel) {
        if (channel == null || channel.trim().isEmpty()) {
            return null;
        }
        String c = channel.trim().toUpperCase();
        if ("DINGDING".equals(c) || "DING".equals(c)) {
            return "DINGTALK";
        }
        return c;
    }

    public List<String> channelNames() {
        return new ArrayList<String>(channels.keySet());
    }
}
