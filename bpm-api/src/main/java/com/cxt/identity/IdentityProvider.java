package com.cxt.identity;

import com.cxt.vo.ParticipantVo;

import java.util.List;

/**
 * 身份查询能力接口。
 *
 * <p>按能力拆分，每个能力可独立配置为 local / remote 实现，
 * 避免"全局一个开关"导致无法混合（例如组织走远程、角色走本地）。
 *
 * <p>能力清单与配置键（identity.providers.*）对应：
 * <ul>
 *     <li>lookupUser - 按账号查人</li>
 *     <li>findRoleUsers - 按角色查人</li>
 *     <li>findLeader - 按组织层级查领导</li>
 *     <li>findRoleGroupUsers - 按角色组查人</li>
 *     <li>findNodeApprover - 取指定节点的已审批人</li>
 * </ul>
 */
public interface IdentityProvider {

    /** 按账号查人；查不到返回 null */
    ParticipantVo lookupUser(String username);

    /** 按角色编码查人（保留角色后缀参数，本地实现可忽略） */
    List<ParticipantVo> findRoleUsers(String roleCode, String procRoleSuffix);

    /** 按组织层级查领导：level=层级权重，cascade=是否级联向上 */
    List<ParticipantVo> findLeader(String username, String level, boolean cascade);

    /** 按角色组查人 */
    List<ParticipantVo> findRoleGroupUsers(String groupCode);

    /** 取流程实例指定节点的已审批人 */
    List<ParticipantVo> findNodeApprover(String procInstId, String nodeId);
}
