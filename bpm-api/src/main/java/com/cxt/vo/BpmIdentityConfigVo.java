package com.cxt.vo;

import java.io.Serializable;
import java.util.Date;

/**
 * B-02 外部身份接口配置展示（凭据脱敏）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmIdentityConfigVo implements Serializable {
    private static final long serialVersionUID = 1L;
    private String id;
    private String systemCode;
    private String baseUrl;
    private String pathsJson;
    private String authType;
    private String authUsername;
    private String authSecretMasked;
    private String accessKey;
    private Integer connectTimeoutMs;
    private Integer readTimeoutMs;
    private Integer retryCount;
    private Integer cacheTtlSeconds;
    private Integer cacheMaxSize;
    private Integer negativeCacheSeconds;
    private Integer failureThreshold;
    private Integer openDurationSeconds;
    private String emptyPolicy;
    private String fallbackAdmin;
    private Integer enabled;
    private Integer version;
    private Date updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSystemCode() { return systemCode; }
    public void setSystemCode(String systemCode) { this.systemCode = systemCode; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getPathsJson() { return pathsJson; }
    public void setPathsJson(String pathsJson) { this.pathsJson = pathsJson; }
    public String getAuthType() { return authType; }
    public void setAuthType(String authType) { this.authType = authType; }
    public String getAuthUsername() { return authUsername; }
    public void setAuthUsername(String authUsername) { this.authUsername = authUsername; }
    public String getAuthSecretMasked() { return authSecretMasked; }
    public void setAuthSecretMasked(String authSecretMasked) { this.authSecretMasked = authSecretMasked; }
    public String getAccessKey() { return accessKey; }
    public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
    public Integer getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(Integer connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public Integer getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(Integer readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public Integer getCacheTtlSeconds() { return cacheTtlSeconds; }
    public void setCacheTtlSeconds(Integer cacheTtlSeconds) { this.cacheTtlSeconds = cacheTtlSeconds; }
    public Integer getCacheMaxSize() { return cacheMaxSize; }
    public void setCacheMaxSize(Integer cacheMaxSize) { this.cacheMaxSize = cacheMaxSize; }
    public Integer getNegativeCacheSeconds() { return negativeCacheSeconds; }
    public void setNegativeCacheSeconds(Integer negativeCacheSeconds) { this.negativeCacheSeconds = negativeCacheSeconds; }
    public Integer getFailureThreshold() { return failureThreshold; }
    public void setFailureThreshold(Integer failureThreshold) { this.failureThreshold = failureThreshold; }
    public Integer getOpenDurationSeconds() { return openDurationSeconds; }
    public void setOpenDurationSeconds(Integer openDurationSeconds) { this.openDurationSeconds = openDurationSeconds; }
    public String getEmptyPolicy() { return emptyPolicy; }
    public void setEmptyPolicy(String emptyPolicy) { this.emptyPolicy = emptyPolicy; }
    public String getFallbackAdmin() { return fallbackAdmin; }
    public void setFallbackAdmin(String fallbackAdmin) { this.fallbackAdmin = fallbackAdmin; }
    public Integer getEnabled() { return enabled; }
    public void setEnabled(Integer enabled) { this.enabled = enabled; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}