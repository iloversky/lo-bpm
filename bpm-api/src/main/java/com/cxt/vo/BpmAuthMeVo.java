package com.cxt.vo;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 当前 Token 主体信息（GET /api/v1/auth/me）— B-01。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthMeVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String systemCode;
    private String tokenId;
    private String tokenType;
    private String authType;
    private List<String> scopes = new ArrayList<String>();
    private Date expiresAt;

    public String getSystemCode() {
        return systemCode;
    }

    public void setSystemCode(String systemCode) {
        this.systemCode = systemCode;
    }

    public String getTokenId() {
        return tokenId;
    }

    public void setTokenId(String tokenId) {
        this.tokenId = tokenId;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
    }

    public List<String> getScopes() {
        return scopes;
    }

    public void setScopes(List<String> scopes) {
        this.scopes = scopes == null ? new ArrayList<String>() : scopes;
    }

    public Date getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Date expiresAt) {
        this.expiresAt = expiresAt;
    }
}