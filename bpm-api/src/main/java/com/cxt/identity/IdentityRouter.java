package com.cxt.identity;

import com.cxt.vo.ParticipantVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 身份查询路由器：按能力把请求分发给 local / remote 实现。
 *
 * <p>节点配置(formKey)不含数据源信息，业务系统无需理解 BPM 的参与者 DSL；
 * 数据源选择完全由 identity.providers.* 决定，可逐个能力混合配置。
 */
@Component
public class IdentityRouter {

    public static final String CAP_LOOKUP_USER = "lookupUser";
    public static final String CAP_FIND_ROLE_USERS = "findRoleUsers";
    public static final String CAP_FIND_LEADER = "findLeader";
    public static final String CAP_FIND_ROLE_GROUP_USERS = "findRoleGroupUsers";
    public static final String CAP_FIND_NODE_APPROVER = "findNodeApprover";

    @Autowired
    private IdentityConfig config;

    @Autowired
    private LocalIdentityProvider local;

    @Autowired
    private RemoteIdentityProvider remote;

    private IdentityProvider pick(String capability) {
        String mode = config.modeFor(capability);
        if ("remote".equalsIgnoreCase(mode)) {
            return remote;
        }
        return local;
    }

    public ParticipantVo lookupUser(String username) {
        return pick(CAP_LOOKUP_USER).lookupUser(username);
    }

    public List<ParticipantVo> findRoleUsers(String roleCode, String procRoleSuffix) {
        return pick(CAP_FIND_ROLE_USERS).findRoleUsers(roleCode, procRoleSuffix);
    }

    public List<ParticipantVo> findLeader(String username, String level, boolean cascade) {
        return pick(CAP_FIND_LEADER).findLeader(username, level, cascade);
    }

    public List<ParticipantVo> findRoleGroupUsers(String groupCode) {
        return pick(CAP_FIND_ROLE_GROUP_USERS).findRoleGroupUsers(groupCode);
    }

    public List<ParticipantVo> findNodeApprover(String procInstId, String nodeId) {
        return pick(CAP_FIND_NODE_APPROVER).findNodeApprover(procInstId, nodeId);
    }
}
