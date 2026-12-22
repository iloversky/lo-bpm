package com.cxt.api.support;

import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.api.identity.BpmIdentityConstants;
import com.cxt.api.service.BpmIdentityConfigService;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.vo.BpmIdentityConfigVo;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * B-02 测试用内存配置服务。
 */
public class FakeBpmIdentityConfigService implements BpmIdentityConfigService {

    public final Map<String, BpmIdentityConfig> configs = new HashMap<String, BpmIdentityConfig>();

    public BpmIdentityConfig put(String systemCode, BpmIdentityConfig config) {
        config.setSystemCode(systemCode);
        if (config.getId() == null) {
            config.setId(UUID.randomUUID().toString());
        }
        if (config.getVersion() == null) {
            config.setVersion(1);
        }
        configs.put(systemCode, config);
        return config;
    }

    public BpmIdentityConfig simple(String systemCode) {
        BpmIdentityConfig c = new BpmIdentityConfig();
        c.setSystemCode(systemCode);
        c.setBaseUrl("http://localhost:18099");
        c.setAuthType(BpmIdentityConstants.AUTH_NONE);
        c.setConnectTimeoutMs(1000);
        c.setReadTimeoutMs(1000);
        c.setRetryCount(0);
        c.setCacheTtlSeconds(60);
        c.setCacheMaxSize(1000);
        c.setNegativeCacheSeconds(5);
        c.setFailureThreshold(3);
        c.setOpenDurationSeconds(30);
        c.setEmptyPolicy(BpmIdentityConstants.EMPTY_FAIL);
        c.setEnabled(1);
        c.setVersion(1);
        return put(systemCode, c);
    }

    @Override
    public BpmIdentityConfig resolveConfig(String systemCode) {
        BpmIdentityConfig config = configs.get(systemCode);
        if (config == null) {
            throw new com.cxt.api.identity.BpmIdentityException(
                    com.cxt.api.identity.BpmIdentityException.CODE_CONFIG_ERROR, "未配置身份接口：" + systemCode);
        }
        BpmIdentityConfig copy = new BpmIdentityConfig();
        copy.setId(config.getId());
        copy.setSystemCode(config.getSystemCode());
        copy.setBaseUrl(config.getBaseUrl());
        copy.setPathsJson(config.getPathsJson());
        copy.setAuthType(config.getAuthType());
        copy.setAuthUsername(config.getAuthUsername());
        copy.setAuthSecret(config.getAuthSecret());
        copy.setAccessKey(config.getAccessKey());
        copy.setConnectTimeoutMs(config.getConnectTimeoutMs());
        copy.setReadTimeoutMs(config.getReadTimeoutMs());
        copy.setRetryCount(config.getRetryCount());
        copy.setCacheTtlSeconds(config.getCacheTtlSeconds());
        copy.setCacheMaxSize(config.getCacheMaxSize());
        copy.setNegativeCacheSeconds(config.getNegativeCacheSeconds());
        copy.setFailureThreshold(config.getFailureThreshold());
        copy.setOpenDurationSeconds(config.getOpenDurationSeconds());
        copy.setEmptyPolicy(config.getEmptyPolicy());
        copy.setFallbackAdmin(config.getFallbackAdmin());
        copy.setEnabled(config.getEnabled());
        copy.setVersion(config.getVersion());
        return copy;
    }

    @Override
    public BpmIdentityConfigVo getMaskedConfig(String systemCode) {
        return null;
    }

    @Override
    public BpmIdentityConfigVo saveConfig(String systemCode, BpmIdentityConfigRequest request, String operator) {
        return null;
    }
}