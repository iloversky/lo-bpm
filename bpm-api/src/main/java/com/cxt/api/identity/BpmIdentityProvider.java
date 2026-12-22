package com.cxt.api.identity;

import java.util.List;

/**
 * B-02 外部身份查询 SPI。
 *
 * <p>BPM 只定义契约并通过本 SPI 调用外部身份系统，不保存人员 / 组织 / 角色主数据。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmIdentityProvider {

    BpmIdentityModels.PageResult<BpmIdentityModels.User> queryUsers(String systemCode, BpmIdentityModels.UserQuery query);

    BpmIdentityModels.User getUser(String systemCode, String userId);

    List<BpmIdentityModels.OrgNode> queryOrgTree(String systemCode, BpmIdentityModels.OrgUsersQuery ignored);

    BpmIdentityModels.PageResult<BpmIdentityModels.User> queryOrgUsers(String systemCode, BpmIdentityModels.OrgUsersQuery query);

    BpmIdentityModels.PageResult<BpmIdentityModels.User> queryRoleUsers(String systemCode, BpmIdentityModels.RoleUsersQuery query);

    List<BpmIdentityModels.User> queryUserLeaders(String systemCode, BpmIdentityModels.UserLeadersQuery query);

    List<BpmIdentityModels.User> queryOrgLeaders(String systemCode, BpmIdentityModels.OrgLeadersQuery query);
}