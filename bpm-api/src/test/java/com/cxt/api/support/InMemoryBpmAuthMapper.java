package com.cxt.api.support;

import com.cxt.api.mapper.BpmAuthMapper;
import com.cxt.entity.BpmApiAuditLog;
import com.cxt.entity.BpmApiToken;
import com.cxt.entity.BpmSystem;
import org.apache.ibatis.annotations.Param;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B-01 单测用内存 Mapper：按接口语义保存业务系统、Token 与审计日志。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class InMemoryBpmAuthMapper implements BpmAuthMapper {

    public final Map<String, BpmSystem> systemsById = new LinkedHashMap<String, BpmSystem>();
    public final Map<String, BpmApiToken> tokensById = new LinkedHashMap<String, BpmApiToken>();
    public final List<BpmApiAuditLog> audits = new ArrayList<BpmApiAuditLog>();
    public int insertSystemCalls;
    public int insertTokenCalls;
    public int updateLastUsedCalls;
    public int updateLastUsedFailures;
    public boolean throwOnUpdateLastUsed;

    @Override
    public int insertSystem(BpmSystem system) {
        insertSystemCalls++;
        systemsById.put(system.getId(), system);
        return 1;
    }

    @Override
    public BpmSystem selectSystemByCode(@Param("systemCode") String systemCode) {
        for (BpmSystem system : systemsById.values()) {
            if (system.getSystemCode().equals(systemCode)) {
                return system;
            }
        }
        return null;
    }

    @Override
    public BpmSystem selectSystemByAppKey(@Param("appKey") String appKey) {
        for (BpmSystem system : systemsById.values()) {
            if (system.getAppKey().equals(appKey)) {
                return system;
            }
        }
        return null;
    }

    @Override
    public List<BpmSystem> listSystems() {
        return new ArrayList<BpmSystem>(systemsById.values());
    }

    @Override
    public int updateSystem(BpmSystem system) {
        BpmSystem existing = selectSystemByCode(system.getSystemCode());
        if (existing == null) {
            return 0;
        }
        existing.setSystemName(system.getSystemName());
        existing.setProcessCategory(system.getProcessCategory());
        existing.setContact(system.getContact());
        existing.setStatus(system.getStatus());
        existing.setAllowedScopes(system.getAllowedScopes());
        existing.setTokenTtlMinutes(system.getTokenTtlMinutes());
        existing.setIpWhitelist(system.getIpWhitelist());
        existing.setUpdatedAt(system.getUpdatedAt());
        return 1;
    }

    @Override
    public int updateSystemSecret(@Param("systemCode") String systemCode,
                                  @Param("appSecretHash") String appSecretHash,
                                  @Param("updatedAt") Date updatedAt) {
        BpmSystem existing = selectSystemByCode(systemCode);
        if (existing == null) {
            return 0;
        }
        existing.setAppSecretHash(appSecretHash);
        existing.setUpdatedAt(updatedAt);
        return 1;
    }

    @Override
    public int insertToken(BpmApiToken token) {
        insertTokenCalls++;
        tokensById.put(token.getId(), token);
        return 1;
    }

    @Override
    public BpmApiToken selectTokenByHash(@Param("tokenHash") String tokenHash) {
        for (BpmApiToken token : tokensById.values()) {
            if (token.getTokenHash().equals(tokenHash)) {
                return token;
            }
        }
        return null;
    }

    @Override
    public BpmApiToken selectTokenById(@Param("id") String id) {
        return tokensById.get(id);
    }

    @Override
    public int revokeToken(@Param("id") String id, @Param("revokedAt") Date revokedAt) {
        BpmApiToken token = tokensById.get(id);
        if (token == null || !"ACTIVE".equals(token.getStatus())) {
            return 0;
        }
        token.setStatus("REVOKED");
        token.setRevokedAt(revokedAt);
        return 1;
    }

    @Override
    public int updateTokenLastUsed(@Param("id") String id, @Param("lastUsedAt") Date lastUsedAt) {
        updateLastUsedCalls++;
        if (throwOnUpdateLastUsed) {
            updateLastUsedFailures++;
            throw new RuntimeException("simulated update failure");
        }
        BpmApiToken token = tokensById.get(id);
        if (token == null) {
            return 0;
        }
        token.setLastUsedAt(lastUsedAt);
        return 1;
    }

    @Override
    public List<BpmApiToken> listTokensBySystem(@Param("systemCode") String systemCode) {
        List<BpmApiToken> result = new ArrayList<BpmApiToken>();
        for (BpmApiToken token : tokensById.values()) {
            if (token.getSystemCode().equals(systemCode)) {
                result.add(token);
            }
        }
        return result;
    }

    @Override
    public int insertAudit(BpmApiAuditLog log) {
        audits.add(log);
        return 1;
    }
}