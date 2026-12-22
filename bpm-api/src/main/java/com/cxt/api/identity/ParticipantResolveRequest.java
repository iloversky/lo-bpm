package com.cxt.api.identity;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * B-02 参与者解析请求。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class ParticipantResolveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 表达式：user:id / role:code / deptLeader:userId / orgLeader:orgId / initiatorLeader / ${var} / custom:name:param */
    public String expression;
    /** 流程变量，用于 ${...} 表达式取值。 */
    public Map<String, Object> variables = new HashMap<String, Object>();
    /** 发起人账号，用于 initiatorLeader 与 ${initiator}。 */
    public String initiator;
    /** 节点级空审批人策略覆盖，可空。 */
    public String emptyPolicy;
    /** 节点级管理员兜底账号覆盖，可空。 */
    public String fallbackAdmin;

    public ParticipantResolveRequest() {
    }

    public ParticipantResolveRequest(String expression, String initiator, Map<String, Object> variables) {
        this.expression = expression;
        this.initiator = initiator;
        this.variables = variables == null ? new HashMap<String, Object>() : variables;
    }
}