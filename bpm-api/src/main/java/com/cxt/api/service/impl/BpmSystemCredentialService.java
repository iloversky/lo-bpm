package com.cxt.api.service.impl;

import com.cxt.api.auth.BpmTokenCrypto;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.mapper.BpmAuthMapper;
import com.cxt.api.service.BpmAuditService;
import com.cxt.entity.BpmSystem;
import com.cxt.util.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 四期 Q-19：业务系统更新与 AppSecret 轮换（凭证管理完善）。
 */
@Service
public class BpmSystemCredentialService {

    private final BpmAuthMapper bpmAuthMapper;
    private final BpmAuditService bpmAuditService;

    @Autowired(required = false)
    private BpmResourceGrantService resourceGrantService;

    public BpmSystemCredentialService(BpmAuthMapper bpmAuthMapper, BpmAuditService bpmAuditService) {
        this.bpmAuthMapper = bpmAuthMapper;
        this.bpmAuditService = bpmAuditService;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateSystem(String systemCode, BpmSystemRegisterRequest request, String operator) {
        if (request == null) {
            throw new BusinessException("更新信息不能为空");
        }
        String code = requireText(systemCode, "业务系统编码不能为空");
        BpmSystem system = bpmAuthMapper.selectSystemByCode(code);
        if (system == null) {
            throw new BusinessException("业务系统不存在");
        }
        Date now = new Date();
        String systemName = trimToNull(request.getSystemName());
        if (systemName != null) {
            if (systemName.length() > 100) {
                throw new BusinessException("业务系统名称不能超过 100 个字符");
            }
            system.setSystemName(systemName);
        }
        String category = trimToNull(request.getProcessCategory());
        if (category != null) {
            if (category.length() > 64) {
                throw new BusinessException("流程模板分类不能超过 64 个字符");
            }
            system.setProcessCategory(category);
        }
        if (request.getContact() != null) {
            String contact = trimToNull(request.getContact());
            if (contact != null && contact.length() > 100) {
                throw new BusinessException("联系人不能超过 100 个字符");
            }
            system.setContact(contact);
        }
        if (trimToNull(request.getStatus()) != null) {
            String status = trimToNull(request.getStatus()).toUpperCase();
            if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
                throw new BusinessException("系统状态仅支持 ENABLED / DISABLED");
            }
            system.setStatus(status);
        }
        if (trimToNull(request.getAllowedScopes()) != null) {
            system.setAllowedScopes(normalizeScopes(request.getAllowedScopes()));
        }
        if (request.getTokenTtlMinutes() != null) {
            int ttl = request.getTokenTtlMinutes();
            if (ttl < 1 || ttl > 43200) {
                throw new BusinessException("Token 有效期需在 1~43200 分钟之间");
            }
            system.setTokenTtlMinutes(ttl);
        }
        if (request.getIpWhitelist() != null) {
            String ip = trimToNull(request.getIpWhitelist());
            if (ip != null && ip.length() > 1000) {
                throw new BusinessException("IP 白名单不能超过 1000 个字符");
            }
            validateIpWhitelist(ip);
            system.setIpWhitelist(ip);
        }
        system.setUpdatedAt(now);
        bpmAuthMapper.updateSystem(system);
        if (resourceGrantService != null
                && (request.getCategoryIds() != null || request.getProcessKeys() != null)) {
            resourceGrantService.saveSystemGrants(code, request.getCategoryIds(),
                    request.getProcessKeys(), operator);
        }
        bpmAuditService.record(code, null, "SYSTEM_UPDATE", code, "SUCCESS", null, null, null,
                "operator=" + safe(operator) + ";status=" + system.getStatus()
                        + ";scopes=" + system.getAllowedScopes() + ";ipWhitelist=" + safe(system.getIpWhitelist()));
        Map<String, Object> result = toMap(system);
        if (resourceGrantService != null) {
            Map<String, Object> grants = resourceGrantService.getSystemGrants(code);
            result.put("categoryIds", grants.get("categoryIds"));
            result.put("processKeys", grants.get("processKeys"));
            result.put("grantUnrestricted", grants.get("unrestricted"));
        }
        return result;
    }

    public Map<String, Object> rotateAppSecret(String systemCode, String operator) {
        String code = requireText(systemCode, "业务系统编码不能为空");
        BpmSystem system = bpmAuthMapper.selectSystemByCode(code);
        if (system == null) {
            throw new BusinessException("业务系统不存在");
        }
        String newSecret = BpmTokenCrypto.randomAppSecret();
        Date now = new Date();
        bpmAuthMapper.updateSystemSecret(code, BpmTokenCrypto.hashAppSecret(newSecret), now);
        bpmAuditService.record(code, null, "APP_SECRET_ROTATE", code, "SUCCESS", null, null, null,
                "operator=" + safe(operator));
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("id", system.getId());
        result.put("systemCode", code);
        result.put("appKey", system.getAppKey());
        result.put("appSecret", newSecret);
        result.put("rotatedAt", now);
        return result;
    }

    private static Map<String, Object> toMap(BpmSystem system) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("id", system.getId());
        result.put("systemCode", system.getSystemCode());
        result.put("systemName", system.getSystemName());
        result.put("processCategory", system.getProcessCategory());
        result.put("contact", system.getContact());
        result.put("status", system.getStatus());
        result.put("appKey", system.getAppKey());
        result.put("allowedScopes", system.getAllowedScopes());
        result.put("tokenTtlMinutes", system.getTokenTtlMinutes());
        result.put("ipWhitelist", system.getIpWhitelist());
        result.put("createdAt", system.getCreatedAt());
        result.put("updatedAt", system.getUpdatedAt());
        return result;
    }

    private static String normalizeScopes(String raw) {
        Set<String> scopes = new LinkedHashSet<String>();
        if (raw != null) {
            for (String item : raw.split(",")) {
                String trimmed = item.trim();
                if (!trimmed.isEmpty()) {
                    scopes.add(trimmed);
                }
            }
        }
        if (scopes.isEmpty()) {
            scopes.add("*");
        }
        String joined = String.join(",", scopes);
        if (joined.length() > 512) {
            throw new BusinessException("权限范围配置过长");
        }
        return joined;
    }

    private static void validateIpWhitelist(String ip) {
        if (ip == null) {
            return;
        }
        for (String part : ip.split(",")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            if ("*".equals(item)) {
                continue;
            }
            String address = item.contains("/") ? item.substring(0, item.indexOf('/')) : item;
            if (!isIpv4(address)) {
                throw new BusinessException("IP 白名单格式非法：" + item);
            }
            if (item.contains("/")) {
                try {
                    int prefix = Integer.parseInt(item.substring(item.indexOf('/') + 1));
                    if (prefix < 0 || prefix > 32) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException e) {
                    throw new BusinessException("IP 白名单 CIDR 前缀非法：" + item);
                }
            }
        }
    }

    private static boolean isIpv4(String address) {
        String[] parts = address.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        for (String p : parts) {
            try {
                int v = Integer.parseInt(p);
                if (v < 0 || v > 255) {
                    return false;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(message);
        }
        return value.trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}