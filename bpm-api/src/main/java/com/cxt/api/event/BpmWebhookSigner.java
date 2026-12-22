package com.cxt.api.event;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * B-05 Webhook 回调签名：hex(HMAC-SHA256(secret, timestamp + "\n" + nonce + "\n" + body))。
 * 请求头：X-BPM-Event-Id / X-BPM-Event-Type / X-BPM-Timestamp / X-BPM-Nonce / X-BPM-Signature。
 */
public final class BpmWebhookSigner {
    public static final String HEADER_EVENT_ID = "X-BPM-Event-Id";
    public static final String HEADER_EVENT_TYPE = "X-BPM-Event-Type";
    public static final String HEADER_TIMESTAMP = "X-BPM-Timestamp";
    public static final String HEADER_NONCE = "X-BPM-Nonce";
    public static final String HEADER_SIGNATURE = "X-BPM-Signature";
    /** 允许的时间戳偏差（秒），默认 300 秒，防重放。 */
    public static final long DEFAULT_TOLERANCE_SECONDS = 300L;

    private BpmWebhookSigner() {
    }

    public static String sign(String secret, String timestamp, String nonce, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec((secret == null ? "" : secret).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String payload = timestamp + "\n" + nonce + "\n" + (body == null ? "" : body);
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Webhook 签名失败: " + e.getMessage(), e);
        }
    }

    /**
     * 验证签名（供接收方 / 联调工具复用）：常量时间比较 + 时间戳窗口校验。
     */
    public static boolean verify(String secret, String timestamp, String nonce, String body, String signature,
                                 long nowSeconds, long toleranceSeconds) {
        if (timestamp == null || nonce == null || signature == null) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        if (Math.abs(nowSeconds - ts) > toleranceSeconds) {
            return false;
        }
        String expected = sign(secret, timestamp, nonce, body);
        if (expected.length() != signature.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < expected.length(); i++) {
            diff |= expected.charAt(i) ^ signature.charAt(i);
        }
        return diff == 0;
    }
}