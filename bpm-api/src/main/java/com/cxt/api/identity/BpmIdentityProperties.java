package com.cxt.api.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * B-02 默认外部身份接口配置（未按业务系统单独配置时使用）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
@ConfigurationProperties(prefix = "bpm.identity")
public class BpmIdentityProperties {

    private boolean enabled = false;
    private String baseUrl = "http://localhost:8099";
    private String authType = "NONE";
    private String authUsername;
    private String authSecret;
    private String accessKey;
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;
    private int retryCount = 1;
    private int cacheTtlSeconds = 60;
    private int cacheMaxSize = 10000;
    private int negativeCacheSeconds = 5;
    private int failureThreshold = 3;
    private int openDurationSeconds = 30;
    private String emptyPolicy = "FAIL";
    private String fallbackAdmin;
    private String secretKey = "lo-bpm-dev-secret";
    private String userQueryPath = "/identity/users/query";
    private String userGetPath = "/identity/users/{userId}";
    private String orgTreePath = "/identity/org/tree";
    private String orgUsersPath = "/identity/org/users";
    private String roleUsersPath = "/identity/roles/users";
    private String userLeadersPath = "/identity/users/leaders";
    private String orgLeadersPath = "/identity/org/leaders";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getAuthType() { return authType; }
    public void setAuthType(String authType) { this.authType = authType; }
    public String getAuthUsername() { return authUsername; }
    public void setAuthUsername(String authUsername) { this.authUsername = authUsername; }
    public String getAuthSecret() { return authSecret; }
    public void setAuthSecret(String authSecret) { this.authSecret = authSecret; }
    public String getAccessKey() { return accessKey; }
    public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public int getCacheTtlSeconds() { return cacheTtlSeconds; }
    public void setCacheTtlSeconds(int cacheTtlSeconds) { this.cacheTtlSeconds = cacheTtlSeconds; }
    public int getCacheMaxSize() { return cacheMaxSize; }
    public void setCacheMaxSize(int cacheMaxSize) { this.cacheMaxSize = cacheMaxSize; }
    public int getNegativeCacheSeconds() { return negativeCacheSeconds; }
    public void setNegativeCacheSeconds(int negativeCacheSeconds) { this.negativeCacheSeconds = negativeCacheSeconds; }
    public int getFailureThreshold() { return failureThreshold; }
    public void setFailureThreshold(int failureThreshold) { this.failureThreshold = failureThreshold; }
    public int getOpenDurationSeconds() { return openDurationSeconds; }
    public void setOpenDurationSeconds(int openDurationSeconds) { this.openDurationSeconds = openDurationSeconds; }
    public String getEmptyPolicy() { return emptyPolicy; }
    public void setEmptyPolicy(String emptyPolicy) { this.emptyPolicy = emptyPolicy; }
    public String getFallbackAdmin() { return fallbackAdmin; }
    public void setFallbackAdmin(String fallbackAdmin) { this.fallbackAdmin = fallbackAdmin; }
    public String getSecretKey() { return secretKey; }
    public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
    public String getUserQueryPath() { return userQueryPath; }
    public void setUserQueryPath(String userQueryPath) { this.userQueryPath = userQueryPath; }
    public String getUserGetPath() { return userGetPath; }
    public void setUserGetPath(String userGetPath) { this.userGetPath = userGetPath; }
    public String getOrgTreePath() { return orgTreePath; }
    public void setOrgTreePath(String orgTreePath) { this.orgTreePath = orgTreePath; }
    public String getOrgUsersPath() { return orgUsersPath; }
    public void setOrgUsersPath(String orgUsersPath) { this.orgUsersPath = orgUsersPath; }
    public String getRoleUsersPath() { return roleUsersPath; }
    public void setRoleUsersPath(String roleUsersPath) { this.roleUsersPath = roleUsersPath; }
    public String getUserLeadersPath() { return userLeadersPath; }
    public void setUserLeadersPath(String userLeadersPath) { this.userLeadersPath = userLeadersPath; }
    public String getOrgLeadersPath() { return orgLeadersPath; }
    public void setOrgLeadersPath(String orgLeadersPath) { this.orgLeadersPath = orgLeadersPath; }
}