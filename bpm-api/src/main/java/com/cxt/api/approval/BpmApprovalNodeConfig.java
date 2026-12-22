package com.cxt.api.approval;

/**
 * B-03 节点签批配置（从设计器节点扩展属性解析）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmApprovalNodeConfig {

    private boolean dedupe = true;
    private String adjacentPolicy = BpmApprovalConstants.ADJACENT_KEEP;
    private String completionCondition = "all";
    private String rejectPolicy = "none";
    private boolean autoPassEnabled = false;
    private int maxAutoPassChain = 20;

    public boolean isDedupe() { return dedupe; }
    public void setDedupe(boolean dedupe) { this.dedupe = dedupe; }
    public String getAdjacentPolicy() { return adjacentPolicy; }
    public void setAdjacentPolicy(String adjacentPolicy) { this.adjacentPolicy = adjacentPolicy; }
    public String getCompletionCondition() { return completionCondition; }
    public void setCompletionCondition(String completionCondition) { this.completionCondition = completionCondition; }
    public String getRejectPolicy() { return rejectPolicy; }
    public void setRejectPolicy(String rejectPolicy) { this.rejectPolicy = rejectPolicy; }
    public boolean isAutoPassEnabled() { return autoPassEnabled; }
    public void setAutoPassEnabled(boolean autoPassEnabled) { this.autoPassEnabled = autoPassEnabled; }
    public int getMaxAutoPassChain() { return maxAutoPassChain; }
    public void setMaxAutoPassChain(int maxAutoPassChain) { this.maxAutoPassChain = maxAutoPassChain; }
}