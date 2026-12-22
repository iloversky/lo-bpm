package com.cxt.api.approval;

import java.util.HashMap;
import java.util.Map;

/**
 * B-03 签批语义枚举与配置键。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmApprovalConstants {

    private BpmApprovalConstants() {
    }

    public static final String SYSTEM_OPINION_DUPLICATE = "重复审批人自动通过";
    public static final String SYSTEM_OPINION_MERGE_PREFIX = "相邻节点重复审批人自动通过（已合并上节点意见：";

    public static final String ADJACENT_KEEP = "KEEP";
    public static final String ADJACENT_SKIP = "SKIP";
    public static final String ADJACENT_MERGE = "MERGE";

    public static final String ATTR_DEDUPE = "approvalDedupe";
    public static final String ATTR_ADJACENT_POLICY = "approvalAdjacentPolicy";
    public static final String ATTR_COMPLETION_CONDITION = "approvalCompletionCondition";
    public static final String ATTR_REJECT_POLICY = "approvalRejectPolicy";
    public static final String ATTR_AUTO_PASS_ENABLED = "approvalAutoPassEnabled";
    public static final String ATTR_MAX_AUTO_PASS_CHAIN = "approvalMaxAutoPassChain";

    public static String normalizeAdjacentPolicy(String value) {
        if (value == null || value.trim().isEmpty()) {
            return ADJACENT_KEEP;
        }
        String v = value.trim().toUpperCase();
        if (ADJACENT_SKIP.equals(v) || ADJACENT_MERGE.equals(v) || ADJACENT_KEEP.equals(v)) {
            return v;
        }
        throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "不支持的相邻重复审批人策略：" + value);
    }

    public static int parseMaxChain(Integer value) {
        if (value == null) {
            return 20;
        }
        if (value <= 0 || value > 200) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "自动通过环路保护上限须在 1~200");
        }
        return value;
    }

    /** 从 BPMN 扩展属性 Map 中取配置；兼容 activiti:xxx / bpm:xxx / xxx。 */
    public static String attr(Map<String, Object> attrs, String key) {
        if (attrs == null || key == null) {
            return null;
        }
        String target = key.toLowerCase();
        Map<String, Object> normalized = new HashMap<String, Object>();
        for (Map.Entry<String, Object> e : attrs.entrySet()) {
            if (e.getKey() == null) {
                continue;
            }
            String k = e.getKey();
            int colon = k.indexOf(':');
            if (colon >= 0) {
                k = k.substring(colon + 1);
            }
            normalized.put(k.toLowerCase(), e.getValue());
        }
        Object value = normalized.get(target);
        return value == null ? null : String.valueOf(value).trim();
    }
}