package com.cxt.api.config;

import com.cxt.api.identity.BpmSecretCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 四期 Q-20：系统配置中心基础服务。
 *
 * <p>支持 GLOBAL / SYSTEM / PROCESS / NODE 四级作用域（优先级 NODE > PROCESS > SYSTEM > GLOBAL），
 * 配置版本递增、敏感字段 AES-GCM 加密脱敏、变更审计、历史回滚与本地缓存刷新。</p>
 */
@Service
public class BpmConfigCenterService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmConfigCenterService.class);
    private static final List<String> SCOPE_TYPES = Arrays.asList("GLOBAL", "SYSTEM", "PROCESS", "NODE");
    private static final String MASK = "******";

    private final JdbcTemplate jdbcTemplate;
    private final BpmSecretCipher cipher;
    private final Map<String, Map<String, Object>> cache = new ConcurrentHashMap<String, Map<String, Object>>();
    private final AtomicLong cacheVersion = new AtomicLong(0);

    public BpmConfigCenterService(JdbcTemplate jdbcTemplate,
                                  @Value("${bpm.secret.key:${BPM_SECRET_KEY:lo-bpm-dev-secret}}") String secretKey) {
        this.jdbcTemplate = jdbcTemplate;
        this.cipher = new BpmSecretCipher(secretKey);
    }

    public List<Map<String, Object>> listItems(String scopeType, String scopeKey, String configKey) {
        StringBuilder sql = new StringBuilder("SELECT * FROM bpm_config_item WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (notBlank(scopeType)) {
            sql.append(" AND scope_type = ?");
            args.add(scopeType.trim().toUpperCase());
        }
        if (notBlank(scopeKey)) {
            sql.append(" AND scope_key = ?");
            args.add(scopeKey.trim());
        }
        if (notBlank(configKey)) {
            sql.append(" AND LOWER(config_key) LIKE ?");
            args.add("%" + configKey.trim().toLowerCase() + "%");
        }
        sql.append(" ORDER BY scope_type, scope_key, config_key");
        return maskRows(jdbcTemplate.queryForList(sql.toString(), args.toArray()));
    }

    public Map<String, Object> upsert(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("配置请求不能为空");
        }
        String scopeType = normalizeScope(str(body.get("scopeType")));
        String scopeKey = normalizeScopeKey(scopeType, str(body.get("scopeKey")));
        String configKey = requireText(str(body.get("configKey")), "configKey 不能为空");
        BpmConfigKeyRegistry.requireSupported(configKey);
        if (configKey.length() > 128) {
            throw new IllegalArgumentException("configKey 不能超过 128 个字符");
        }
        Object rawValue = body.get("value");
        if (rawValue == null) {
            rawValue = body.get("configValue");
        }
        if (rawValue == null) {
            throw new IllegalArgumentException("value 不能为空");
        }
        String plainValue = String.valueOf(rawValue);
        String valueType = normalizeValueType(str(body.get("valueType")));
        boolean secret = isTrue(body.get("secret")) || "SECRET".equals(valueType);
        boolean enabled = !body.containsKey("enabled") || isTrue(body.get("enabled"));
        String description = trimToNull(str(body.get("description")));

        List<Map<String, Object>> existingRows = jdbcTemplate.queryForList(
                "SELECT * FROM bpm_config_item WHERE scope_type = ? AND scope_key = ? AND config_key = ?",
                scopeType, scopeKey, configKey);
        Map<String, Object> existing = existingRows.isEmpty() ? null : existingRows.get(0);
        Date now = new Date();
        String storedValue;
        if (secret) {
            if (MASK.equals(plainValue) && existing != null) {
                storedValue = String.valueOf(existing.get("config_value"));
            } else {
                storedValue = cipher.encrypt(plainValue);
            }
        } else {
            storedValue = plainValue;
        }
        String id;
        int version;
        if (existing == null) {
            id = UUID.randomUUID().toString();
            version = 1;
            jdbcTemplate.update("INSERT INTO bpm_config_item "
                            + "(id, scope_type, scope_key, config_key, config_value, value_type, secret, description, "
                            + "version, enabled, created_by, created_at, updated_by, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    id, scopeType, scopeKey, configKey, storedValue, valueType, secret ? 1 : 0, description,
                    version, enabled ? 1 : 0, trimToNull(operator), now, trimToNull(operator), now);
        } else {
            id = String.valueOf(existing.get("id"));
            Object verObj = existing.get("version");
            version = (verObj instanceof Number ? ((Number) verObj).intValue() : 1) + 1;
            jdbcTemplate.update("UPDATE bpm_config_item SET config_value = ?, value_type = ?, secret = ?, description = ?, "
                            + "version = ?, enabled = ?, updated_by = ?, updated_at = ? WHERE id = ?",
                    storedValue, valueType, secret ? 1 : 0, description, version, enabled ? 1 : 0,
                    trimToNull(operator), now, id);
        }
        writeAudit(id, scopeType, scopeKey, configKey, existing == null ? "CREATE" : "UPDATE",
                existing == null ? null : String.valueOf(existing.get("config_value")), storedValue, operator);
        invalidateCache();
        return maskRow(jdbcTemplate.queryForMap("SELECT * FROM bpm_config_item WHERE id = ?", id), secret);
    }

    public Map<String, Object> getItem(String itemId) {
        if (!notBlank(itemId)) {
            throw new IllegalArgumentException("配置项 ID 不能为空");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM bpm_config_item WHERE id = ?", itemId.trim());
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("配置项不存在：" + itemId);
        }
        Map<String, Object> row = rows.get(0);
        return maskRow(row, isTrue(row.get("secret")) || "SECRET".equalsIgnoreCase(String.valueOf(row.get("value_type"))));
    }

    public Map<String, Object> rollback(String itemId, String auditId, String operator) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM bpm_config_item WHERE id = ?", itemId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("配置项不存在：" + itemId);
        }
        Map<String, Object> item = rows.get(0);
        List<Map<String, Object>> audits;
        if (notBlank(auditId)) {
            audits = jdbcTemplate.queryForList(
                    "SELECT * FROM bpm_config_audit WHERE id = ? AND item_id = ?", auditId.trim(), itemId);
        } else {
            audits = jdbcTemplate.queryForList(
                    "SELECT * FROM bpm_config_audit WHERE item_id = ? AND action IN ('UPDATE','CREATE') "
                            + "ORDER BY created_at DESC, id DESC LIMIT 2", itemId);
        }
        if (audits.isEmpty()) {
            throw new IllegalArgumentException("没有可回滚的历史版本");
        }
        Map<String, Object> targetAudit = audits.get(0);
        if (!notBlank(auditId) && audits.size() < 2) {
            throw new IllegalArgumentException("没有可回滚的历史版本");
        }
        if (!notBlank(auditId)) {
            targetAudit = audits.get(1);
        }
        String rollbackValue = targetAudit.get("new_value") == null ? null : String.valueOf(targetAudit.get("new_value"));
        if (rollbackValue == null) {
            throw new IllegalArgumentException("目标历史版本没有可回滚的配置值");
        }
        String currentValue = String.valueOf(item.get("config_value"));
        Object verObj = item.get("version");
        int nextVersion = (verObj instanceof Number ? ((Number) verObj).intValue() : 1) + 1;
        Date now = new Date();
        jdbcTemplate.update("UPDATE bpm_config_item SET config_value = ?, version = ?, updated_by = ?, updated_at = ? WHERE id = ?",
                rollbackValue, nextVersion, trimToNull(operator), now, itemId);
        writeAudit(itemId, String.valueOf(item.get("scope_type")), String.valueOf(item.get("scope_key")),
                String.valueOf(item.get("config_key")), "ROLLBACK", currentValue, rollbackValue, operator);
        invalidateCache();
        return maskRow(jdbcTemplate.queryForMap("SELECT * FROM bpm_config_item WHERE id = ?", itemId),
                isTrue(item.get("secret")));
    }

    public boolean delete(String itemId, String operator) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM bpm_config_item WHERE id = ?", itemId);
        if (rows.isEmpty()) {
            return false;
        }
        Map<String, Object> item = rows.get(0);
        jdbcTemplate.update("DELETE FROM bpm_config_item WHERE id = ?", itemId);
        writeAudit(itemId, String.valueOf(item.get("scope_type")), String.valueOf(item.get("scope_key")),
                String.valueOf(item.get("config_key")), "DELETE", String.valueOf(item.get("config_value")), null, operator);
        invalidateCache();
        return true;
    }

    /** 按优先级解析生效配置（返回值对敏感项脱敏，供管理端展示）。 */
    public Map<String, Object> resolveMasked(String configKey, String systemCode, String processKey, String nodeId) {
        EffectiveConfig effective = resolveEffective(configKey, systemCode, processKey, nodeId);
        if (effective == null) {
            Map<String, Object> none = new LinkedHashMap<String, Object>();
            none.put("configKey", configKey);
            none.put("found", false);
            none.put("value", null);
            return none;
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("configKey", configKey);
        result.put("found", true);
        result.put("scopeType", effective.scopeType);
        result.put("scopeKey", effective.scopeKey);
        result.put("version", effective.version);
        result.put("secret", effective.secret);
        result.put("value", effective.secret ? MASK : decryptIfNeeded(effective.rawValue, effective.secret));
        return result;
    }

    /** 内部读取生效配置值（解密后的明文）；不存在返回 null。 */
    public String getValue(String configKey, String systemCode, String processKey, String nodeId, String defaultValue) {
        EffectiveConfig effective = resolveEffective(configKey, systemCode, processKey, nodeId);
        if (effective == null) {
            return defaultValue;
        }
        return decryptIfNeeded(effective.rawValue, effective.secret);
    }

    public EffectiveConfig resolveEffective(String configKey, String systemCode, String processKey, String nodeId) {
        if (!notBlank(configKey)) {
            return null;
        }
        String key = configKey.trim();
        String cacheKey = key + "|" + trimToNull(systemCode) + "|" + trimToNull(processKey) + "|" + trimToNull(nodeId);
        EffectiveConfig cached = cache.get(cacheKey) == null ? null : toEffective(cache.get(cacheKey));
        if (cached != null) {
            Map<String, Object> marker = new LinkedHashMap<String, Object>();
            marker.put("_cacheKey", cacheKey);
            marker.put("_miss", Boolean.TRUE);
            return cached;
        }
        String[][] scopes = new String[][] {
                {"NODE", trimToNull(nodeId)},
                {"PROCESS", trimToNull(processKey)},
                {"SYSTEM", trimToNull(systemCode)},
                {"GLOBAL", "GLOBAL"}
        };
        for (String[] scope : scopes) {
            if (scope[1] == null) {
                continue;
            }
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT * FROM bpm_config_item WHERE scope_type = ? AND scope_key = ? AND config_key = ? AND enabled = 1",
                    scope[0], scope[1], key);
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.get(0);
                EffectiveConfig effective = new EffectiveConfig();
                effective.configKey = key;
                effective.scopeType = String.valueOf(row.get("scope_type"));
                effective.scopeKey = String.valueOf(row.get("scope_key"));
                effective.rawValue = row.get("config_value") == null ? "" : String.valueOf(row.get("config_value"));
                effective.secret = isTrue(row.get("secret")) || "SECRET".equalsIgnoreCase(String.valueOf(row.get("value_type")));
                effective.version = row.get("version") instanceof Number ? ((Number) row.get("version")).intValue() : 1;
                cache.put(cacheKey, toMap(effective));
                return effective;
            }
        }
        // 负缓存：记录未命中，避免频繁查库；写操作会整体失效
        Map<String, Object> miss = new LinkedHashMap<String, Object>();
        miss.put("_miss", Boolean.TRUE);
        cache.put(cacheKey, miss);
        return null;
    }

    public List<Map<String, Object>> listAudit(String configKey, String scopeType, String scopeKey, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM bpm_config_audit WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (notBlank(configKey)) {
            sql.append(" AND LOWER(config_key) LIKE ?");
            args.add("%" + configKey.trim().toLowerCase() + "%");
        }
        if (notBlank(scopeType)) {
            sql.append(" AND scope_type = ?");
            args.add(scopeType.trim().toUpperCase());
        }
        if (notBlank(scopeKey)) {
            sql.append(" AND scope_key = ?");
            args.add(scopeKey.trim());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        args.add(limit <= 0 ? 100 : Math.min(limit, 500));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> row : rows) {
            row.put("old_value", maskAuditValue(row.get("old_value")));
            row.put("new_value", maskAuditValue(row.get("new_value")));
        }
        return rows;
    }

    public void invalidateCache() {
        cache.clear();
        cacheVersion.incrementAndGet();
    }

    public Map<String, Object> cacheStats() {
        Map<String, Object> stats = new LinkedHashMap<String, Object>();
        stats.put("version", cacheVersion.get());
        stats.put("size", cache.size());
        return stats;
    }

    public String decryptIfNeeded(String value, boolean secret) {
        if (value == null || !secret) {
            return value;
        }
        try {
            return cipher.decrypt(value);
        } catch (RuntimeException e) {
            LOGGER.warn("配置项凭据解密失败，返回脱敏占位: {}", e.getMessage());
            return MASK;
        }
    }

    private void writeAudit(String itemId, String scopeType, String scopeKey, String configKey, String action,
                            String oldValue, String newValue, String operator) {
        jdbcTemplate.update("INSERT INTO bpm_config_audit "
                        + "(id, item_id, scope_type, scope_key, config_key, action, old_value, new_value, operator, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                auditId(), itemId, scopeType, scopeKey, configKey, action,
                truncate(oldValue, 4000), truncate(newValue, 4000), trimToNull(operator), new Date());
    }

    private static String auditId() {
        return String.format("%014d-%s", System.currentTimeMillis(), UUID.randomUUID().toString());
    }

    private List<Map<String, Object>> maskRows(List<Map<String, Object>> rows) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            result.add(maskRow(row, isTrue(row.get("secret")) || "SECRET".equalsIgnoreCase(String.valueOf(row.get("value_type")))));
        }
        return result;
    }

    private Map<String, Object> maskRow(Map<String, Object> row, boolean secret) {
        Map<String, Object> item = new LinkedHashMap<String, Object>(row);
        // 统一驼峰字段，方便前端
        item.put("id", row.get("id"));
        item.put("scopeType", row.get("scope_type"));
        item.put("scopeKey", row.get("scope_key"));
        item.put("configKey", row.get("config_key"));
        item.put("valueType", row.get("value_type"));
        item.put("secret", secret);
        item.put("description", row.get("description"));
        item.put("version", row.get("version"));
        item.put("enabled", isTrue(row.get("enabled")));
        item.put("createdBy", row.get("created_by"));
        item.put("createdAt", row.get("created_at"));
        item.put("updatedBy", row.get("updated_by"));
        item.put("updatedAt", row.get("updated_at"));
        item.put("value", secret ? MASK : (row.get("config_value") == null ? "" : String.valueOf(row.get("config_value"))));
        item.remove("config_value");
        return item;
    }

    private static String maskAuditValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.startsWith("enc:v1:") ? MASK : text;
    }

    private static Map<String, Object> toMap(EffectiveConfig effective) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("configKey", effective.configKey);
        map.put("scopeType", effective.scopeType);
        map.put("scopeKey", effective.scopeKey);
        map.put("rawValue", effective.rawValue);
        map.put("secret", effective.secret);
        map.put("version", effective.version);
        return map;
    }

    private static EffectiveConfig toEffective(Map<String, Object> map) {
        if (map == null || Boolean.TRUE.equals(map.get("_miss"))) {
            return null;
        }
        EffectiveConfig effective = new EffectiveConfig();
        effective.configKey = String.valueOf(map.get("configKey"));
        effective.scopeType = String.valueOf(map.get("scopeType"));
        effective.scopeKey = String.valueOf(map.get("scopeKey"));
        effective.rawValue = String.valueOf(map.get("rawValue"));
        effective.secret = Boolean.TRUE.equals(map.get("secret"));
        effective.version = map.get("version") instanceof Number ? ((Number) map.get("version")).intValue() : 1;
        return effective;
    }

    private static String normalizeScope(String scopeType) {
        String value = trimToNull(scopeType);
        String normalized = value == null ? "GLOBAL" : value.toUpperCase();
        if (!SCOPE_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("scopeType 仅支持 GLOBAL / SYSTEM / PROCESS / NODE");
        }
        return normalized;
    }

    private static String normalizeScopeKey(String scopeType, String scopeKey) {
        String key = trimToNull(scopeKey);
        if ("GLOBAL".equals(scopeType)) {
            return "GLOBAL";
        }
        if (key == null) {
            throw new IllegalArgumentException(scopeType + " 作用域必须填写 scopeKey");
        }
        if (key.length() > 128) {
            throw new IllegalArgumentException("scopeKey 不能超过 128 个字符");
        }
        return key;
    }

    private static String normalizeValueType(String valueType) {
        String value = trimToNull(valueType);
        String normalized = value == null ? "STRING" : value.toUpperCase();
        if (!Arrays.asList("STRING", "JSON", "NUMBER", "BOOLEAN", "SECRET").contains(normalized)) {
            throw new IllegalArgumentException("valueType 仅支持 STRING / JSON / NUMBER / BOOLEAN / SECRET");
        }
        return normalized;
    }

    private static String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static boolean isTrue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value == null) {
            return false;
        }
        String s = String.valueOf(value).trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    public static class EffectiveConfig {
        public String configKey;
        public String scopeType;
        public String scopeKey;
        public String rawValue;
        public boolean secret;
        public int version;
    }
}