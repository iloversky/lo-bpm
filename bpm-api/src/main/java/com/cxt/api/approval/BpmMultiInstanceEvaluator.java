package com.cxt.api.approval;

import org.springframework.stereotype.Component;

/**
 * B-03 多实例完成条件 / 驳回条件求值器。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
public class BpmMultiInstanceEvaluator {

    public BpmApprovalModels.MultiInstanceEvaluateResult evaluate(BpmApprovalModels.MultiInstanceEvaluateRequest request) {
        if (request == null) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_INPUT, "请求不能为空");
        }
        int total = request.total == null ? 0 : request.total;
        int approved = request.approved == null ? 0 : request.approved;
        int rejected = request.rejected == null ? 0 : request.rejected;
        if (total < 0 || approved < 0 || rejected < 0) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_INPUT, "票数不能为负数");
        }
        if (approved + rejected > total) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_INPUT, "已处理票数不能超过总人数");
        }
        BpmVoteRule completionRule;
        try {
            completionRule = BpmVoteRule.parseCompletion(request.completionCondition);
        } catch (BpmApprovalException e) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG,
                    "完成条件非法：" + e.getMessage());
        }
        BpmVoteRule rejectRule = BpmVoteRule.parseReject(request.rejectPolicy);

        BpmApprovalModels.MultiInstanceEvaluateResult result = new BpmApprovalModels.MultiInstanceEvaluateResult();
        result.completionRule = completionRule.getRaw();
        result.rejectRule = rejectRule.getRaw();
        result.requiredApprovals = completionRule.requiredVotes(total);
        result.requiredRejections = rejectRule.requiredVotes(total);

        boolean rejectTriggered = rejectRule.getType() != BpmVoteRule.Type.NONE
                && rejectRule.isSatisfied(total, rejected);
        boolean passTriggered = completionRule.isSatisfied(total, approved);
        result.rejected = rejectTriggered;
        result.passed = !rejectTriggered && passTriggered;
        if (rejectTriggered) {
            result.reason = "达到驳回条件（" + rejectRule.getRaw() + "），不再自动通过";
        } else if (passTriggered) {
            result.reason = "达到通过条件（" + completionRule.getRaw() + "）";
        } else if (total <= 0) {
            result.reason = "总人数为 0，无法完成";
        } else {
            result.reason = "尚未达到通过条件：已通过 " + approved + " / 需要 " + result.requiredApprovals;
        }
        return result;
    }
}