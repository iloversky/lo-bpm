package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 参与者解析审计日志（B-02）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmIdentityResolveLog implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String systemCode;
    private String expression;
    private String resolveType;
    private Integer success;
    private Integer degraded;
    private Integer cacheHit;
    private Integer resultCount;
    private Long durationMs;
    private String emptyPolicy;
    private String errorMessage;
    private Date createdAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSystemCode() { return systemCode; }
    public void setSystemCode(String systemCode) { this.systemCode = systemCode; }
    public String getExpression() { return expression; }
    public void setExpression(String expression) { this.expression = expression; }
    public String getResolveType() { return resolveType; }
    public void setResolveType(String resolveType) { this.resolveType = resolveType; }
    public Integer getSuccess() { return success; }
    public void setSuccess(Integer success) { this.success = success; }
    public Integer getDegraded() { return degraded; }
    public void setDegraded(Integer degraded) { this.degraded = degraded; }
    public Integer getCacheHit() { return cacheHit; }
    public void setCacheHit(Integer cacheHit) { this.cacheHit = cacheHit; }
    public Integer getResultCount() { return resultCount; }
    public void setResultCount(Integer resultCount) { this.resultCount = resultCount; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public String getEmptyPolicy() { return emptyPolicy; }
    public void setEmptyPolicy(String emptyPolicy) { this.emptyPolicy = emptyPolicy; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
}