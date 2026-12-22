package com.cxt.vo;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * Token 元数据（脱敏，无明文/哈希）— B-01。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmTokenVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String systemCode;
    private String tokenType;
    private String tokenPrefix;
    private String scopes;
    private String status;
    private Date expiresAt;
    private String createdBy;
    private Date createdAt;
    private Date lastUsedAt;
    private Date revokedAt;
    private String rotatedFrom;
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

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getTokenPrefix() {
        return tokenPrefix;
    }

    public void setTokenPrefix(String tokenPrefix) {
        this.tokenPrefix = tokenPrefix;
    }

    public String getScopes() {
        return scopes;
    }

    public void setScopes(String scopes) {
        this.scopes = scopes;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Date getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Date expiresAt) {
        this.expiresAt = expiresAt;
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

    public Date getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(Date lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }

    public Date getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Date revokedAt) {
        this.revokedAt = revokedAt;
    }

    public String getRotatedFrom() {
        return rotatedFrom;
    }

    public void setRotatedFrom(String rotatedFrom) {
        this.rotatedFrom = rotatedFrom;
    }
}