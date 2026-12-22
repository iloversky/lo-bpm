package com.cxt.api.dto;

import java.io.Serializable;
import java.util.List;

/**
 * 业务系统注册请求（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmSystemRegisterRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String systemCode;
    private String systemName;
    private String processCategory;
    private String contact;
    private String allowedScopes;
    private Integer tokenTtlMinutes;
    private String ipWhitelist;
    /** Q-19：系统状态 ENABLED / DISABLED（更新接口使用）。 */
    private String status;
    /** 授权引擎系统别 id 列表（来自 act_system）。 */
    private List<String> categoryIds;
    /** 授权流程模板 processKey 列表（来自真实部署/模型表）。 */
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSystemCode() {
        return systemCode;
    }

    public void setSystemCode(String systemCode) {
        this.systemCode = systemCode;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public String getProcessCategory() {
        return processCategory;
    }

    public void setProcessCategory(String processCategory) {
        this.processCategory = processCategory;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getAllowedScopes() {
        return allowedScopes;
    }

    public void setAllowedScopes(String allowedScopes) {
        this.allowedScopes = allowedScopes;
    }

    public Integer getTokenTtlMinutes() {
        return tokenTtlMinutes;
    }

    public void setTokenTtlMinutes(Integer tokenTtlMinutes) {
        this.tokenTtlMinutes = tokenTtlMinutes;
    }

    public String getIpWhitelist() {
        return ipWhitelist;
    }

    public void setIpWhitelist(String ipWhitelist) {
        this.ipWhitelist = ipWhitelist;
    }
}