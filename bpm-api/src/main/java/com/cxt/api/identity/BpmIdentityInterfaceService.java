package com.cxt.api.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 四期 Q-24：外部人员五类接口独立配置服务。
 *
 * <p>USER_LOOKUP（人员查询）、ORG_TREE（组织层级）、USER_LEADER（人员领导）、ORG_LEADER（组织领导）、
 * ROLE_USERS（角色人员）可分别配置 baseUrl/path/认证/超时/缓存/字段映射；systemCode=GLOBAL 作为全局默认。</p>
 */
@Service
public class BpmIdentityInterfaceService {

    private static final List<String> INTERFACE_CODES = Arrays.asList(
            "USER_LOOKUP", "ORG_TREE", "USER_LEADER", "ORG_LEADER", "ROLE_USERS");

    private static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger(BpmIdentityInterfaceService.class);

    private final JdbcTemplate jdbcTemplate;
    private final BpmSecretCipher cipher;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public BpmIdentityInterfaceService(JdbcTemplate jdbcTemplate,
                                       @Value("${bpm.secret.key:${BPM_SECRET_KEY:lo-bpm-dev-secret}}") String secretKey) {
        this.jdbcTemplate = jdbcTemplate;
        this.cipher = new BpmSecretCipher(secretKey);
    }

    public List<Map<String, Object>> catalog() {
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        list.add(catalogItem("USER_LOOKUP", "人员查询", "/users/{userId}", "GET",
                "{\"userId\":\"id\",\"userName\":\"name\",\"deptId\":\"deptId\",\"deptName\":\"deptName\",\"mobile\":\"mobile\",\"email\":\"email\"}"));
        list.add(catalogItem("ORG_TREE", "组织层级", "/orgs/{orgId}/tree", "GET",
                "{\"orgId\":\"id\",\"orgName\":\"name\",\"parentId\":\"parentId\",\"children\":\"children\"}"));
        list.add(catalogItem("USER_LEADER", "人员领导", "/users/{userId}/leaders", "GET",
                "{\"userId\":\"userId\",\"leaderId\":\"leaderId\",\"leaderName\":\"leaderName\",\"level\":\"level\"}"));
        list.add(catalogItem("ORG_LEADER", "组织领导", "/orgs/{orgId}/leaders", "GET",
                "{\"orgId\":\"orgId\",\"leaderId\":\"leaderId\",\"leaderName\":\"leaderName\"}"));
        list.add(catalogItem("ROLE_USERS", "角色人员", "/roles/{roleId}/users", "GET",
                "{\"roleId\":\"roleId\",\"userId\":\"userId\",\"userName\":\"userName\"}"));
        return list;
    }

    public List<Map<String, Object>> list(String systemCode, String interfaceCode) {
        StringBuilder sql = new StringBuilder("SELECT * FROM bpm_identity_interface WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (notBlank(systemCode)) {
            sql.append(" AND system_code = ?");
            args.add(systemCode.trim());
        }
        if (notBlank(interfaceCode)) {
            sql.append(" AND interface_code = ?");
            args.add(interfaceCode.trim().toUpperCase());
        }
        sql.append(" ORDER BY system_code, interface_code");
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(toVo(row));
        }
        return result;
    }

    public Map<String, Object> save(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("接口配置请求不能为空");
        }
        String systemCode = notBlank(str(body.get("systemCode"))) ? str(body.get("systemCode")).trim() : "GLOBAL";
        String interfaceCode = str(body.get("interfaceCode"));
        if (!notBlank(interfaceCode) || !INTERFACE_CODES.contains(interfaceCode.trim().toUpperCase())) {
            throw new IllegalArgumentException("interfaceCode 仅支持 " + INTERFACE_CODES);
        }
        interfaceCode = interfaceCode.trim().toUpperCase();
        String baseUrl = str(body.get("baseUrl"));
        String path = str(body.get("path"));
        if (!notBlank(baseUrl) || !(baseUrl.startsWith("http://") || baseUrl.startsWith("https://"))) {
            throw new IllegalArgumentException("baseUrl 必须以 http:// 或 https:// 开头");
        }
        if (!notBlank(path)) {
            throw new IllegalArgumentException("path 不能为空");
        }
        if (baseUrl.length() > 512 || path.length() > 512) {
            throw new IllegalArgumentException("baseUrl/path 不能超过 512 个字符");
        }
        String httpMethod = notBlank(str(body.get("httpMethod"))) ? str(body.get("httpMethod")).trim().toUpperCase() : "GET";
        if (!"GET".equals(httpMethod) && !"POST".equals(httpMethod)) {
            throw new IllegalArgumentException("httpMethod 仅支持 GET / POST");
        }
        String authType = notBlank(str(body.get("authType"))) ? str(body.get("authType")).trim().toUpperCase() : "NONE";
        if (!Arrays.asList("NONE", "BEARER", "BASIC", "HEADER").contains(authType)) {
            throw new IllegalArgumentException("authType 仅支持 NONE / BEARER / BASIC / HEADER");
        }
        String mapping = str(body.get("fieldMappingJson"));
        if (notBlank(mapping)) {
            try {
                objectMapper.readTree(mapping);
            } catch (Exception e) {
                throw new IllegalArgumentException("fieldMappingJson 不是合法 JSON");
            }
        }
        int connectTimeout = clamp(parseInt(str(body.get("connectTimeoutMs")), 3000), 100, 60000);
        int readTimeout = clamp(parseInt(str(body.get("readTimeoutMs")), 5000), 100, 60000);
        int cacheTtl = clamp(parseInt(str(body.get("cacheTtlSeconds")), 60), 0, 86400);
        boolean enabled = !body.containsKey("enabled") || isTrue(body.get("enabled"));
        List<Map<String, Object>> existingRows = jdbcTemplate.queryForList(
                "SELECT * FROM bpm_identity_interface WHERE system_code = ? AND interface_code = ?",
                systemCode, interfaceCode);
        Map<String, Object> existing = existingRows.isEmpty() ? null : existingRows.get(0);
        String secretInput = str(body.get("authSecret"));
        String storedSecret;
        if (secretInput == null || secretInput.trim().isEmpty()) {
            storedSecret = existing == null ? null : str(existing.get("auth_secret"));
        } else if ("******".equals(secretInput.trim())) {
            storedSecret = existing == null ? null : str(existing.get("auth_secret"));
        } else {
            storedSecret = cipher.encrypt(secretInput.trim());
        }
        Date now = new Date();
        String id;
        int version;
        if (existing == null) {
            id = UUID.randomUUID().toString();
            version = 1;
            jdbcTemplate.update("INSERT INTO bpm_identity_interface "
                            + "(id, system_code, interface_code, name, base_url, path, http_method, auth_type, auth_username, "
                            + "auth_secret, connect_timeout_ms, read_timeout_ms, cache_ttl_seconds, field_mapping_json, enabled, "
                            + "version, created_by, created_at, updated_by, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    id, systemCode, interfaceCode, trimToNull(str(body.get("name"))), baseUrl.trim(), path.trim(),
                    httpMethod, authType, trimToNull(str(body.get("authUsername"))), storedSecret,
                    connectTimeout, readTimeout, cacheTtl, trimToNull(mapping), enabled ? 1 : 0,
                    version, trimToNull(operator), now, trimToNull(operator), now);
        } else {
            id = str(existing.get("id"));
            version = (existing.get("version") instanceof Number ? ((Number) existing.get("version")).intValue() : 1) + 1;
            jdbcTemplate.update("UPDATE bpm_identity_interface SET name = ?, base_url = ?, path = ?, http_method = ?, "
                            + "auth_type = ?, auth_username = ?, auth_secret = ?, connect_timeout_ms = ?, read_timeout_ms = ?, "
                            + "cache_ttl_seconds = ?, field_mapping_json = ?, enabled = ?, version = ?, updated_by = ?, updated_at = ? "
                            + "WHERE id = ?",
                    trimToNull(str(body.get("name"))), baseUrl.trim(), path.trim(), httpMethod, authType,
                    trimToNull(str(body.get("authUsername"))), storedSecret, connectTimeout, readTimeout, cacheTtl,
                    trimToNull(mapping), enabled ? 1 : 0, version, trimToNull(operator), now, id);
        }
        return toVo(jdbcTemplate.queryForMap("SELECT * FROM bpm_identity_interface WHERE id = ?", id));
    }

    /**
     * 按“系统设置 → 人员组织接口”的 USER_LOOKUP 配置查询人员并返回邮箱。
     *
     * <p>运行时使用，与连通测试不同：始终走生效配置（业务系统优先、GLOBAL 兜底），
     * 按 fieldMappingJson 的 email 映射取值，未配置或调用失败返回 null，
     * 由调用方决定是否回退到外部身份 SPI。</p>
     *
     * @param systemCode 业务系统编码，可空
     * @param userId     人员标识
     * @return 邮箱，解析不到时返回 null
     */
    public String lookupUserEmail(String systemCode, String userId) {
        if (!notBlank(userId)) {
            return null;
        }
        Map<String, Object> cfg = null;
        try {
            cfg = effective(systemCode, "USER_LOOKUP");
        } catch (Exception e) {
            return null;
        }
        if (cfg == null) {
            return null;
        }
        String path = str(cfg.get("path"));
        if (!notBlank(path)) {
            return null;
        }
        path = path.replace("{userId}", userId.trim());
        String baseUrl = str(cfg.get("baseUrl"));
        String url = joinUrl(baseUrl, path);
        String method = notBlank(str(cfg.get("httpMethod"))) ? str(cfg.get("httpMethod")).trim().toUpperCase() : "GET";
        String authType = str(cfg.get("authType"));
        String username = str(cfg.get("authUsername"));
        String secret = decryptSecret(str(cfg.get("authSecret")));
        int connectTimeout = clamp(parseInt(str(cfg.get("connectTimeoutMs")), 3000), 100, 60000);
        int readTimeout = clamp(parseInt(str(cfg.get("readTimeoutMs")), 5000), 100, 60000);
        long start = System.currentTimeMillis();
        boolean success = false;
        String statusCode = null;
        String error = null;
        String body = null;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(readTimeout))
                    .header("Accept", "application/json");
            applyAuth(builder, authType, username, secret);
            if ("POST".equals(method)) {
                builder.header("Content-Type", "application/json");
                builder.POST(HttpRequest.BodyPublishers.ofString("{\"userId\":\"" + userId.trim() + "\"}", StandardCharsets.UTF_8));
            } else {
                builder.GET();
            }
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeout)).build();
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            statusCode = String.valueOf(response.statusCode());
            body = response.body();
            success = response.statusCode() >= 200 && response.statusCode() < 300;
            if (!success) {
                error = "HTTP " + response.statusCode();
            }
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        writeCallLog("USER_LOOKUP", url, method, success, statusCode, System.currentTimeMillis() - start, error);
        if (!success || !notBlank(body)) {
            LOGGER.warn("USER_LOOKUP 调用未返回可用响应：url={} status={} err={}", url, statusCode, error);
            return null;
        }
        String email = extractEmail(body, str(cfg.get("fieldMappingJson")));
        if (email == null) {
            String brief = body.length() > 300 ? body.substring(0, 300) + "..." : body;
            LOGGER.warn("USER_LOOKUP 响应未能解析出邮箱：url={} mapping={} body={}",
                    url, str(cfg.get("fieldMappingJson")), brief);
        }
        return email;
    }

    /** 从接口响应中按映射取邮箱：默认依次尝试 email / data.email / data 下的同名键。 */
    private String extractEmail(String body, String mappingJson) {
        try {
            JsonNode root = objectMapper.readTree(body);
            String nodePath = "email";
            if (notBlank(mappingJson)) {
                try {
                    JsonNode mapping = objectMapper.readTree(mappingJson);
                    if (mapping != null && mapping.has("email")) {
                        nodePath = mapping.get("email").asText("email");
                    }
                } catch (Exception ignore) {
                    // 映射非法时用默认键
                }
            }
            JsonNode value = readPath(root, nodePath);
            if (value == null || value.isNull() || !notBlank(value.asText())) {
                value = readPath(root, "data." + nodePath);
            }
            if ((value == null || value.isNull() || !notBlank(value.asText())) && root.has("data")) {
                value = root.get("data").findValue("email");
            }
            if (value == null || value.isNull() || !notBlank(value.asText())) {
                // 兜底：整个响应树里第一个含 @ 的 email 字段（兼容业务系统自定义外层结构）
                value = root.findValue("email");
            }
            if (value == null || value.isNull()) {
                return null;
            }
            String email = value.asText();
            return email != null && email.contains("@") ? email.trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private JsonNode readPath(JsonNode root, String path) {
        if (root == null || !notBlank(path)) {
            return null;
        }
        JsonNode current = root;
        for (String segment : path.split("\\.")) {
            if (current == null || !current.has(segment)) {
                return null;
            }
            current = current.get(segment);
        }
        return current;
    }

    private String joinUrl(String baseUrl, String path) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        String suffix = path == null ? "" : path.trim();
        if (base.endsWith("/") && suffix.startsWith("/")) {
            return base.substring(0, base.length() - 1) + suffix;
        }
        if (!base.endsWith("/") && !suffix.isEmpty() && !suffix.startsWith("/")) {
            return base + "/" + suffix;
        }
        return base + suffix;
    }

    /** 生效配置：业务系统专属优先，未配置则取 GLOBAL 全局默认；未找到返回 null。 */
    public Map<String, Object> effective(String systemCode, String interfaceCode) {
        if (!notBlank(interfaceCode)) {
            throw new IllegalArgumentException("interfaceCode 不能为空");
        }
        String code = interfaceCode.trim().toUpperCase();
        if (notBlank(systemCode)) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT * FROM bpm_identity_interface WHERE system_code = ? AND interface_code = ? AND enabled = 1",
                    systemCode.trim(), code);
            if (!rows.isEmpty()) {
                return toVo(rows.get(0));
            }
        }
        List<Map<String, Object>> globalRows = jdbcTemplate.queryForList(
                "SELECT * FROM bpm_identity_interface WHERE system_code = 'GLOBAL' AND interface_code = ? AND enabled = 1", code);
        return globalRows.isEmpty() ? null : toVo(globalRows.get(0));
    }

    public Map<String, Object> testConnection(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("连通测试请求不能为空");
        }
        Map<String, Object> cfg;
        if (notBlank(str(body.get("baseUrl"))) && notBlank(str(body.get("interfaceCode")))) {
            // 直接测试未保存配置：保存到临时内存前复用校验逻辑
            cfg = buildTransientConfig(body);
        } else {
            cfg = effective(str(body.get("systemCode")), str(body.get("interfaceCode")));
            if (cfg == null) {
                throw new IllegalArgumentException("未找到接口配置");
            }
        }
        return doTest(cfg, str(body.get("sampleId")));
    }

    public boolean delete(String id) {
        return jdbcTemplate.update("DELETE FROM bpm_identity_interface WHERE id = ?", id) > 0;
    }

    private Map<String, Object> buildTransientConfig(Map<String, Object> body) {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("interfaceCode", str(body.get("interfaceCode")).trim().toUpperCase());
        cfg.put("baseUrl", str(body.get("baseUrl")).trim());
        cfg.put("path", str(body.get("path")));
        cfg.put("httpMethod", notBlank(str(body.get("httpMethod"))) ? str(body.get("httpMethod")).trim().toUpperCase() : "GET");
        cfg.put("authType", notBlank(str(body.get("authType"))) ? str(body.get("authType")).trim().toUpperCase() : "NONE");
        cfg.put("authUsername", str(body.get("authUsername")));
        String secret = str(body.get("authSecret"));
        cfg.put("__plainSecret", secret == null || "******".equals(secret.trim()) ? null : secret.trim());
        cfg.put("connectTimeoutMs", parseInt(str(body.get("connectTimeoutMs")), 3000));
        cfg.put("readTimeoutMs", parseInt(str(body.get("readTimeoutMs")), 5000));
        return cfg;
    }

    private Map<String, Object> doTest(Map<String, Object> cfg, String sampleId) {
        String interfaceCode = str(cfg.get("interfaceCode"));
        String id = notBlank(sampleId) ? sampleId.trim() : "1001";
        String path = str(cfg.get("path"));
        if (path == null) {
            path = "";
        }
        path = path.replace("{userId}", id).replace("{orgId}", id).replace("{roleId}", id);
        String baseUrl = str(cfg.get("baseUrl"));
        String url = baseUrl.endsWith("/") && path.startsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) + path
                : (baseUrl.endsWith("/") || path.startsWith("/") || path.isEmpty() ? baseUrl + path : baseUrl + "/" + path);
        String method = str(cfg.get("httpMethod"));
        String authType = str(cfg.get("authType"));
        String username = str(cfg.get("authUsername"));
        String secret = cfg.get("__plainSecret") != null ? str(cfg.get("__plainSecret")) : decryptSecret(str(cfg.get("authSecret")));
        int connectTimeout = clamp(parseInt(str(cfg.get("connectTimeoutMs")), 3000), 100, 60000);
        int readTimeout = clamp(parseInt(str(cfg.get("readTimeoutMs")), 5000), 100, 60000);
        long start = System.currentTimeMillis();
        boolean success = false;
        String statusCode = null;
        String error = null;
        String responseBody = null;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(readTimeout))
                    .header("Accept", "application/json");
            applyAuth(builder, authType, username, secret);
            if ("POST".equalsIgnoreCase(method)) {
                builder.header("Content-Type", "application/json");
                builder.POST(HttpRequest.BodyPublishers.ofString("{\"id\":\"" + id + "\"}"));
            } else {
                builder.GET();
            }
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeout)).build();
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            statusCode = String.valueOf(response.statusCode());
            responseBody = response.body();
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                if (responseBody != null && !responseBody.trim().isEmpty()) {
                    objectMapper.readTree(responseBody);
                }
                success = true;
            } else {
                error = "HTTP " + response.statusCode();
            }
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        long duration = System.currentTimeMillis() - start;
        writeCallLog(interfaceCode, url, method, success, statusCode, duration, error);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("success", success);
        result.put("url", url);
        result.put("method", method);
        result.put("statusCode", statusCode);
        result.put("durationMs", duration);
        result.put("error", error);
        if (responseBody != null && responseBody.length() > 1000) {
            result.put("responseSample", responseBody.substring(0, 1000));
        } else {
            result.put("responseSample", responseBody);
        }
        return result;
    }

    private void applyAuth(HttpRequest.Builder builder, String authType, String username, String secret) {
        if (secret == null || secret.isEmpty() || "NONE".equalsIgnoreCase(authType)) {
            return;
        }
        if ("BEARER".equalsIgnoreCase(authType)) {
            builder.header("Authorization", "Bearer " + secret);
        } else if ("BASIC".equalsIgnoreCase(authType)) {
            String raw = (username == null ? "" : username) + ":" + secret;
            builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8)));
        } else if ("HEADER".equalsIgnoreCase(authType)) {
            builder.header("X-API-Key", secret);
        }
    }

    private void writeCallLog(String interfaceCode, String url, String method, boolean success, String statusCode,
                              long duration, String error) {
        try {
            jdbcTemplate.update("INSERT INTO bpm_external_call_log "
                            + "(id, system_code, call_type, target, method, url, success, status_code, duration_ms, error_message, created_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(), "GLOBAL", "IDENTITY_IFACE", interfaceCode, method,
                    url.length() > 500 ? url.substring(0, 500) : url, success ? 1 : 0, statusCode, duration,
                    error == null ? null : (error.length() > 1000 ? error.substring(0, 1000) : error), new Date());
        } catch (Exception ignored) {
            // ignore audit failure
        }
    }

    private String decryptSecret(String stored) {
        if (stored == null || stored.isEmpty()) {
            return null;
        }
        try {
            return cipher.decrypt(stored);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Map<String, Object> toVo(Map<String, Object> row) {
        Map<String, Object> vo = new LinkedHashMap<String, Object>();
        vo.put("id", row.get("id"));
        vo.put("systemCode", row.get("system_code"));
        vo.put("interfaceCode", row.get("interface_code"));
        vo.put("name", row.get("name"));
        vo.put("baseUrl", row.get("base_url"));
        vo.put("path", row.get("path"));
        vo.put("httpMethod", row.get("http_method"));
        vo.put("authType", row.get("auth_type"));
        vo.put("authUsername", row.get("auth_username"));
        vo.put("authSecretMasked", notBlank(str(row.get("auth_secret"))) ? "******" : null);
        vo.put("connectTimeoutMs", row.get("connect_timeout_ms"));
        vo.put("readTimeoutMs", row.get("read_timeout_ms"));
        vo.put("cacheTtlSeconds", row.get("cache_ttl_seconds"));
        vo.put("fieldMappingJson", row.get("field_mapping_json"));
        vo.put("enabled", isTrue(row.get("enabled")));
        vo.put("version", row.get("version"));
        vo.put("createdBy", row.get("created_by"));
        vo.put("createdAt", row.get("created_at"));
        vo.put("updatedBy", row.get("updated_by"));
        vo.put("updatedAt", row.get("updated_at"));
        return vo;
    }

    private static Map<String, Object> catalogItem(String code, String name, String defaultPath, String method,
                                                    String mapping) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("interfaceCode", code);
        item.put("name", name);
        item.put("defaultPath", defaultPath);
        item.put("httpMethod", method);
        item.put("defaultFieldMapping", mapping);
        return item;
    }

    private static int parseInt(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean isTrue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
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

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}