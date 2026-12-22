package com.cxt.api.support;

import com.cxt.api.mapper.BpmIdentityMapper;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.entity.BpmIdentityResolveLog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * B-02 测试用内存 Mapper。
 */
public class InMemoryBpmIdentityMapper implements BpmIdentityMapper {

    public final Map<String, BpmIdentityConfig> configs = new HashMap<String, BpmIdentityConfig>();
    public final List<BpmIdentityResolveLog> logs = new ArrayList<BpmIdentityResolveLog>();

    @Override
    public BpmIdentityConfig selectConfigBySystem(String systemCode) {
        BpmIdentityConfig c = configs.get(systemCode);
        if (c == null) {
            return null;
        }
        return copy(c);
    }

    @Override
    public int insertConfig(BpmIdentityConfig config) {
        if (configs.containsKey(config.getSystemCode())) {
            return 0;
        }
        configs.put(config.getSystemCode(), copy(config));
        return 1;
    }

    @Override
    public int updateConfig(BpmIdentityConfig config) {
        BpmIdentityConfig existing = configs.get(config.getSystemCode());
        if (existing == null) {
            return 0;
        }
        int expectedPrevious = config.getVersion() == null ? 0 : config.getVersion() - 1;
        if (existing.getVersion() == null || existing.getVersion() != expectedPrevious) {
            return 0;
        }
        configs.put(config.getSystemCode(), copy(config));
        return 1;
    }

    @Override
    public int insertResolveLog(BpmIdentityResolveLog log) {
        logs.add(log);
        return 1;
    }

    private static <T> T copy(T source) {
        if (source instanceof BpmIdentityConfig) {
            BpmIdentityConfig s = (BpmIdentityConfig) source;
            BpmIdentityConfig t = new BpmIdentityConfig();
            t.setId(s.getId());
            t.setSystemCode(s.getSystemCode());
            t.setBaseUrl(s.getBaseUrl());
            t.setPathsJson(s.getPathsJson());
            t.setAuthType(s.getAuthType());
            t.setAuthUsername(s.getAuthUsername());
            t.setAuthSecret(s.getAuthSecret());
            t.setAccessKey(s.getAccessKey());
            t.setConnectTimeoutMs(s.getConnectTimeoutMs());
            t.setReadTimeoutMs(s.getReadTimeoutMs());
            t.setRetryCount(s.getRetryCount());
            t.setCacheTtlSeconds(s.getCacheTtlSeconds());
            t.setCacheMaxSize(s.getCacheMaxSize());
            t.setNegativeCacheSeconds(s.getNegativeCacheSeconds());
            t.setFailureThreshold(s.getFailureThreshold());
            t.setOpenDurationSeconds(s.getOpenDurationSeconds());
            t.setEmptyPolicy(s.getEmptyPolicy());
            t.setFallbackAdmin(s.getFallbackAdmin());
            t.setEnabled(s.getEnabled());
            t.setVersion(s.getVersion());
            t.setCreatedBy(s.getCreatedBy());
            t.setCreatedAt(s.getCreatedAt());
            t.setUpdatedBy(s.getUpdatedBy());
            t.setUpdatedAt(s.getUpdatedAt());
            return (T) t;
        }
        return source;
    }
}