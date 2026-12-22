package com.cxt.api.approval;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * B-03 签批语义请求 / 响应模型。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmApprovalModels {

    private BpmApprovalModels() {
    }

    public static class DedupeRequest implements Serializable {
        public List<String> assignees = new ArrayList<String>();
        public Boolean dedupe = Boolean.TRUE;
    }

    public static class DedupeResult implements Serializable {
        public List<String> assignees = new ArrayList<String>();
        public Integer removedCount = 0;
    }

    public static class AutoPassItem implements Serializable {
        public String userId;
        public String opinion;

        public AutoPassItem() {
        }

        public AutoPassItem(String userId, String opinion) {
            this.userId = userId;
            this.opinion = opinion;
        }
    }

    public static class AdjacentEvaluateRequest implements Serializable {
        public String nodeId;
        /** bpmn:UserTask / startEvent / endEvent 等类型标识，用于禁止开始/结束节点自动通过。 */
        public String nodeType = "bpmn:UserTask";
        public String previousNodeId;
        public String policy = BpmApprovalConstants.ADJACENT_KEEP;
        public Boolean dedupe = Boolean.TRUE;
        public Boolean autoPassEnabled = Boolean.FALSE;
        public Integer maxAutoPassChain = 20;
        public List<String> candidates = new ArrayList<String>();
        public List<String> previousApprovers = new ArrayList<String>();
        public Map<String, String> previousOpinions = new HashMap<String, String>();
        public List<String> visitedAutoPassNodes = new ArrayList<String>();
    }

    public static class AdjacentEvaluateResult implements Serializable {
        public String policy;
        public String nodeId;
        public List<String> keptAssignees = new ArrayList<String>();
        public List<AutoPassItem> autoPassed = new ArrayList<AutoPassItem>();
        public Boolean allAutoPassed = Boolean.FALSE;
        public String nextAction = "ASSIGN";
        public String guardMessage;
        public Integer removedDuplicates = 0;
    }

    public static class MultiInstanceEvaluateRequest implements Serializable {
        public Integer total = 0;
        public Integer approved = 0;
        public Integer rejected = 0;
        public String completionCondition = "all";
        public String rejectPolicy = "none";
    }

    public static class MultiInstanceEvaluateResult implements Serializable {
        public Boolean passed = Boolean.FALSE;
        public Boolean rejected = Boolean.FALSE;
        public Integer requiredApprovals = 0;
        public Integer requiredRejections = 0;
        public String completionRule;
        public String rejectRule;
        public String reason;
    }
}