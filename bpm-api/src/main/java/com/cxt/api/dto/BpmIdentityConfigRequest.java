package com.cxt.api.dto;

/**
 * B-02 外部身份接口配置请求。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmIdentityConfigRequest {
    public String baseUrl;
    public String pathsJson;
    public String authType;
    public String authUsername;
    public String authSecret;
    public String accessKey;
    public Integer connectTimeoutMs;
    public Integer readTimeoutMs;
    public Integer retryCount;
    public Integer cacheTtlSeconds;
    public Integer cacheMaxSize;
    public Integer negativeCacheSeconds;
    public Integer failureThreshold;
    public Integer openDurationSeconds;
    public String emptyPolicy;
    public String fallbackAdmin;
    public Boolean enabled;
    public Integer version;
}