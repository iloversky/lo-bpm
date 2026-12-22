package com.cxt.api.dto;

import java.io.Serializable;

/**
 * 引擎系统别维护请求。
 */
public class BpmSystemCategoryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sysName;
    private String sysCode;
    /** 启用/停用：1/0 或 ENABLED/DISABLED */
    private String status;

    public String getSysName() {
        return sysName;
    }

    public void setSysName(String sysName) {
        this.sysName = sysName;
    }

    public String getSysCode() {
        return sysCode;
    }

    public void setSysCode(String sysCode) {
        this.sysCode = sysCode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}