package com.cxt.api.approval;

import com.cxt.api.service.BpmAuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B-03 去重 / 相邻重复审批人策略实现。
 *
 * <p>自动通过护栏：开始 / 结束节点禁止自动通过、节点开关未开启不自动通过、
 * 环路保护（已自动通过节点再次出现或链路超过上限）不自动通过；自动通过统一生成系统意见并写审计。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Service
public class BpmAdjacentPolicyServiceImpl implements BpmAdjacentPolicyService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmAdjacentPolicyServiceImpl.class);

    @Autowired(required = false)
    private BpmAuditService auditService;

    public void setAuditService(BpmAuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public BpmApprovalModels.DedupeResult dedupe(List<String> assignees) {
        List<String> source = assignees == null ? new ArrayList<String>() : assignees;
        List<String> unique = new ArrayList<String>(dedupePreserveOrder(source));
        BpmApprovalModels.DedupeResult result = new BpmApprovalModels.DedupeResult();
        result.assignees = unique;
        result.removedCount = Math.max(0, countNonBlank(source) - unique.size());
        return result;
    }

    @Override
    public BpmApprovalModels.AdjacentEvaluateResult evaluateAdjacent(String systemCode,
                                                                     BpmApprovalModels.AdjacentEvaluateRequest request) {
        if (request == null) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_INPUT, "请求不能为空");
        }
        BpmApprovalModels.AdjacentEvaluateResult result = new BpmApprovalModels.AdjacentEvaluateResult();
        result.nodeId = request.nodeId;
        String policy = BpmApprovalConstants.normalizeAdjacentPolicy(request.policy);
        result.policy = policy;

        List<String> rawCandidates = request.candidates == null ? new ArrayList<String>() : request.candidates;
        List<String> candidates;
        if (!Boolean.FALSE.equals(request.dedupe)) {
            List<String> unique = new ArrayList<String>(dedupePreserveOrder(rawCandidates));
            result.removedDuplicates = Math.max(0, countNonBlank(rawCandidates) - unique.size());
            candidates = unique;
        } else {
            candidates = new ArrayList<String>();
            for (String c : rawCandidates) {
                if (c != null) {
                    candidates.add(c.trim());
                }
            }
        }

        boolean boundaryNode = isBoundaryNode(request.nodeType);
        boolean autoPassEnabled = Boolean.TRUE.equals(request.autoPassEnabled);
        int maxChain = BpmApprovalConstants.parseMaxChain(request.maxAutoPassChain);
        List<String> visited = request.visitedAutoPassNodes == null
                ? new ArrayList<String>() : request.visitedAutoPassNodes;

        if (!BpmApprovalConstants.ADJACENT_KEEP.equals(policy)) {
            if (boundaryNode) {
                result.keptAssignees = candidates;
                result.guardMessage = "开始 / 结束节点禁止自动通过";
                audit(systemCode, request.nodeId, "AUTO_PASS_BLOCKED", "DENIED", result.guardMessage);
                return result;
            }
            if (!autoPassEnabled) {
                result.keptAssignees = candidates;
                result.guardMessage = "节点未开启自动通过开关";
                audit(systemCode, request.nodeId, "AUTO_PASS_BLOCKED", "DENIED", result.guardMessage);
                return result;
            }
            if ((request.nodeId != null && visited.contains(request.nodeId)) || visited.size() >= maxChain) {
                result.keptAssignees = candidates;
                result.guardMessage = "自动通过环路保护：已自动通过链路重复或超过上限 " + maxChain;
                audit(systemCode, request.nodeId, "AUTO_PASS_BLOCKED", "DENIED", result.guardMessage);
                return result;
            }
        }

        Set<String> previous = new HashSet<String>(dedupePreserveOrder(
                request.previousApprovers == null ? new ArrayList<String>() : request.previousApprovers));
        Map<String, String> previousOpinions = request.previousOpinions;
        List<String> kept = new ArrayList<String>();
        List<BpmApprovalModels.AutoPassItem> autoPassed = new ArrayList<BpmApprovalModels.AutoPassItem>();
        for (String candidate : candidates) {
            if (candidate.isEmpty()) {
                continue;
            }
            if (!BpmApprovalConstants.ADJACENT_KEEP.equals(policy) && previous.contains(candidate)) {
                String opinion;
                if (BpmApprovalConstants.ADJACENT_MERGE.equals(policy)) {
                    String prevOpinion = previousOpinions == null ? null : previousOpinions.get(candidate);
                    opinion = BpmApprovalConstants.SYSTEM_OPINION_MERGE_PREFIX
                            + (prevOpinion == null || prevOpinion.trim().isEmpty() ? "无" : prevOpinion.trim()) + "）";
                } else {
                    opinion = BpmApprovalConstants.SYSTEM_OPINION_DUPLICATE;
                }
                autoPassed.add(new BpmApprovalModels.AutoPassItem(candidate, opinion));
            } else {
                kept.add(candidate);
            }
        }
        result.keptAssignees = kept;
        result.autoPassed = autoPassed;
        result.allAutoPassed = kept.isEmpty() && !autoPassed.isEmpty();
        result.nextAction = result.allAutoPassed ? "AUTO_ADVANCE" : "ASSIGN";
        if (!autoPassed.isEmpty()) {
            StringBuilder detail = new StringBuilder();
            detail.append("policy=").append(policy).append(", count=").append(autoPassed.size());
            detail.append(", users=");
            for (int i = 0; i < autoPassed.size(); i++) {
                if (i > 0) {
                    detail.append(",");
                }
                detail.append(autoPassed.get(i).userId);
            }
            detail.append(", opinion=").append(autoPassed.get(0).opinion);
            audit(systemCode, request.nodeId, "AUTO_PASS_DUPLICATE", "SUCCESS", detail.toString());
        }
        return result;
    }

    private boolean isBoundaryNode(String nodeType) {
        if (nodeType == null) {
            return false;
        }
        String t = nodeType.toLowerCase();
        return t.contains("startevent") || t.contains("endevent");
    }

    private Set<String> dedupePreserveOrder(List<String> values) {
        Set<String> unique = new LinkedHashSet<String>();
        if (values == null) {
            return unique;
        }
        for (String value : values) {
            if (value != null) {
                String trimmed = value.trim();
                if (!trimmed.isEmpty()) {
                    unique.add(trimmed);
                }
            }
        }
        return unique;
    }

    private int countNonBlank(List<String> values) {
        int count = 0;
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                count++;
            }
        }
        return count;
    }

    private void audit(String systemCode, String nodeId, String action, String result, String detail) {
        if (auditService == null) {
            return;
        }
        try {
            auditService.record(systemCode, null, action, nodeId, result, null, null, null, detail);
        } catch (Exception e) {
            LOGGER.warn("[B-03] 写入签批审计失败（已忽略）：{}", e.getMessage());
        }
    }
}