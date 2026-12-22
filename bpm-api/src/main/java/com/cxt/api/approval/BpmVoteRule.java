package com.cxt.api.approval;

/**
 * B-03 多实例完成条件 / 驳回条件规则。
 *
 * <p>支持：`all`、`any`、`count:N`、`ratio:0.6`；`none` 仅用于驳回策略表示不自动驳回。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmVoteRule {

    public enum Type {
        ALL, ANY, COUNT, RATIO, NONE
    }

    private final String raw;
    private final Type type;
    private final int count;
    private final double ratio;

    private BpmVoteRule(String raw, Type type, int count, double ratio) {
        this.raw = raw;
        this.type = type;
        this.count = count;
        this.ratio = ratio;
    }

    public static BpmVoteRule parseCompletion(String expression) {
        return parse(expression, false);
    }

    public static BpmVoteRule parseReject(String expression) {
        if (expression == null || expression.trim().isEmpty() || "none".equalsIgnoreCase(expression.trim())) {
            return new BpmVoteRule("none", Type.NONE, 0, 0);
        }
        try {
            return parse(expression, false);
        } catch (BpmApprovalException e) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "驳回条件非法：" + e.getMessage());
        }
    }

    private static BpmVoteRule parse(String expression, boolean allowNone) {
        if (expression == null || expression.trim().isEmpty()) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "票数 / 比例完成条件不能为空");
        }
        String text = expression.trim();
        String lower = text.toLowerCase();
        if ("all".equals(lower)) {
            return new BpmVoteRule(text, Type.ALL, 0, 0);
        }
        if ("any".equals(lower)) {
            return new BpmVoteRule(text, Type.ANY, 0, 0);
        }
        if (allowNone && "none".equals(lower)) {
            return new BpmVoteRule(text, Type.NONE, 0, 0);
        }
        if (lower.startsWith("count:")) {
            String num = text.substring("count:".length()).trim();
            int n;
            try {
                n = Integer.parseInt(num);
            } catch (NumberFormatException e) {
                throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "count 条件必须为正整数：" + text);
            }
            if (n <= 0) {
                throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "count 条件必须为正整数：" + text);
            }
            return new BpmVoteRule(text, Type.COUNT, n, 0);
        }
        if (lower.startsWith("ratio:")) {
            String num = text.substring("ratio:".length()).trim();
            double r;
            try {
                r = Double.parseDouble(num);
            } catch (NumberFormatException e) {
                throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "ratio 条件必须为 (0,1] 小数：" + text);
            }
            if (r <= 0 || r > 1) {
                throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "ratio 条件必须为 (0,1] 小数：" + text);
            }
            return new BpmVoteRule(text, Type.RATIO, 0, r);
        }
        throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG,
                "不支持的完成条件（仅支持 all/any/count:N/ratio:0.x）：" + text);
    }

    public Type getType() {
        return type;
    }

    public String getRaw() {
        return raw;
    }

    public int getCount() {
        return count;
    }

    public double getRatio() {
        return ratio;
    }

    /** 计算当前规则需要的最少通过 / 驳回票数；total<=0 时返回 0。 */
    public int requiredVotes(int total) {
        if (total <= 0 || type == Type.NONE) {
            return 0;
        }
        switch (type) {
            case ALL:
                return total;
            case ANY:
                return 1;
            case COUNT:
                return Math.min(count, total);
            case RATIO:
                return Math.min(total, (int) Math.ceil(total * ratio - 1e-9));
            default:
                return 0;
        }
    }

    public boolean isSatisfied(int total, int done) {
        if (total <= 0 || type == Type.NONE) {
            return false;
        }
        if (type == Type.ALL) {
            return done >= total;
        }
        if (type == Type.ANY) {
            return done >= 1;
        }
        if (type == Type.COUNT) {
            return done >= count;
        }
        return done >= requiredVotes(total);
    }
}