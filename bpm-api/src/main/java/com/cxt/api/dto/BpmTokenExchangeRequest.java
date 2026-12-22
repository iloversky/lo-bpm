package com.cxt.api.dto;

import java.io.Serializable;

/**
 * 业务系统用 appKey + appSecret 换取 Access Token 的请求（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmTokenExchangeRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 接入账号 appKey；兼容字段 account */
    private String appKey;
    private String account;
    private String appSecret;

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public void setAppSecret(String appSecret) {
        this.appSecret = appSecret;
    }
}