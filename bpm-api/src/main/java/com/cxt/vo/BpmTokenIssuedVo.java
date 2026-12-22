package com.cxt.vo;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * Token 签发/轮换结果（含一次性明文 token）— B-01。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmTokenIssuedVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String tokenId;
    private String systemCode;
    private String tokenType;
    /** 仅签发/轮换时返回一次，库中只存哈希 */
    private String token;
    private String tokenPrefix;
    private String scopes;
    private String status;
    private Date expiresAt;
    private Date createdAt;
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

    public String getTokenId() {
        return tokenId;
    }

    public void setTokenId(String tokenId) {
        this.tokenId = tokenId;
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

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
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

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public String getRotatedFrom() {
        return rotatedFrom;
    }

    public void setRotatedFrom(String rotatedFrom) {
        this.rotatedFrom = rotatedFrom;
    }
}