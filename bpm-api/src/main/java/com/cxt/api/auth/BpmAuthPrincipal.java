package com.cxt.api.auth;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 鉴权通过后的请求主体（B-01），用于租户上下文与审计。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthPrincipal implements Serializable {

    private static final long serialVersionUID = 1L;

    private String systemCode;
    private String tokenId;
    private String tokenType;
    private String authType;
    private Set<String> scopes = new LinkedHashSet<String>();
    private java.util.Date expiresAt;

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

    public Set<String> getScopes() {
        return Collections.unmodifiableSet(scopes);
    }

    public void setScopes(Set<String> scopes) {
        this.scopes = scopes == null ? new LinkedHashSet<String>() : new LinkedHashSet<String>(scopes);
    }

    public java.util.Date getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(java.util.Date expiresAt) {
        this.expiresAt = expiresAt;
    }

    /**
     * 判断是否拥有指定权限范围；持有 * 视为全量权限。
     *
     * @param scope 权限标识
     * @return 是否允许
     */
    public boolean hasScope(String scope) {
        if (scope == null || scope.trim().isEmpty()) {
            return true;
        }
        return scopes.contains("*") || scopes.contains(scope.trim());
    }
}