package com.cxt.api.service.impl;

import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.api.identity.BpmIdentityConstants;
import com.cxt.api.identity.BpmIdentityException;
import com.cxt.api.identity.BpmIdentityProperties;
import com.cxt.api.identity.BpmSecretCipher;
import com.cxt.api.mapper.BpmIdentityMapper;
import com.cxt.api.service.BpmIdentityConfigService;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.vo.BpmIdentityConfigVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.UUID;

/**
 * B-02 外部身份接口配置服务实现。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Service
public class BpmIdentityConfigServiceImpl implements BpmIdentityConfigService {

    @Autowired
    private BpmIdentityMapper mapper;

    @Autowired
    private BpmIdentityProperties properties;

    private BpmSecretCipher cipher;

    @Value("${bpm.secret.key:${BPM_SECRET_KEY:lo-bpm-dev-secret}}")
    private String secretKey = "lo-bpm-dev-secret";

    protected BpmSecretCipher cipher() {
        if (cipher == null) {
            String key = properties != null && properties.getSecretKey() != null ? properties.getSecretKey() : secretKey;
            cipher = new BpmSecretCipher(key);
        }
        return cipher;
    }

    @Override
    public BpmIdentityConfig resolveConfig(String systemCode) {
        if (systemCode == null || systemCode.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "systemCode 不能为空");
        }
        String code = systemCode.trim();
        BpmIdentityConfig config = mapper.selectConfigBySystem(code);
        if (config == null) {
            config = fromProperties(code);
        }
        if (!config.isEnabledValue()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_DISABLED, "业务系统未启用外部身份接口");
        }
        if (config.getBaseUrl() == null || config.getBaseUrl().trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "外部身份接口 baseUrl 未配置");
        }
        normalize(config);
        BpmIdentityConfig runtime = copy(config);
        runtime.setAuthSecret(cipher().decrypt(config.getAuthSecret()));
        return runtime;
    }

    @Override
    public BpmIdentityConfigVo getMaskedConfig(String systemCode) {
        BpmIdentityConfig config = mapper.selectConfigBySystem(systemCode);
        if (config == null) {
            return null;
        }
        return toVo(config);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BpmIdentityConfigVo saveConfig(String systemCode, BpmIdentityConfigRequest request, String operator) {
        if (systemCode == null || !systemCode.matches("^[A-Za-z0-9][A-Za-z0-9_-]{1,31}$")) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "systemCode 格式非法");
        }
        if (request == null || request.baseUrl == null || request.baseUrl.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "baseUrl 不能为空");
        }
        String authType = request.authType == null ? BpmIdentityConstants.AUTH_NONE : request.authType.trim().toUpperCase();
        if (!(BpmIdentityConstants.AUTH_NONE.equals(authType) || BpmIdentityConstants.AUTH_BASIC.equals(authType)
                || BpmIdentityConstants.AUTH_BEARER.equals(authType) || BpmIdentityConstants.AUTH_AK_SK.equals(authType)
                || BpmIdentityConstants.AUTH_HMAC.equals(authType))) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "不支持的认证方式：" + authType);
        }
        Date now = new Date();
        BpmIdentityConfig existing = mapper.selectConfigBySystem(systemCode);
        BpmIdentityConfig config;
        if (existing == null) {
            config = fromProperties(systemCode);
            config.setId(UUID.randomUUID().toString());
            config.setCreatedBy(operator);
            config.setCreatedAt(now);
            config.setVersion(1);
            applyRequest(config, request, authType);
            String plainSecret = request.authSecret != null && !request.authSecret.isEmpty()
                    ? request.authSecret : properties.getAuthSecret();
            config.setAuthSecret(plainSecret == null || plainSecret.isEmpty() ? null : cipher().encrypt(plainSecret));
            config.setUpdatedBy(operator);
            config.setUpdatedAt(now);
            normalize(config);
            if (mapper.insertConfig(config) != 1) {
                throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "保存身份接口配置失败");
            }
        } else {
            if (request.version != null && !request.version.equals(existing.getVersion())) {
                throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "配置已被他人修改，请刷新后重试");
            }
            config = copy(existing);
            applyRequest(config, request, authType);
            if (request.authSecret != null && !request.authSecret.isEmpty()) {
                config.setAuthSecret(cipher().encrypt(request.authSecret));
            }
            config.setVersion(existing.getVersion() == null ? 2 : existing.getVersion() + 1);
            config.setUpdatedBy(operator);
            config.setUpdatedAt(now);
            normalize(config);
            if (mapper.updateConfig(config) != 1) {
                throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "配置已被他人修改，请刷新后重试");
            }
        }
        return toVo(config);
    }

    private void applyRequest(BpmIdentityConfig config, BpmIdentityConfigRequest request, String authType) {
        config.setBaseUrl(trimTrailingSlash(request.baseUrl));
        if (request.pathsJson != null) {
            config.setPathsJson(request.pathsJson);
        }
        config.setAuthType(authType);
        if (request.authUsername != null) {
            config.setAuthUsername(request.authUsername);
        }
        if (request.accessKey != null) {
            config.setAccessKey(request.accessKey);
        }
        if (request.connectTimeoutMs != null) {
            config.setConnectTimeoutMs(request.connectTimeoutMs);
        }
        if (request.readTimeoutMs != null) {
            config.setReadTimeoutMs(request.readTimeoutMs);
        }
        if (request.retryCount != null) {
            config.setRetryCount(request.retryCount);
        }
        if (request.cacheTtlSeconds != null) {
            config.setCacheTtlSeconds(request.cacheTtlSeconds);
        }
        if (request.cacheMaxSize != null) {
            config.setCacheMaxSize(request.cacheMaxSize);
        }
        if (request.negativeCacheSeconds != null) {
            config.setNegativeCacheSeconds(request.negativeCacheSeconds);
        }
        if (request.failureThreshold != null) {
            config.setFailureThreshold(request.failureThreshold);
        }
        if (request.openDurationSeconds != null) {
            config.setOpenDurationSeconds(request.openDurationSeconds);
        }
        if (request.emptyPolicy != null) {
            config.setEmptyPolicy(request.emptyPolicy);
        }
        if (request.fallbackAdmin != null) {
            config.setFallbackAdmin(request.fallbackAdmin);
        }
        if (request.enabled != null) {
            config.setEnabled(request.enabled ? 1 : 0);
        }
    }

    private BpmIdentityConfig fromProperties(String systemCode) {
        BpmIdentityConfig config = new BpmIdentityConfig();
        config.setSystemCode(systemCode);
        config.setBaseUrl(trimTrailingSlash(properties.getBaseUrl()));
        config.setAuthType(properties.getAuthType());
        config.setAuthUsername(properties.getAuthUsername());
        config.setAuthSecret(properties.getAuthSecret());
        config.setAccessKey(properties.getAccessKey());
        config.setConnectTimeoutMs(properties.getConnectTimeoutMs());
        config.setReadTimeoutMs(properties.getReadTimeoutMs());
        config.setRetryCount(properties.getRetryCount());
        config.setCacheTtlSeconds(properties.getCacheTtlSeconds());
        config.setCacheMaxSize(properties.getCacheMaxSize());
        config.setNegativeCacheSeconds(properties.getNegativeCacheSeconds());
        config.setFailureThreshold(properties.getFailureThreshold());
        config.setOpenDurationSeconds(properties.getOpenDurationSeconds());
        config.setEmptyPolicy(properties.getEmptyPolicy());
        config.setFallbackAdmin(properties.getFallbackAdmin());
        config.setEnabled(properties.isEnabled() ? 1 : 0);
        config.setVersion(0);
        normalize(config);
        return config;
    }

    private void normalize(BpmIdentityConfig config) {
        config.setBaseUrl(trimTrailingSlash(config.getBaseUrl()));
        config.setAuthType(config.getAuthType() == null ? BpmIdentityConstants.AUTH_NONE : config.getAuthType().trim().toUpperCase());
        if (config.getConnectTimeoutMs() == null || config.getConnectTimeoutMs() <= 0) {
            config.setConnectTimeoutMs(3000);
        }
        if (config.getReadTimeoutMs() == null || config.getReadTimeoutMs() <= 0) {
            config.setReadTimeoutMs(5000);
        }
        if (config.getRetryCount() == null || config.getRetryCount() < 0) {
            config.setRetryCount(1);
        }
        if (config.getCacheTtlSeconds() == null || config.getCacheTtlSeconds() < 0) {
            config.setCacheTtlSeconds(60);
        }
        if (config.getCacheMaxSize() == null || config.getCacheMaxSize() <= 0) {
            config.setCacheMaxSize(10000);
        }
        if (config.getNegativeCacheSeconds() == null || config.getNegativeCacheSeconds() < 0) {
            config.setNegativeCacheSeconds(5);
        }
        if (config.getFailureThreshold() == null || config.getFailureThreshold() <= 0) {
            config.setFailureThreshold(3);
        }
        if (config.getOpenDurationSeconds() == null || config.getOpenDurationSeconds() <= 0) {
            config.setOpenDurationSeconds(30);
        }
        config.setEmptyPolicy(BpmIdentityConstants.normalizeEmptyPolicy(config.getEmptyPolicy()));
        if (config.getEnabled() == null) {
            config.setEnabled(1);
        }
        if (config.getVersion() == null) {
            config.setVersion(1);
        }
    }

    private String trimTrailingSlash(String url) {
        if (url == null) {
            return null;
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private BpmIdentityConfig copy(BpmIdentityConfig source) {
        BpmIdentityConfig target = new BpmIdentityConfig();
        target.setId(source.getId());
        target.setSystemCode(source.getSystemCode());
        target.setBaseUrl(source.getBaseUrl());
        target.setPathsJson(source.getPathsJson());
        target.setAuthType(source.getAuthType());
        target.setAuthUsername(source.getAuthUsername());
        target.setAuthSecret(source.getAuthSecret());
        target.setAccessKey(source.getAccessKey());
        target.setConnectTimeoutMs(source.getConnectTimeoutMs());
        target.setReadTimeoutMs(source.getReadTimeoutMs());
        target.setRetryCount(source.getRetryCount());
        target.setCacheTtlSeconds(source.getCacheTtlSeconds());
        target.setCacheMaxSize(source.getCacheMaxSize());
        target.setNegativeCacheSeconds(source.getNegativeCacheSeconds());
        target.setFailureThreshold(source.getFailureThreshold());
        target.setOpenDurationSeconds(source.getOpenDurationSeconds());
        target.setEmptyPolicy(source.getEmptyPolicy());
        target.setFallbackAdmin(source.getFallbackAdmin());
        target.setEnabled(source.getEnabled());
        target.setVersion(source.getVersion());
        target.setCreatedBy(source.getCreatedBy());
        target.setCreatedAt(source.getCreatedAt());
        target.setUpdatedBy(source.getUpdatedBy());
        target.setUpdatedAt(source.getUpdatedAt());
        return target;
    }

    private BpmIdentityConfigVo toVo(BpmIdentityConfig config) {
        BpmIdentityConfigVo vo = new BpmIdentityConfigVo();
        vo.setId(config.getId());
        vo.setSystemCode(config.getSystemCode());
        vo.setBaseUrl(config.getBaseUrl());
        vo.setPathsJson(config.getPathsJson());
        vo.setAuthType(config.getAuthType());
        vo.setAuthUsername(config.getAuthUsername());
        vo.setAuthSecretMasked(config.getAuthSecret() == null || config.getAuthSecret().isEmpty() ? null : "******");
        vo.setAccessKey(config.getAccessKey());
        vo.setConnectTimeoutMs(config.getConnectTimeoutMs());
        vo.setReadTimeoutMs(config.getReadTimeoutMs());
        vo.setRetryCount(config.getRetryCount());
        vo.setCacheTtlSeconds(config.getCacheTtlSeconds());
        vo.setCacheMaxSize(config.getCacheMaxSize());
        vo.setNegativeCacheSeconds(config.getNegativeCacheSeconds());
        vo.setFailureThreshold(config.getFailureThreshold());
        vo.setOpenDurationSeconds(config.getOpenDurationSeconds());
        vo.setEmptyPolicy(config.getEmptyPolicy());
        vo.setFallbackAdmin(config.getFallbackAdmin());
        vo.setEnabled(config.getEnabled());
        vo.setVersion(config.getVersion());
        vo.setUpdatedAt(config.getUpdatedAt());
        return vo;
    }
}