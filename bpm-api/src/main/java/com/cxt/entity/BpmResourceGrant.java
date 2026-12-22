package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 业务系统 / Token 资源级授权记录。
 *
 * <p>subjectType=SYSTEM 时 subjectId 为业务系统编码；subjectType=TOKEN 时 subjectId 为 Token id。
 * grantType=CATEGORY 时 grantValue 为 act_system.id；grantType=PROCESS 时 grantValue 为流程 processKey。</p>
 */
public class BpmResourceGrant implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String subjectType;
    private String subjectId;
    private String grantType;
    private String grantValue;
    private String createdBy;
    private Date createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSubjectType() {
        return subjectType;
    }

    public void setSubjectType(String subjectType) {
        this.subjectType = subjectType;
    }

    public String getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(String subjectId) {
        this.subjectId = subjectId;
    }

    public String getGrantType() {
        return grantType;
    }

    public void setGrantType(String grantType) {
        this.grantType = grantType;
    }

    public String getGrantValue() {
        return grantValue;
    }

    public void setGrantValue(String grantValue) {
        this.grantValue = grantValue;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }
}