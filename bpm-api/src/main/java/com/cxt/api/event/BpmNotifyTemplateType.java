package com.cxt.api.event;

import java.util.Locale;

/**
 * 系统内置通知模板类型（固定枚举）。
 *
 * <p>后端自动触发通知时按固定编码读取模板；管理端只能从这些类型中选择，
 * 不再让用户手填模板编码。</p>
 */
public enum BpmNotifyTemplateType {

    TODO_NOTIFY("待办通知"),
    TIMEOUT_REMIND("超时提醒"),
    TIMEOUT_ESCALATE("超时升级"),
    TIMEOUT_AUTO_PASS("超时自动通过");

    private final String label;

    BpmNotifyTemplateType(String label) {
        this.label = label;
    }

    public String code() {
        return name();
    }

    public String label() {
        return label;
    }

    /** 归一化并匹配枚举；不支持时返回 null。 */
    public static BpmNotifyTemplateType fromCode(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        for (BpmNotifyTemplateType type : values()) {
            if (type.name().equals(normalized)) {
                return type;
            }
        }
        return null;
    }

    public static boolean isSupported(String code) {
        return fromCode(code) != null;
    }

    public static String supportedCodes() {
        StringBuilder sb = new StringBuilder();
        for (BpmNotifyTemplateType type : values()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(type.name());
        }
        return sb.toString();
    }
}