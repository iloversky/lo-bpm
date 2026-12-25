package com.cxt.api.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * B-05 钉钉群机器人通知通道。
 *
 * <p>优先使用“消息通知 → 通知渠道配置”中的全局 Webhook 与加签密钥；未配置时回退
 * bpm.notify.dingtalk.webhook。通知目标为 http(s) 地址时仍可按目标地址覆盖，兼容历史策略。</p>
 */
@Component
public class DingTalkBpmNotificationChannel implements BpmNotificationChannel {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BpmExternalCallLogger callLogger;

    @Value("${bpm.notify.dingtalk.webhook:}")
    private String defaultWebhook = "";

    @Autowired(required = false)
    private BpmNotifyChannelConfigService channelConfig;

    public DingTalkBpmNotificationChannel(BpmExternalCallLogger callLogger) {
        this.callLogger = callLogger;
    }

    public void setDefaultWebhook(String defaultWebhook) {
        this.defaultWebhook = defaultWebhook;
    }

    public void setChannelConfig(BpmNotifyChannelConfigService channelConfig) {
        this.channelConfig = channelConfig;
    }

    @Override
    public String channel() {
        return "DINGTALK";
    }

    @Override
    public void send(BpmRenderedNotification notification) throws Exception {
        BpmNotifyChannelConfigService.DingTalkConfig cfg =
                channelConfig == null ? null : channelConfig.getDingTalkConfig();
        String configuredWebhook = cfg == null ? "" : cfg.webhook;
        String secret = cfg == null ? "" : cfg.secret;
        String url = notification.target != null && notification.target.startsWith("http")
                ? notification.target : configuredWebhook;
        if (url == null || url.trim().isEmpty()) {
            url = defaultWebhook;
        }
        if (url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("钉钉 webhook 地址未配置，请在“消息通知 → 通知渠道配置”中配置");
        }
        url = signedUrl(url.trim(), secret, System.currentTimeMillis());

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
            if (code < 200 || code >= 300) {
                InputStream es = conn.getErrorStream();
                error = "钉钉返回 HTTP " + code + (es == null ? "" : " " + readAll(es));
                throw new IllegalStateException(error);
            }
            String responseBody = readAll(conn.getInputStream());
            JsonNode root = responseBody == null || responseBody.trim().isEmpty()
                    ? null : JSON.readTree(responseBody);
            if (root != null && root.has("errcode") && root.get("errcode").asInt() != 0) {
                error = "钉钉返回 errcode=" + root.get("errcode").asInt()
                        + " errmsg=" + root.path("errmsg").asText("");
                throw new IllegalStateException(error);
            }
            success = true;
        } catch (Exception e) {
            if (error == null) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            throw e;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
            callLogger.record(notification.systemCode, "DINGTALK", notification.templateCode, "POST", url,
                    success, statusCode, System.currentTimeMillis() - start, error);
        }
    }

    /** 按钉钉群机器人安全设置追加 timestamp 与 HMAC-SHA256 签名。 */
    static String signedUrl(String webhook, String secret, long timestamp) throws Exception {
        if (secret == null || secret.trim().isEmpty()) {
            return webhook;
        }
        String stringToSign = timestamp + "\n" + secret;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signData = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        String sign = URLEncoder.encode(Base64.getEncoder().encodeToString(signData), StandardCharsets.UTF_8);
        return webhook + (webhook.contains("?") ? "&" : "?") + "timestamp=" + timestamp + "&sign=" + sign;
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