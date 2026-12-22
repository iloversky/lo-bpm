package com.cxt.api.identity;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.api.service.BpmIdentityConfigService;
import com.cxt.entity.BpmIdentityConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * B-02 外部身份接口 HTTP 适配器（JDK HttpURLConnection，无额外 HTTP 依赖）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
public class HttpBpmIdentityProvider implements BpmIdentityProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(HttpBpmIdentityProvider.class);

    private final BpmIdentityConfigService configService;
    private final BpmIdentityProperties properties;

    @Autowired
    public HttpBpmIdentityProvider(BpmIdentityConfigService configService, BpmIdentityProperties properties) {
        this.configService = configService;
        this.properties = properties;
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryUsers(String systemCode, BpmIdentityModels.UserQuery query) {
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        JSONObject root = (JSONObject) post(config, path(config, "userQuery", properties.getUserQueryPath()), query, false);
        return parsePage(root == null ? null : root.get("data"));
    }

    @Override
    public BpmIdentityModels.User getUser(String systemCode, String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "userId 不能为空");
        }
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        String path = path(config, "userGet", properties.getUserGetPath()).replace("{userId}", urlEncode(userId));
        Object data = post(config, path, null, true);
        return parseUser(data instanceof JSONObject ? (JSONObject) data : null);
    }

    @Override
    public List<BpmIdentityModels.OrgNode> queryOrgTree(String systemCode, BpmIdentityModels.OrgUsersQuery ignored) {
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        Object data = post(config, path(config, "orgTree", properties.getOrgTreePath()), new JSONObject(), true);
        return parseOrgNodes(data);
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryOrgUsers(String systemCode, BpmIdentityModels.OrgUsersQuery query) {
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        Object data = post(config, path(config, "orgUsers", properties.getOrgUsersPath()), query, true);
        return parsePage(data);
    }

    @Override
    public BpmIdentityModels.PageResult<BpmIdentityModels.User> queryRoleUsers(String systemCode, BpmIdentityModels.RoleUsersQuery query) {
        if (query == null || query.roleCode == null || query.roleCode.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "roleCode 不能为空");
        }
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        Object data = post(config, path(config, "roleUsers", properties.getRoleUsersPath()), query, true);
        return parsePage(data);
    }

    @Override
    public List<BpmIdentityModels.User> queryUserLeaders(String systemCode, BpmIdentityModels.UserLeadersQuery query) {
        if (query == null || query.userId == null || query.userId.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "userId 不能为空");
        }
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        Object data = post(config, path(config, "userLeaders", properties.getUserLeadersPath()), query, true);
        return parseUsers(data);
    }

    @Override
    public List<BpmIdentityModels.User> queryOrgLeaders(String systemCode, BpmIdentityModels.OrgLeadersQuery query) {
        if (query == null || query.orgId == null || query.orgId.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "orgId 不能为空");
        }
        BpmIdentityConfig config = configService.resolveConfig(systemCode);
        Object data = post(config, path(config, "orgLeaders", properties.getOrgLeadersPath()), query, true);
        return parseUsers(data);
    }

    private String path(BpmIdentityConfig config, String key, String defaultValue) {
        String configured = null;
        if (config.getPathsJson() != null && !config.getPathsJson().trim().isEmpty()) {
            try {
                JSONObject json = JSON.parseObject(config.getPathsJson());
                configured = json == null ? null : json.getString(key);
            } catch (Exception e) {
                throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "pathsJson 格式非法", e);
            }
        }
        String path = configured == null || configured.trim().isEmpty() ? defaultValue : configured.trim();
        if (path == null || path.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "接口路径未配置：" + key);
        }
        return path.trim();
    }

    private Object post(BpmIdentityConfig config, String path, Object body, boolean unwrapData) {
        String url = path.startsWith("http://") || path.startsWith("https://") ? path : config.getBaseUrl() + path;
        String bodyJson = body == null ? "" : JSON.toJSONString(body);
        int retries = config.intValue(config.getRetryCount(), 1);
        BpmIdentityException last = null;
        for (int attempt = 0; attempt <= retries; attempt++) {
            HttpURLConnection connection = null;
            try {
                connection = open(url, body == null ? "GET" : "POST", bodyJson, path, config);
                int status = connection.getResponseCode();
                String response = read(status >= 200 && status < 300
                        ? connection.getInputStream() : connection.getErrorStream());
                if (status >= 500) {
                    last = new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR,
                            "外部身份接口 HTTP " + status);
                    if (attempt < retries) {
                        continue;
                    }
                    throw last;
                }
                if (status < 200 || status >= 300) {
                    throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR,
                            "外部身份接口 HTTP " + status + "：" + abbreviate(response));
                }
                JSONObject root;
                try {
                    root = JSON.parseObject(response);
                } catch (Exception e) {
                    throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR,
                            "外部身份接口响应不是合法 JSON", e);
                }
                if (root == null) {
                    throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR, "外部身份接口响应为空");
                }
                Integer code = root.getInteger("code");
                if (code != null && code != 0 && code != 200) {
                    throw new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR,
                            "外部身份接口返回 code=" + code + ", message=" + root.getString("message"));
                }
                return unwrapData ? root.get("data") : root;
            } catch (BpmIdentityException e) {
                if (BpmIdentityException.CODE_REMOTE_ERROR != e.getCode() || attempt >= retries) {
                    throw e;
                }
                last = e;
            } catch (IOException e) {
                last = new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR,
                        "外部身份接口调用失败：" + e.getClass().getSimpleName() + " " + e.getMessage(), e);
                if (attempt >= retries) {
                    throw last;
                }
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        throw last == null ? new BpmIdentityException(BpmIdentityException.CODE_REMOTE_ERROR, "外部身份接口调用失败") : last;
    }

    private HttpURLConnection open(String url, String method, String body, String path, BpmIdentityConfig config) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(config.intValue(config.getConnectTimeoutMs(), 3000));
        connection.setReadTimeout(config.intValue(config.getReadTimeoutMs(), 5000));
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json");
        if (!body.isEmpty()) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        }
        applyAuth(connection, method, path, body, config);
        if (!body.isEmpty()) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            OutputStream out = connection.getOutputStream();
            try {
                out.write(bytes);
                out.flush();
            } finally {
                out.close();
            }
        }
        return connection;
    }

    private void applyAuth(HttpURLConnection connection, String method, String path, String body, BpmIdentityConfig config) {
        String authType = config.getAuthType() == null ? BpmIdentityConstants.AUTH_NONE : config.getAuthType().toUpperCase();
        String secret = config.getAuthSecret() == null ? "" : config.getAuthSecret();
        if (BpmIdentityConstants.AUTH_BASIC.equals(authType)) {
            String user = config.getAuthUsername() == null ? "" : config.getAuthUsername();
            String token = Base64.getEncoder().encodeToString((user + ":" + secret).getBytes(StandardCharsets.UTF_8));
            connection.setRequestProperty("Authorization", "Basic " + token);
        } else if (BpmIdentityConstants.AUTH_BEARER.equals(authType)) {
            connection.setRequestProperty("Authorization", "Bearer " + secret);
        } else if (BpmIdentityConstants.AUTH_AK_SK.equals(authType) || BpmIdentityConstants.AUTH_HMAC.equals(authType)) {
            String ak = config.getAccessKey() == null ? "" : config.getAccessKey();
            String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
            String nonce = UUID.randomUUID().toString().replace("-", "");
            String canonical = ak + "\n" + method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + body;
            String signature = hmacSha256Hex(secret, canonical);
            connection.setRequestProperty("X-BPM-Access-Key", ak);
            connection.setRequestProperty("X-BPM-Timestamp", timestamp);
            connection.setRequestProperty("X-BPM-Nonce", nonce);
            connection.setRequestProperty("X-BPM-Signature", signature);
            if (BpmIdentityConstants.AUTH_AK_SK.equals(authType)) {
                connection.setRequestProperty("X-BPM-AK", ak);
            }
        }
    }

    private String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private BpmIdentityModels.PageResult<BpmIdentityModels.User> parsePage(Object data) {
        BpmIdentityModels.PageResult<BpmIdentityModels.User> page = new BpmIdentityModels.PageResult<BpmIdentityModels.User>();
        if (data == null) {
            return page;
        }
        if (data instanceof JSONObject) {
            JSONObject obj = (JSONObject) data;
            page.records = parseUsers(firstNonNull(obj.get("records"), obj.get("list"), obj.get("items"), obj.get("users")));
            page.pageNo = obj.getInteger("pageNo");
            page.pageSize = obj.getInteger("pageSize");
            page.total = obj.getLong("total");
            if (page.total == null) {
                page.total = (long) page.records.size();
            }
            return page;
        }
        page.records = parseUsers(data);
        page.total = (long) page.records.size();
        return page;
    }

    private Object firstNonNull(Object... values) {
        for (Object v : values) {
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private List<BpmIdentityModels.User> parseUsers(Object data) {
        List<BpmIdentityModels.User> users = new ArrayList<BpmIdentityModels.User>();
        if (data == null) {
            return users;
        }
        if (data instanceof JSONArray) {
            for (Object item : (JSONArray) data) {
                if (item instanceof JSONObject) {
                    users.add(parseUser((JSONObject) item));
                } else if (item instanceof String) {
                    String s = ((String) item).trim();
                    if (!s.isEmpty()) {
                        users.add(new BpmIdentityModels.User(s, s, s));
                    }
                }
            }
        } else if (data instanceof JSONObject) {
            JSONObject obj = (JSONObject) data;
            Object nested = firstNonNull(obj.get("records"), obj.get("list"), obj.get("items"), obj.get("users"));
            if (nested != null) {
                return parseUsers(nested);
            }
            BpmIdentityModels.User user = parseUser(obj);
            if (user.userId != null || user.userName != null) {
                users.add(user);
            }
        }
        return users;
    }

    private BpmIdentityModels.User parseUser(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        BpmIdentityModels.User user = new BpmIdentityModels.User();
        user.userId = firstString(obj, "userId", "id", "username", "userName", "account");
        user.userName = firstString(obj, "userName", "username", "loginName", "account", "userId", "id");
        user.displayName = firstString(obj, "displayName", "name", "realName", "fullName", "userName");
        user.deptId = firstString(obj, "deptId", "orgId", "departmentId");
        user.deptName = firstString(obj, "deptName", "orgName", "departmentName");
        user.email = firstString(obj, "email", "mail");
        user.mobile = firstString(obj, "mobile", "phone", "telephone");
        user.title = firstString(obj, "title", "position");
        if (obj.containsKey("active")) {
            user.active = obj.getBoolean("active");
        }
        if (user.userId == null) {
            user.userId = user.userName;
        }
        if (user.userName == null) {
            user.userName = user.userId;
        }
        if (user.displayName == null) {
            user.displayName = user.userName;
        }
        return user;
    }

    private String firstString(JSONObject obj, String... keys) {
        for (String key : keys) {
            Object value = obj.get(key);
            if (value != null && !String.valueOf(value).trim().isEmpty()) {
                return String.valueOf(value).trim();
            }
        }
        return null;
    }

    private List<BpmIdentityModels.OrgNode> parseOrgNodes(Object data) {
        List<BpmIdentityModels.OrgNode> nodes = new ArrayList<BpmIdentityModels.OrgNode>();
        if (data instanceof JSONObject) {
            Object nested = ((JSONObject) data).get("records");
            if (nested == null) {
                nested = ((JSONObject) data).get("list");
            }
            if (nested == null) {
                nested = ((JSONObject) data).get("orgs");
            }
            if (nested == null) {
                nested = ((JSONObject) data).get("tree");
            }
            if (nested != null) {
                return parseOrgNodes(nested);
            }
            BpmIdentityModels.OrgNode node = parseOrgNode((JSONObject) data);
            if (node != null) {
                nodes.add(node);
            }
            return nodes;
        }
        if (data instanceof JSONArray) {
            for (Object item : (JSONArray) data) {
                if (item instanceof JSONObject) {
                    BpmIdentityModels.OrgNode node = parseOrgNode((JSONObject) item);
                    if (node != null) {
                        nodes.add(node);
                    }
                }
            }
        }
        return nodes;
    }

    private BpmIdentityModels.OrgNode parseOrgNode(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        BpmIdentityModels.OrgNode node = new BpmIdentityModels.OrgNode();
        node.orgId = firstString(obj, "orgId", "id", "code");
        node.orgCode = firstString(obj, "orgCode", "code", "orgId", "id");
        node.orgName = firstString(obj, "orgName", "name", "title");
        node.parentId = firstString(obj, "parentId", "parentCode", "pid");
        node.level = obj.getInteger("level");
        Object children = firstNonNull(obj.get("children"), obj.get("nodes"), obj.get("list"));
        if (children != null) {
            node.children = parseOrgNodes(children);
        }
        return node;
    }

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return value;
        }
    }

    private static String hmacSha256Hex(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return toHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR, "请求签名失败", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    private static String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 300 ? text.substring(0, 300) : text;
    }
}