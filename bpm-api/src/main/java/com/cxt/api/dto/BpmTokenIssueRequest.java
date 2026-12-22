package com.cxt.api.dto;

import java.io.Serializable;
import java.util.List;

/**
 * 管理端签发 Token 请求（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmTokenIssueRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** ACCESS（短期）或 STATIC（静态 Token），默认 STATIC */
    private String tokenType;

    /** 权限范围（逗号分隔），为空时继承业务系统 allowedScopes */
    private String scopes;

    /** 有效期（分钟），为空时 ACCESS 用业务系统配置、STATIC 默认永久；<=0 视为永久 */
    private Integer ttlMinutes;

    /** 可选：Token 收窄授权系统别 id 列表；两个列表均为 null 表示继承业务系统授权 */
    private List<String> categoryIds;
    /** 可选：Token 收窄授权流程 processKey 列表 */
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

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getScopes() {
        return scopes;
    }

    public void setScopes(String scopes) {
        this.scopes = scopes;
    }

    public Integer getTtlMinutes() {
        return ttlMinutes;
    }

    public void setTtlMinutes(Integer ttlMinutes) {
        this.ttlMinutes = ttlMinutes;
    }
}