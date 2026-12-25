package com.cxt.api.dto;

import java.util.List;
import java.util.Map;

/**
 * 对外流程接口（/api/v1/flow/**）统一请求体。
 *
 * <p>所有动作均使用 JSON Body，不再使用表单嵌套的 variables 字符串；
 * username 表示当前处理人/实际操作人，与业务系统访问 Token 分离。</p>
 */
public final class BpmFlowRequests {

    private BpmFlowRequests() {
    }

    /** 启动流程或再次提交流程实例。 */
    public static class StartRequest {
        private String procDefId;
        private String instId;
        private String busKey;
        private String startNodeId;
        private String username;
        private Map<String, Object> variables;

        public String getProcDefId() { return procDefId; }
        public void setProcDefId(String procDefId) { this.procDefId = procDefId; }
        public String getInstId() { return instId; }
        public void setInstId(String instId) { this.instId = instId; }
        public String getBusKey() { return busKey; }
        public void setBusKey(String busKey) { this.busKey = busKey; }
        public String getStartNodeId() { return startNodeId; }
        public void setStartNodeId(String startNodeId) { this.startNodeId = startNodeId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    }

    /** 提交任务。 */
    public static class SubmitRequest {
        private String actDefId;
        private String destinationNodeId;
        private String username;
        private Map<String, Object> variables;

        public String getActDefId() { return actDefId; }
        public void setActDefId(String actDefId) { this.actDefId = actDefId; }
        public String getDestinationNodeId() { return destinationNodeId; }
        public void setDestinationNodeId(String destinationNodeId) { this.destinationNodeId = destinationNodeId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    }

    /** 退回任务。 */
    public static class BackRequest {
        private String targetNodeId;
        private String username;
        private Map<String, Object> variables;

        public String getTargetNodeId() { return targetNodeId; }
        public void setTargetNodeId(String targetNodeId) { this.targetNodeId = targetNodeId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    }

    /** 分办/委派/委派完成动作通用请求体。 */
    public static class TaskActionRequest {
        private String procInstId;
        private String username;
        private Map<String, Object> variables;

        public String getProcInstId() { return procInstId; }
        public void setProcInstId(String procInstId) { this.procInstId = procInstId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    }

    /** 转办请求。 */
    public static class TransferRequest {
        private String procInstId;
        private String targetUserId;

        public String getProcInstId() { return procInstId; }
        public void setProcInstId(String procInstId) { this.procInstId = procInstId; }
        public String getTargetUserId() { return targetUserId; }
        public void setTargetUserId(String targetUserId) { this.targetUserId = targetUserId; }
    }

    /** 终止流程请求。 */
    public static class TerminateRequest {
        private String taskId;
        private String reason;
        private String username;

        public String getTaskId() { return taskId; }
        public void setTaskId(String taskId) { this.taskId = taskId; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
    }

    /** 下一节点候选查询请求。 */
    public static class NextNodeRequest {
        private String procDefId;
        private String actDefId;
        private String procInstId;
        private String username;
        private Map<String, Object> variables;

        public String getProcDefId() { return procDefId; }
        public void setProcDefId(String procDefId) { this.procDefId = procDefId; }
        public String getActDefId() { return actDefId; }
        public void setActDefId(String actDefId) { this.actDefId = actDefId; }
        public String getProcInstId() { return procInstId; }
        public void setProcInstId(String procInstId) { this.procInstId = procInstId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    }

    /** 撤回任务请求。 */
    public static class RecallRequest {
        private List<String> taskIds;
        private String targetNodeId;
        private String comment;
        private String nextUser;
        private String username;

        public List<String> getTaskIds() { return taskIds; }
        public void setTaskIds(List<String> taskIds) { this.taskIds = taskIds; }
        public String getTargetNodeId() { return targetNodeId; }
        public void setTargetNodeId(String targetNodeId) { this.targetNodeId = targetNodeId; }
        public String getComment() { return comment; }
        public void setComment(String comment) { this.comment = comment; }
        public String getNextUser() { return nextUser; }
        public void setNextUser(String nextUser) { this.nextUser = nextUser; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
    }
}