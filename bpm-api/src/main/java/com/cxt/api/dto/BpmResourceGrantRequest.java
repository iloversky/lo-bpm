package com.cxt.api.dto;

import java.io.Serializable;
import java.util.List;

/**
 * 业务系统 / Token 资源授权请求。
 *
 * @author WorkBuddy
 * @date 2026-12-22
 */
public class BpmResourceGrantRequest implements Serializable {

    private static final long serialVersionUID = 1L;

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
}