package com.cxt.api.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * B-05 钉钉群机器人通知通道：target 为 http(s) webhook 地址，否则使用 bpm.notify.dingtalk.webhook 配置。
 */
@Component
public class DingTalkBpmNotificationChannel implements BpmNotificationChannel {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BpmExternalCallLogger callLogger;

    @Value("${bpm.notify.dingtalk.webhook:}")
    private String defaultWebhook = "";

    public DingTalkBpmNotificationChannel(BpmExternalCallLogger callLogger) {
        this.callLogger = callLogger;
    }

    public void setDefaultWebhook(String defaultWebhook) {
        this.defaultWebhook = defaultWebhook;
    }

    @Override
    public String channel() {
        return "DINGTALK";
    }

    @Override
    public void send(BpmRenderedNotification notification) throws Exception {
        String url = notification.target != null && notification.target.startsWith("http")
                ? notification.target : defaultWebhook;
        if (url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("钉钉 webhook 地址未配置");
        }
        String text = (notification.title == null ? "" : notification.title + "\n")
                + (notification.content == null ? "" : notification.content);
        if (notification.actionUrl != null && !notification.actionUrl.trim().isEmpty()) {
            text = text + "\n处理地址：" + notification.actionUrl;
        }
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("msgtype", "text");
        Map<String, Object> msg = new LinkedHashMap<String, Object>();
        msg.put("content", text);
        body.put("text", msg);
        String json = JSON.writeValueAsString(body);

        long start = System.currentTimeMillis();
        HttpURLConnection conn = null;
        boolean success = false;
        String statusCode = null;
        String error = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            OutputStream os = conn.getOutputStream();
            os.write(json.getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            statusCode = String.valueOf(code);
            success = code >= 200 && code < 300;
            if (!success) {
                InputStream es = conn.getErrorStream();
                error = "钉钉返回 HTTP " + code + (es == null ? "" : " " + readAll(es));
            } else {
                readAll(conn.getInputStream());
            }
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw e;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
            callLogger.record(notification.systemCode, "DINGTALK", notification.templateCode, "POST", url,
                    success, statusCode, System.currentTimeMillis() - start, error);
        }
    }

    private static String readAll(InputStream in) {
        try {
            byte[] buf = new byte[1024];
            StringBuilder sb = new StringBuilder();
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            }
            in.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}