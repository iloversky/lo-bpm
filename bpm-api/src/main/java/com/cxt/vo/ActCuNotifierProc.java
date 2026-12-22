package com.cxt.vo;

import java.util.Date;

public class ActCuNotifierProc {

    private String id;

    private String procDefId;

    private String procDefName;

    private String notifyType;

    private String notifyMethod;

    private String notifyTitle;

    private String notifyTemplate;

    private String notifyObject;

    private String notifyExpression;

    private String notifyBean;

    private int timeout;

    private String disabled;

    private Date createTime;

    private String createUser;
    
    private String users;
    
    private String roles;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProcDefId() {
        return procDefId;
    }

    public void setProcDefId(String procDefId) {
        this.procDefId = procDefId;
    }

    public String getProcDefName() {
        return procDefName;
    }

    public void setProcDefName(String procDefName) {
        this.procDefName = procDefName;
    }

    public String getNotifyType() {
        return notifyType;
    }

    public void setNotifyType(String notifyType) {
        this.notifyType = notifyType;
    }

    public String getNotifyMethod() {
        return notifyMethod;
    }

    public void setNotifyMethod(String notifyMethod) {
        this.notifyMethod = notifyMethod;
    }

    public String getNotifyTitle() {
        return notifyTitle;
    }

    public void setNotifyTitle(String notifyTitle) {
        this.notifyTitle = notifyTitle;
    }

    public String getNotifyTemplate() {
        return notifyTemplate;
    }

    public void setNotifyTemplate(String notifyTemplate) {
        this.notifyTemplate = notifyTemplate;
    }

    public String getNotifyObject() {
        return notifyObject;
    }

    public void setNotifyObject(String notifyObject) {
        this.notifyObject = notifyObject;
    }

    public String getNotifyExpression() {
        return notifyExpression;
    }

    public void setNotifyExpression(String notifyExpression) {
        this.notifyExpression = notifyExpression;
    }

    public String getNotifyBean() {
        return notifyBean;
    }

    public void setNotifyBean(String notifyBean) {
        this.notifyBean = notifyBean;
    }

    public int getTimeout() {
        return timeout;
    }

    public void setTimeout(int timeout) {
        this.timeout = timeout;
    }

    public String getDisabled() {
        return disabled;
    }

    public void setDisabled(String disabled) {
        this.disabled = disabled;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public String getCreateUser() {
        return createUser;
    }

    public void setCreateUser(String createUser) {
        this.createUser = createUser;
    }

	public String getUsers() {
		return users;
	}

	public void setUsers(String users) {
		this.users = users;
	}

	public String getRoles() {
		return roles;
	}

	public void setRoles(String roles) {
		this.roles = roles;
	}
    
    
}
