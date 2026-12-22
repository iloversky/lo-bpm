package com.cxt.api.identity;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * B-02 外部身份接口的统一数据模型。
 *
 * <p>所有模型仅承载接口传输数据，不落 BPM 人员主数据表。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmIdentityModels {

    private BpmIdentityModels() {
    }

    /** 外部人员。 */
    public static class User implements Serializable {
        private static final long serialVersionUID = 1L;
        public String userId;
        public String userName;
        public String displayName;
        public String deptId;
        public String deptName;
        public String email;
        public String mobile;
        public String title;
        public Boolean active;

        public User() {
        }

        public User(String userId, String userName, String displayName) {
            this.userId = userId;
            this.userName = userName;
            this.displayName = displayName;
        }

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }
        public String getUserName() { return userName; }
        public void setUserName(String userName) { this.userName = userName; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public String getDeptId() { return deptId; }
        public void setDeptId(String deptId) { this.deptId = deptId; }
        public String getDeptName() { return deptName; }
        public void setDeptName(String deptName) { this.deptName = deptName; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getMobile() { return mobile; }
        public void setMobile(String mobile) { this.mobile = mobile; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active = active; }
    }

    /** 组织节点。 */
    public static class OrgNode implements Serializable {
        private static final long serialVersionUID = 1L;
        public String orgId;
        public String orgCode;
        public String orgName;
        public String parentId;
        public Integer level;
        public List<OrgNode> children = new ArrayList<OrgNode>();

        public OrgNode() {
        }

        public OrgNode(String orgId, String orgCode, String orgName, String parentId) {
            this.orgId = orgId;
            this.orgCode = orgCode;
            this.orgName = orgName;
            this.parentId = parentId;
        }
    }

    /** 人员查询请求。 */
    public static class UserQuery implements Serializable {
        private static final long serialVersionUID = 1L;
        public String keyword;
        public String userName;
        public String userId;
        public String orgId;
        public Integer pageNo = 1;
        public Integer pageSize = 20;
    }

    public static class OrgUsersQuery implements Serializable {
        private static final long serialVersionUID = 1L;
        public String orgId;
        public Boolean includeChildren = Boolean.TRUE;
        public Integer pageNo = 1;
        public Integer pageSize = 100;
    }

    public static class RoleUsersQuery implements Serializable {
        private static final long serialVersionUID = 1L;
        public String roleCode;
        public Integer pageNo = 1;
        public Integer pageSize = 100;
    }

    public static class UserLeadersQuery implements Serializable {
        private static final long serialVersionUID = 1L;
        public String userId;
        public Integer level = 1;
    }

    public static class OrgLeadersQuery implements Serializable {
        private static final long serialVersionUID = 1L;
        public String orgId;
        public Integer level = 1;
    }

    /** 统一分页结果。 */
    public static class PageResult<T> implements Serializable {
        private static final long serialVersionUID = 1L;
        public List<T> records = new ArrayList<T>();
        public Integer pageNo;
        public Integer pageSize;
        public Long total;

        public PageResult() {
        }

        public PageResult(List<T> records, Integer pageNo, Integer pageSize, Long total) {
            this.records = records == null ? new ArrayList<T>() : records;
            this.pageNo = pageNo;
            this.pageSize = pageSize;
            this.total = total;
        }
    }
}