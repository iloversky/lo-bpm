package com.cxt.api.service.impl;

import com.cxt.api.auth.BpmAuthException;
import com.cxt.api.auth.BpmAuthIpMatcher;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTokenCrypto;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.api.mapper.BpmAuthMapper;
import com.cxt.api.service.BpmAuditService;
import com.cxt.api.service.BpmAuthService;
import com.cxt.entity.BpmApiToken;
import com.cxt.entity.BpmSystem;
import com.cxt.util.BusinessException;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmSystemRegisteredVo;
import com.cxt.vo.BpmSystemVo;
import com.cxt.vo.BpmTokenIssuedVo;
import com.cxt.vo.BpmTokenVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * B-01 鉴权与租户服务实现。
 *
 * <p>关键约定：</p>
 * <ul>
 *   <li>appSecret 仅注册时返回一次，库中存 PBKDF2 哈希；Token 明文仅签发 / 轮换返回一次，库中存 SHA-256 哈希；</li>
 *   <li>系统编码 systemCode 作为租户隔离键；一个业务系统可持有多个 Token；</li>
 *   <li>Access Token 用于短期接口调用，Static Token 用于简单系统长期接入；均支持过期、轮换、吊销；</li>
 *   <li>所有鉴权失败对外统一为 HTTP 401 + 1003，不在响应中泄漏具体原因，审计记录内部原因。</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Service
public class BpmAuthServiceImpl implements BpmAuthService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmAuthServiceImpl.class);

    static final String SYSTEM_ENABLED = "ENABLED";
    static final String SYSTEM_DISABLED = "DISABLED";
    static final String TOKEN_ACTIVE = "ACTIVE";
    static final String TOKEN_REVOKED = "REVOKED";
    static final String TOKEN_TYPE_ACCESS = "ACCESS";
    static final String TOKEN_TYPE_STATIC = "STATIC";
    static final String TOKEN_PREFIX_ACCESS = "bpm_at_";
    static final String TOKEN_PREFIX_STATIC = "bpm_st_";
    static final int DEFAULT_TOKEN_TTL_MINUTES = 60;
    static final int MAX_TOKEN_TTL_MINUTES = 43200;
    static final int MAX_SCOPES_LENGTH = 512;
    private static final Pattern SYSTEM_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{1,31}$");

    @Resource
    private BpmAuthMapper bpmAuthMapper;

    @Resource
    private BpmAuditService bpmAuditService;

    @Autowired(required = false)
    private BpmResourceGrantService resourceGrantService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BpmSystemRegisteredVo registerSystem(BpmSystemRegisterRequest request, String operator) {
        if (request == null) {
            throw new BusinessException("注册信息不能为空");
        }
        String systemCode = requireText(request.getSystemCode(), "业务系统编码不能为空");
        if (!SYSTEM_CODE_PATTERN.matcher(systemCode).matches()) {
            throw new BusinessException("业务系统编码仅支持字母、数字、下划线和短横线，长度 2~32");
        }
        String systemName = requireText(request.getSystemName(), "业务系统名称不能为空");
        if (systemName.length() > 100) {
            throw new BusinessException("业务系统名称不能超过 100 个字符");
        }
        String processCategory = trimToNull(request.getProcessCategory());
        if (processCategory == null) {
            processCategory = systemCode;
        }
        if (processCategory.length() > 64) {
            throw new BusinessException("流程模板分类不能超过 64 个字符");
        }
        String contact = trimToNull(request.getContact());
        if (contact != null && contact.length() > 100) {
            throw new BusinessException("联系人不能超过 100 个字符");
        }
        String allowedScopes = normalizeScopeConfig(defaultIfBlank(request.getAllowedScopes(), "*"));
        int ttl = validateTtl(request.getTokenTtlMinutes() == null
                ? DEFAULT_TOKEN_TTL_MINUTES : request.getTokenTtlMinutes());
        String ipWhitelist = trimToNull(request.getIpWhitelist());
        if (ipWhitelist != null && ipWhitelist.length() > 1000) {
            throw new BusinessException("IP 白名单不能超过 1000 个字符");
        }
        if (bpmAuthMapper.selectSystemByCode(systemCode) != null) {
            throw new BusinessException("业务系统编码已存在");
        }
        String appKey = generateUniqueAppKey();
        String appSecret = BpmTokenCrypto.randomAppSecret();
        Date now = new Date();

        BpmSystem system = new BpmSystem();
        system.setId(UUID.randomUUID().toString());
        system.setSystemCode(systemCode);
        system.setSystemName(systemName);
        system.setProcessCategory(processCategory);
        system.setContact(contact);
        system.setStatus(SYSTEM_ENABLED);
        system.setAppKey(appKey);
        system.setAppSecretHash(BpmTokenCrypto.hashAppSecret(appSecret));
        system.setAllowedScopes(allowedScopes);
        system.setTokenTtlMinutes(ttl);
        system.setIpWhitelist(ipWhitelist);
        system.setCreatedBy(trimToNull(operator));
        system.setCreatedAt(now);
        system.setUpdatedAt(now);
        bpmAuthMapper.insertSystem(system);
        if (resourceGrantService != null
                && (request.getCategoryIds() != null || request.getProcessKeys() != null)) {
            resourceGrantService.saveSystemGrants(systemCode, request.getCategoryIds(),
                    request.getProcessKeys(), operator);
        }

        bpmAuditService.record(systemCode, null, "SYSTEM_REGISTER", systemCode, "SUCCESS",
                null, null, null, "operator=" + safe(operator) + ";category=" + processCategory);

        BpmSystemRegisteredVo vo = new BpmSystemRegisteredVo();
        vo.setId(system.getId());
        vo.setSystemCode(system.getSystemCode());
        vo.setSystemName(system.getSystemName());
        vo.setProcessCategory(system.getProcessCategory());
        vo.setContact(system.getContact());
        vo.setStatus(system.getStatus());
        vo.setAppKey(system.getAppKey());
        vo.setAppSecret(appSecret);
        vo.setAllowedScopes(system.getAllowedScopes());
        vo.setTokenTtlMinutes(system.getTokenTtlMinutes());
        vo.setIpWhitelist(system.getIpWhitelist());
        vo.setCreatedAt(system.getCreatedAt());
        if (resourceGrantService != null) {
            Map<String, Object> grants = resourceGrantService.getSystemGrants(systemCode);
            vo.setCategoryIds(castStringList(grants.get("categoryIds")));
            vo.setProcessKeys(castStringList(grants.get("processKeys")));
        } else {
            vo.setCategoryIds(new ArrayList<String>());
            vo.setProcessKeys(new ArrayList<String>());
        }
        return vo;
    }

    @Override
    public List<BpmSystemVo> listSystems() {
        List<BpmSystem> rows = bpmAuthMapper.listSystems();
        List<BpmSystemVo> result = new ArrayList<BpmSystemVo>();
        if (rows == null) {
            return result;
        }
        for (BpmSystem row : rows) {
            if (row != null) {
                result.add(toSystemVo(row));
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BpmTokenIssuedVo issueToken(String systemCode, BpmTokenIssueRequest request, String operator) {
        String code = requireText(systemCode, "业务系统编码不能为空");
        BpmSystem system = bpmAuthMapper.selectSystemByCode(code);
        if (system == null) {
            throw new BusinessException("业务系统不存在");
        }
        if (!SYSTEM_ENABLED.equals(system.getStatus())) {
            throw new BusinessException("业务系统已停用");
        }
        BpmTokenIssueRequest actual = request == null ? new BpmTokenIssueRequest() : request;
        String tokenType = trimToNull(actual.getTokenType());
        tokenType = tokenType == null ? TOKEN_TYPE_STATIC : tokenType.toUpperCase();
        if (!TOKEN_TYPE_ACCESS.equals(tokenType) && !TOKEN_TYPE_STATIC.equals(tokenType)) {
            throw new BusinessException("Token 类型仅支持 ACCESS 或 STATIC");
        }
        String scopes = resolveScopes(actual.getScopes(), system.getAllowedScopes());
        if (resourceGrantService != null) {
            resourceGrantService.validateTokenGrantScope(system.getSystemCode(),
                    actual.getCategoryIds(), actual.getProcessKeys());
        }
        Date now = new Date();
        Date expiresAt = resolveExpiresAt(tokenType, actual.getTtlMinutes(), system, now);
        BpmTokenIssuedVo vo = createToken(system, tokenType, scopes, expiresAt, operator, null, now);
        if (resourceGrantService != null
                && (actual.getCategoryIds() != null || actual.getProcessKeys() != null)) {
            resourceGrantService.saveTokenGrants(system.getSystemCode(), vo.getTokenId(),
                    actual.getCategoryIds(), actual.getProcessKeys(), operator);
        }
        fillTokenGrantLists(vo, system.getSystemCode(), vo.getTokenId());
        bpmAuditService.record(system.getSystemCode(), vo.getTokenId(), "TOKEN_ISSUE", vo.getTokenId(), "SUCCESS",
                null, null, null, "operator=" + safe(operator) + ";tokenType=" + tokenType
                        + ";prefix=" + vo.getTokenPrefix());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BpmTokenIssuedVo rotateToken(String tokenId, String operator) {
        String id = requireText(tokenId, "Token id 不能为空");
        BpmApiToken oldToken = bpmAuthMapper.selectTokenById(id);
        if (oldToken == null) {
            throw new BusinessException("Token 不存在");
        }
        if (!TOKEN_ACTIVE.equals(oldToken.getStatus())) {
            throw new BusinessException("Token 已吊销，无法轮换");
        }
        BpmSystem system = bpmAuthMapper.selectSystemByCode(oldToken.getSystemCode());
        if (system == null) {
            throw new BusinessException("业务系统不存在");
        }
        if (!SYSTEM_ENABLED.equals(system.getStatus())) {
            throw new BusinessException("业务系统已停用");
        }
        Date now = new Date();
        int revoked = bpmAuthMapper.revokeToken(oldToken.getId(), now);
        if (revoked <= 0) {
            throw new BusinessException("Token 状态已变更，请刷新后重试");
        }
        Date expiresAt = resolveRotatedExpiresAt(oldToken, now);
        BpmTokenIssuedVo vo = createToken(system, oldToken.getTokenType(), oldToken.getScopes(),
                expiresAt, operator, oldToken.getId(), now);
        if (resourceGrantService != null) {
            resourceGrantService.copyTokenGrants(oldToken.getId(), vo.getTokenId(), operator);
        }
        fillTokenGrantLists(vo, system.getSystemCode(), vo.getTokenId());
        bpmAuditService.record(system.getSystemCode(), oldToken.getId(), "TOKEN_ROTATE", vo.getTokenId(), "SUCCESS",
                null, null, null, "operator=" + safe(operator) + ";rotatedFrom=" + oldToken.getId()
                        + ";newTokenId=" + vo.getTokenId());
        return vo;
    }

    @Override
    public boolean revokeToken(String tokenId, String operator) {
        String id = requireText(tokenId, "Token id 不能为空");
        BpmApiToken token = bpmAuthMapper.selectTokenById(id);
        if (token == null || !TOKEN_ACTIVE.equals(token.getStatus())) {
            return false;
        }
        Date now = new Date();
        int updated = bpmAuthMapper.revokeToken(id, now);
        if (updated > 0) {
            bpmAuditService.record(token.getSystemCode(), id, "TOKEN_REVOKE", id, "SUCCESS",
                    null, null, null, "operator=" + safe(operator));
            return true;
        }
        return false;
    }

    @Override
    public List<BpmTokenVo> listTokens(String systemCode) {
        String code = requireText(systemCode, "业务系统编码不能为空");
        List<BpmApiToken> rows = bpmAuthMapper.listTokensBySystem(code);
        List<BpmTokenVo> result = new ArrayList<BpmTokenVo>();
        if (rows == null) {
            return result;
        }
        for (BpmApiToken row : rows) {
            if (row != null) {
                BpmTokenVo vo = toTokenVo(row);
                if (resourceGrantService != null) {
                    Map<String, Object> grants = resourceGrantService.getTokenGrants(row.getId());
                    vo.setCategoryIds(castStringList(grants.get("categoryIds")));
                    vo.setProcessKeys(castStringList(grants.get("processKeys")));
                }
                result.add(vo);
            }
        }
        return result;
    }

    @Override
    public BpmAuthTokenVo exchangeToken(BpmTokenExchangeRequest request, String clientIp) {
        String appKey = request == null ? null : trimToNull(request.getAppKey());
        if (appKey == null && request != null) {
            appKey = trimToNull(request.getAccount());
        }
        String appSecret = request == null ? null : request.getAppSecret();
        if (appKey == null || appSecret == null || appSecret.isEmpty()) {
            bpmAuditService.record(null, null, "TOKEN_EXCHANGE", null, "DENIED",
                    "/api/v1/auth/token", "POST", clientIp, "reason=MISSING_CREDENTIALS");
            throw new BpmAuthException("未授权");
        }
        BpmSystem system = bpmAuthMapper.selectSystemByAppKey(appKey);
        if (system == null || !BpmTokenCrypto.verifyAppSecret(appSecret, system.getAppSecretHash())) {
            bpmAuditService.record(system == null ? null : system.getSystemCode(), null,
                    "TOKEN_EXCHANGE", null, "DENIED",
                    "/api/v1/auth/token", "POST", clientIp, "reason=INVALID_CREDENTIALS");
            throw new BpmAuthException("未授权");
        }
        if (!SYSTEM_ENABLED.equals(system.getStatus())) {
            bpmAuditService.record(system.getSystemCode(), null, "TOKEN_EXCHANGE", null, "DENIED",
                    "/api/v1/auth/token", "POST", clientIp, "reason=SYSTEM_DISABLED");
            throw new BpmAuthException("未授权");
        }
        int ttl = validateTtl(system.getTokenTtlMinutes() == null
                ? DEFAULT_TOKEN_TTL_MINUTES : system.getTokenTtlMinutes());
        String scopes = resolveScopes(null, system.getAllowedScopes());
        Date now = new Date();
        Date expiresAt = new Date(now.getTime() + ttl * 60L * 1000L);
        BpmTokenIssuedVo issued = createToken(system, TOKEN_TYPE_ACCESS, scopes, expiresAt,
                "auth/token", null, now);
        bpmAuditService.record(system.getSystemCode(), issued.getTokenId(), "TOKEN_EXCHANGE",
                issued.getTokenId(), "SUCCESS", "/api/v1/auth/token", "POST", clientIp,
                "prefix=" + issued.getTokenPrefix() + ";expiresIn=" + ttl);

        BpmAuthTokenVo vo = new BpmAuthTokenVo();
        vo.setTokenType("Bearer");
        vo.setAccessToken(issued.getToken());
        vo.setTokenId(issued.getTokenId());
        vo.setSystemCode(system.getSystemCode());
        vo.setExpiresIn(ttl);
        vo.setExpiresAt(expiresAt);
        vo.setScopes(scopes);
        return vo;
    }

    @Override
    public String diagnoseFailure(String rawToken, String expectedSystemCode, String clientIp) {
        if (rawToken == null || rawToken.trim().isEmpty()) {
            return "MISSING_TOKEN";
        }
        String hash = BpmTokenCrypto.hashToken(rawToken.trim());
        BpmApiToken token = bpmAuthMapper.selectTokenByHash(hash);
        if (token == null) {
            return "INVALID_TOKEN";
        }
        if (!TOKEN_ACTIVE.equals(token.getStatus())) {
            return TOKEN_REVOKED.equals(token.getStatus()) ? "TOKEN_REVOKED" : "INVALID_TOKEN";
        }
        if (token.getExpiresAt() != null && !token.getExpiresAt().after(new Date())) {
            return "TOKEN_EXPIRED";
        }
        BpmSystem system = bpmAuthMapper.selectSystemByCode(token.getSystemCode());
        if (system == null || !SYSTEM_ENABLED.equals(system.getStatus())) {
            return "SYSTEM_DISABLED";
        }
        String expected = trimToNull(expectedSystemCode);
        if (expected != null && !expected.equalsIgnoreCase(system.getSystemCode())) {
            return "SYSTEM_MISMATCH";
        }
        if (!BpmAuthIpMatcher.matches(system.getIpWhitelist(), clientIp)) {
            return "IP_NOT_ALLOWED";
        }
        return "INVALID_TOKEN";
    }

    @Override
    public BpmAuthPrincipal authenticate(String rawToken, String expectedSystemCode, String clientIp) {
        if (rawToken == null || rawToken.trim().isEmpty()) {
            return null;
        }
        String hash = BpmTokenCrypto.hashToken(rawToken.trim());
        BpmApiToken token = bpmAuthMapper.selectTokenByHash(hash);
        if (token == null) {
            return null;
        }
        if (!TOKEN_ACTIVE.equals(token.getStatus())) {
            return null;
        }
        Date now = new Date();
        if (token.getExpiresAt() != null && !token.getExpiresAt().after(now)) {
            return null;
        }
        BpmSystem system = bpmAuthMapper.selectSystemByCode(token.getSystemCode());
        if (system == null || !SYSTEM_ENABLED.equals(system.getStatus())) {
            return null;
        }
        String expected = trimToNull(expectedSystemCode);
        if (expected != null && !expected.equalsIgnoreCase(system.getSystemCode())) {
            return null;
        }
        // Q-19：IP 白名单强制校验（未配置白名单放行）
        if (!BpmAuthIpMatcher.matches(system.getIpWhitelist(), clientIp)) {
            try {
                bpmAuditService.record(system.getSystemCode(), token.getId(), "AUTH_DENIED", "IP_WHITELIST",
                        "DENIED", null, null, clientIp, "reason=IP_NOT_ALLOWED");
            } catch (Exception e) {
                LOGGER.warn("记录 IP 白名单审计失败：{}", e.getMessage());
            }
            return null;
        }
        try {
            bpmAuthMapper.updateTokenLastUsed(token.getId(), now);
        } catch (Exception e) {
            LOGGER.warn("更新 Token 最近使用时间失败，tokenId={}：{}", token.getId(), e.getMessage());
        }
        BpmAuthPrincipal principal = new BpmAuthPrincipal();
        principal.setSystemCode(system.getSystemCode());
        principal.setTokenId(token.getId());
        principal.setTokenType(token.getTokenType());
        principal.setAuthType("TOKEN");
        principal.setScopes(parseScopes(defaultIfBlank(token.getScopes(), "*")));
        principal.setExpiresAt(token.getExpiresAt());
        LOGGER.debug("B-01 Token 校验通过，systemCode={}，tokenId={}，clientIp={}",
                system.getSystemCode(), token.getId(), clientIp);
        return principal;
    }

    /**
     * 创建并落库一条 Token，返回一次性明文。
     */
    private BpmTokenIssuedVo createToken(BpmSystem system, String tokenType, String scopes,
                                         Date expiresAt, String operator, String rotatedFrom, Date now) {
        String rawToken = BpmTokenCrypto.randomToken(
                TOKEN_TYPE_ACCESS.equals(tokenType) ? TOKEN_PREFIX_ACCESS : TOKEN_PREFIX_STATIC, 32);
        BpmApiToken token = new BpmApiToken();
        token.setId(UUID.randomUUID().toString());
        token.setSystemCode(system.getSystemCode());
        token.setTokenType(tokenType);
        token.setTokenPrefix(BpmTokenCrypto.tokenPrefix(rawToken));
        token.setTokenHash(BpmTokenCrypto.hashToken(rawToken));
        token.setScopes(normalizeScopeConfig(scopes));
        token.setStatus(TOKEN_ACTIVE);
        token.setExpiresAt(expiresAt);
        token.setCreatedBy(trimToNull(operator));
        token.setCreatedAt(now);
        token.setRotatedFrom(rotatedFrom);
        bpmAuthMapper.insertToken(token);

        BpmTokenIssuedVo vo = new BpmTokenIssuedVo();
        vo.setTokenId(token.getId());
        vo.setSystemCode(token.getSystemCode());
        vo.setTokenType(token.getTokenType());
        vo.setToken(rawToken);
        vo.setTokenPrefix(token.getTokenPrefix());
        vo.setScopes(token.getScopes());
        vo.setStatus(token.getStatus());
        vo.setExpiresAt(token.getExpiresAt());
        vo.setCreatedAt(token.getCreatedAt());
        vo.setRotatedFrom(rotatedFrom);
        return vo;
    }

    private String generateUniqueAppKey() {
        for (int i = 0; i < 5; i++) {
            String candidate = BpmTokenCrypto.randomAppKey();
            if (bpmAuthMapper.selectSystemByAppKey(candidate) == null) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成 appKey 失败，请重试");
    }

    private String resolveScopes(String requested, String allowedConfig) {
        String allowed = normalizeScopeConfig(defaultIfBlank(allowedConfig, "*"));
        String req = trimToNull(requested);
        if (req == null) {
            return allowed;
        }
        String normalizedReq = normalizeScopeConfig(req);
        Set<String> allowedSet = parseScopes(allowed);
        if (allowedSet.contains("*")) {
            return normalizedReq;
        }
        Set<String> reqSet = parseScopes(normalizedReq);
        for (String scope : reqSet) {
            if (!allowedSet.contains(scope)) {
                throw new BusinessException("权限范围超出业务系统配置");
            }
        }
        return joinScopes(reqSet);
    }

    private String normalizeScopeConfig(String value) {
        String normalized = joinScopes(parseScopes(value));
        if (normalized.length() > MAX_SCOPES_LENGTH) {
            throw new BusinessException("权限范围配置过长");
        }
        return normalized;
    }

    private static Set<String> parseScopes(String value) {
        Set<String> scopes = new LinkedHashSet<String>();
        if (value != null) {
            for (String item : value.split(",")) {
                String trimmed = item.trim();
                if (!trimmed.isEmpty()) {
                    scopes.add(trimmed);
                }
            }
        }
        if (scopes.isEmpty()) {
            scopes.add("*");
        }
        return scopes;
    }

    private static String joinScopes(Set<String> scopes) {
        StringBuilder sb = new StringBuilder();
        for (String scope : scopes) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(scope);
        }
        return sb.length() == 0 ? "*" : sb.toString();
    }

    private int validateTtl(Integer value) {
        if (value == null) {
            return DEFAULT_TOKEN_TTL_MINUTES;
        }
        if (value < 1 || value > MAX_TOKEN_TTL_MINUTES) {
            throw new BusinessException("Token 有效期需在 1~" + MAX_TOKEN_TTL_MINUTES + " 分钟之间");
        }
        return value;
    }

    private Date resolveExpiresAt(String tokenType, Integer ttlMinutes, BpmSystem system, Date now) {
        if (ttlMinutes != null) {
            if (ttlMinutes <= 0) {
                return null;
            }
            int ttl = validateTtl(ttlMinutes);
            return new Date(now.getTime() + ttl * 60L * 1000L);
        }
        if (TOKEN_TYPE_ACCESS.equals(tokenType)) {
            int ttl = validateTtl(system.getTokenTtlMinutes() == null
                    ? DEFAULT_TOKEN_TTL_MINUTES : system.getTokenTtlMinutes());
            return new Date(now.getTime() + ttl * 60L * 1000L);
        }
        return null;
    }

    private Date resolveRotatedExpiresAt(BpmApiToken oldToken, Date now) {
        if (oldToken.getExpiresAt() == null) {
            return null;
        }
        if (oldToken.getCreatedAt() == null) {
            long remaining = oldToken.getExpiresAt().getTime() - now.getTime();
            return remaining > 0 ? new Date(now.getTime() + remaining) : new Date(now.getTime());
        }
        long ttlMillis = oldToken.getExpiresAt().getTime() - oldToken.getCreatedAt().getTime();
        if (ttlMillis <= 0) {
            return new Date(now.getTime());
        }
        return new Date(now.getTime() + ttlMillis);
    }

    private BpmSystemVo toSystemVo(BpmSystem row) {
        BpmSystemVo vo = new BpmSystemVo();
        vo.setId(row.getId());
        vo.setSystemCode(row.getSystemCode());
        vo.setSystemName(row.getSystemName());
        vo.setProcessCategory(row.getProcessCategory());
        vo.setContact(row.getContact());
        vo.setStatus(row.getStatus());
        vo.setAppKey(row.getAppKey());
        vo.setAllowedScopes(row.getAllowedScopes());
        vo.setTokenTtlMinutes(row.getTokenTtlMinutes());
        vo.setIpWhitelist(row.getIpWhitelist());
        vo.setCreatedAt(formatDate(row.getCreatedAt()));
        if (resourceGrantService != null) {
            Map<String, Object> grants = resourceGrantService.getSystemGrants(row.getSystemCode());
            vo.setCategoryIds(castStringList(grants.get("categoryIds")));
            vo.setProcessKeys(castStringList(grants.get("processKeys")));
        }
        return vo;
    }

    private void fillTokenGrantLists(BpmTokenIssuedVo vo, String systemCode, String tokenId) {
        if (vo == null) {
            return;
        }
        if (resourceGrantService != null) {
            Map<String, Object> grants = resourceGrantService.getTokenGrants(tokenId);
            vo.setCategoryIds(castStringList(grants.get("categoryIds")));
            vo.setProcessKeys(castStringList(grants.get("processKeys")));
        } else {
            vo.setCategoryIds(new ArrayList<String>());
            vo.setProcessKeys(new ArrayList<String>());
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> castStringList(Object value) {
        if (value instanceof List) {
            List<String> result = new ArrayList<String>();
            for (Object item : (List<Object>) value) {
                if (item != null) {
                    result.add(String.valueOf(item));
                }
            }
            return result;
        }
        return new ArrayList<String>();
    }

    private BpmTokenVo toTokenVo(BpmApiToken row) {
        BpmTokenVo vo = new BpmTokenVo();
        vo.setId(row.getId());
        vo.setSystemCode(row.getSystemCode());
        vo.setTokenType(row.getTokenType());
        vo.setTokenPrefix(row.getTokenPrefix());
        vo.setScopes(row.getScopes());
        vo.setStatus(row.getStatus());
        vo.setExpiresAt(row.getExpiresAt());
        vo.setCreatedBy(row.getCreatedBy());
        vo.setCreatedAt(row.getCreatedAt());
        vo.setLastUsedAt(row.getLastUsedAt());
        vo.setRevokedAt(row.getRevokedAt());
        vo.setRotatedFrom(row.getRotatedFrom());
        return vo;
    }

    private static String formatDate(Date date) {
        if (date == null) {
            return null;
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
    }

    private static String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessException(message);
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private static String safe(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? "" : trimmed;
    }
}