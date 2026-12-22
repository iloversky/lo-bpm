package com.cxt.api.approval;

import java.util.List;

/**
 * B-03 签批去重与相邻重复审批人策略服务。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmAdjacentPolicyService {

    BpmApprovalModels.DedupeResult dedupe(List<String> assignees);

    BpmApprovalModels.AdjacentEvaluateResult evaluateAdjacent(String systemCode,
                                                              BpmApprovalModels.AdjacentEvaluateRequest request);
}