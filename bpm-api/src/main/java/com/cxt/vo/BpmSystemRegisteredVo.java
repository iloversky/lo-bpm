package com.cxt.vo;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 业务系统注册结果（含一次性 appSecret，仅本次返回）— B-01。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmSystemRegisteredVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String systemCode;
    private String systemName;
    private String processCategory;
    private String contact;
    private String status;
    private String appKey;
    /** 仅注册时返回一次，库中只存哈希 */
    private String appSecret;
    private String allowedScopes;
    private Integer tokenTtlMinutes;
    private String ipWhitelist;
    private Date createdAt;
    private List<String> categoryIds;
    private List<String> processKeys;

    public List<String> getCategoryIds() {
        return categoryIds;
    }

    public void setCategoryIds(List<String> categoryIds) {
        this.categoryIds = categoryIds;
    }

    public List<String> getProcessKeys() {
        return processKeys;
    }

    public void setProcessKeys(List<String> processKeys) {
        this.processKeys = processKeys;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSystemCode() {
        return systemCode;
    }

    public void setSystemCode(String systemCode) {
        this.systemCode = systemCode;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public String getProcessCategory() {
        return processCategory;
    }

    public void setProcessCategory(String processCategory) {
        this.processCategory = processCategory;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public void setAppSecret(String appSecret) {
        this.appSecret = appSecret;
    }

    public String getAllowedScopes() {
        return allowedScopes;
    }

    public void setAllowedScopes(String allowedScopes) {
        this.allowedScopes = allowedScopes;
    }

    public Integer getTokenTtlMinutes() {
        return tokenTtlMinutes;
    }

    public void setTokenTtlMinutes(Integer tokenTtlMinutes) {
        this.tokenTtlMinutes = tokenTtlMinutes;
    }

    public String getIpWhitelist() {
        return ipWhitelist;
    }

    public void setIpWhitelist(String ipWhitelist) {
        this.ipWhitelist = ipWhitelist;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }
}