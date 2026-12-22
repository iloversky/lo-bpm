package com.cxt.api.support;

import com.cxt.api.identity.BpmIdentityConstants;
import com.cxt.api.identity.BpmIdentityException;
import com.cxt.api.identity.BpmIdentityModels;
import com.cxt.api.identity.BpmIdentityProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B-02 测试用内存身份提供者，可统计调用次数并模拟失败。
 */
public class FakeBpmIdentityProvider implements BpmIdentityProvider {

    public final Map<String, BpmIdentityModels.User> users = new HashMap<String, BpmIdentityModels.User>();
    public final Map<String, List<BpmIdentityModels.User>> roleUsers = new HashMap<String, List<BpmIdentityModels.User>>();
    public final Map<String, List<BpmIdentityModels.User>> userLeaders = new HashMap<String, List<BpmIdentityModels.User>>();
    public final Map<String, List<BpmIdentityModels.User>> orgLeaders = new HashMap<String, List<BpmIdentityModels.User>>();
    public final List<BpmIdentityModels.OrgNode> orgTree = new ArrayList<BpmIdentityModels.OrgNode>();
    public final Map<String, Integer> calls = new LinkedHashMap<String, Integer>();

    public boolean failGetUser;
    public boolean failRoleUsers;

    private void count(String key) {
        Integer n = calls.get(key);
        calls.put(key, n == null ? 1 : n + 1);
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryUsers(String systemCode, BpmIdentityModels.UserQuery query) {
        count("queryUsers");
        List<BpmIdentityModels.User> all = new ArrayList<BpmIdentityModels.User>(users.values());
        return new BpmIdentityModels.PageResult<BpmIdentityModels.User>(all, 1, 20, (long) all.size());
    }

    @Override
    public BpmIdentityModels.User getUser(String systemCode, String userId) {
        count("getUser:" + userId);
        if (failGetUser) {
            throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR, "mock getUser failed");
        }
        return users.get(userId);
    }

    @Override
    public List<BpmIdentityModels.OrgNode> queryOrgTree(String systemCode, BpmIdentityModels.OrgUsersQuery query) {
        count("queryOrgTree");
        return orgTree;
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryOrgUsers(String systemCode, BpmIdentityModels.OrgUsersQuery query) {
        count("queryOrgUsers");
        List<BpmIdentityModels.User> all = new ArrayList<BpmIdentityModels.User>(users.values());
        return new BpmIdentityModels.PageResult<BpmIdentityModels.User>(all, 1, 100, (long) all.size());
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryRoleUsers(String systemCode, BpmIdentityModels.RoleUsersQuery query) {
        count("queryRoleUsers:" + query.roleCode);
        if (failRoleUsers) {
            throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR, "mock role query failed");
        }
        List<BpmIdentityModels.User> list = roleUsers.get(query.roleCode);
        if (list == null) {
            list = new ArrayList<BpmIdentityModels.User>();
        }
        return new BpmIdentityModels.PageResult<BpmIdentityModels.User>(new ArrayList<BpmIdentityModels.User>(list),
                query.pageNo == null ? 1 : query.pageNo, query.pageSize == null ? 100 : query.pageSize, (long) list.size());
    }

    @Override
    public List<BpmIdentityModels.User> queryUserLeaders(String systemCode, BpmIdentityModels.UserLeadersQuery query) {
        count("queryUserLeaders:" + query.userId + ":" + query.level);
        List<BpmIdentityModels.User> list = userLeaders.get(query.userId);
        return list == null ? new ArrayList<BpmIdentityModels.User>() : new ArrayList<BpmIdentityModels.User>(list);
    }

    @Override
    public List<BpmIdentityModels.User> queryOrgLeaders(String systemCode, BpmIdentityModels.OrgLeadersQuery query) {
        count("queryOrgLeaders:" + query.orgId + ":" + query.level);
        List<BpmIdentityModels.User> list = orgLeaders.get(query.orgId);
        return list == null ? new ArrayList<BpmIdentityModels.User>() : new ArrayList<BpmIdentityModels.User>(list);
    }

    public BpmIdentityModels.User addUser(String id) {
        BpmIdentityModels.User u = new BpmIdentityModels.User(id, id, id + "-name");
        users.put(id, u);
        return u;
    }

    public static BpmIdentityModels.User user(String id) {
        return new BpmIdentityModels.User(id, id, id + "-name");
    }
}