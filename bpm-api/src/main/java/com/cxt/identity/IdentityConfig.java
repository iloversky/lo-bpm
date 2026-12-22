package com.cxt.identity;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 身份服务配置。
 *
 * <p>identity.providers.* 按能力指定数据源：local / remote。
 * 未配置的能力默认走 local，保证独立部署可运行。
 */
@Component
@ConfigurationProperties(prefix = "identity")
public class IdentityConfig {

    /** 能力 -> 数据源(local/remote)，键为能力名，见 IdentityProvider */
    private Map<String, String> providers = new HashMap<>();

    /** 远程接口基础地址 */
    private String url = "";

    /** 远程鉴权串（占位，业务系统对接时替换） */
    private String authorizeData = "";

    private int connTimeout = 3000;

    private int readTimeout = 5000;

    /** true 时远程调用返回空结果，不真正发请求，便于本地联调 */
    private boolean mock = true;

    public String modeFor(String capability) {
        String mode = providers.get(capability);
        return mode == null || mode.trim().isEmpty() ? "local" : mode.trim().toLowerCase();
    }

    public Map<String, String> getProviders() {
        return providers;
    }

    public void setProviders(Map<String, String> providers) {
        this.providers = providers;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getAuthorizeData() {
        return authorizeData;
    }

    public void setAuthorizeData(String authorizeData) {
        this.authorizeData = authorizeData;
    }

    public int getConnTimeout() {
        return connTimeout;
    }

    public void setConnTimeout(int connTimeout) {
        this.connTimeout = connTimeout;
    }

    public int getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(int readTimeout) {
        this.readTimeout = readTimeout;
    }

    public boolean isMock() {
        return mock;
    }

    public void setMock(boolean mock) {
        this.mock = mock;
    }
}
