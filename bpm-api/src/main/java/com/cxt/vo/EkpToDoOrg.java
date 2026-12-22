package com.cxt.vo;

import com.alibaba.fastjson2.annotation.JSONField;

public class EkpToDoOrg {
    /**
     * EKP系统组织架构唯一标识
     */
    @JSONField(name="Id")
    private String id;
    /**
     * EKP系统组织架构个人编号
     */
    @JSONField(name="PersonNo")
    private String personNo;
    /**
     * EKP系统组织架构部门编号
     */
    @JSONField(name="DeptNo")
    private String deptNo;
    /**
     * EKP系统组织架构岗位编号
     */
    @JSONField(name="PostNo")
    private String postNo;
    /**
     * EKP系统组织架构常用群组编号
     */
    @JSONField(name="GroupNo")
    private String groupNo;
    /**
     * EKP系统组织架构个人登录名
     */
    @JSONField(name="LoginName")
    private String loginName;
    /**
     * EKP系统组织架构关键字
     */
    @JSONField(name="Keyword")
    private String keyword;
    /**
     * 和LDAP集成时LDAP中DN值
     */
    @JSONField(name="LdapDN")
    private String ldapDN;
    
	public String getId() {
		return id;
	}
	public void setId(String id) {
		this.id = id;
	}
	public String getPersonNo() {
		return personNo;
	}
	public void setPersonNo(String personNo) {
		this.personNo = personNo;
	}
	public String getDeptNo() {
		return deptNo;
	}
	public void setDeptNo(String deptNo) {
		this.deptNo = deptNo;
	}
	public String getPostNo() {
		return postNo;
	}
	public void setPostNo(String postNo) {
		this.postNo = postNo;
	}
	public String getGroupNo() {
		return groupNo;
	}
	public void setGroupNo(String groupNo) {
		this.groupNo = groupNo;
	}
	public String getLoginName() {
		return loginName;
	}
	public void setLoginName(String loginName) {
		this.loginName = loginName;
	}
	public String getKeyword() {
		return keyword;
	}
	public void setKeyword(String keyword) {
		this.keyword = keyword;
	}
	public String getLdapDN() {
		return ldapDN;
	}
	public void setLdapDN(String ldapDN) {
		this.ldapDN = ldapDN;
	}
    
}
