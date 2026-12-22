package com.cxt.vo;

import java.io.Serializable;
import java.util.Date;

/**
 * 业务系统换取 Access Token 响应（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthTokenVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String tokenType;
    private String accessToken;
    private String tokenId;
    private String systemCode;
    private Integer expiresIn;
    private Date expiresAt;
    private String scopes;

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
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

    public Integer getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(Integer expiresIn) {
        this.expiresIn = expiresIn;
    }

    public Date getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Date expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getScopes() {
        return scopes;
    }

    public void setScopes(String scopes) {
        this.scopes = scopes;
    }
}