package com.cxt.api.identity;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.api.support.FakeBpmIdentityConfigService;
import com.cxt.entity.BpmIdentityConfig;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * B-02 外部身份接口契约测试：使用本地 HttpServer 模拟业务系统实现规范。
 */
public class HttpBpmIdentityProviderTest {

    private HttpServer server;
    private int port;
    private FakeBpmIdentityConfigService configService;
    private HttpBpmIdentityProvider provider;
    private final List<Recorded> requests = new CopyOnWriteArrayList<Recorded>();
    private final AtomicInteger roleCalls = new AtomicInteger();
    private volatile int roleFailTimes;
    private volatile int slowMillis;

    private static final class Recorded {
        String method;
        String path;
        String body;
        Headers headers;
    }

    @Before
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                Recorded rec = new Recorded();
                rec.method = exchange.getRequestMethod();
                rec.path = exchange.getRequestURI().getRawPath();
                rec.headers = exchange.getRequestHeaders();
                rec.body = readBody(exchange.getRequestBody());
                requests.add(rec);
                if (slowMillis > 0) {
                    try {
                        Thread.sleep(slowMillis);
                    } catch (InterruptedException ignored) {
                    }
                }
                String path = rec.path;
                if ("/identity/users/query".equals(path)) {
                    respond(exchange, 200, "{\"code\":0,\"message\":\"ok\",\"data\":{\"records\":[{\"userId\":\"u1\",\"userName\":\"zhangsan\",\"displayName\":\"张三\",\"deptId\":\"d1\"},{\"id\":\"u2\",\"username\":\"lisi\"}],\"pageNo\":1,\"pageSize\":20,\"total\":2}}");
                } else if (path.startsWith("/identity/users/leaders")) {
                    respond(exchange, 200, "{\"code\":0,\"data\":[{\"userId\":\"boss1\",\"userName\":\"boss1\",\"name\":\"领导一\"}]}");
                } else if (path.startsWith("/identity/users/")) {
                    respond(exchange, 200, "{\"code\":0,\"data\":{\"id\":\"u1\",\"username\":\"zhangsan\",\"name\":\"张三\",\"orgId\":\"d1\",\"mail\":\"z@example.com\",\"phone\":\"13800000000\"}}");
                } else if ("/identity/org/tree".equals(path)) {
                    respond(exchange, 200, "{\"code\":0,\"data\":[{\"orgId\":\"root\",\"orgName\":\"总部\",\"children\":[{\"id\":\"d1\",\"name\":\"研发部\",\"parentId\":\"root\"}]}]}");
                } else if ("/identity/org/users".equals(path)) {
                    respond(exchange, 200, "{\"code\":0,\"data\":{\"list\":[{\"userId\":\"u1\",\"userName\":\"zhangsan\"}],\"total\":1}}");
                } else if ("/identity/roles/users".equals(path)) {
                    int n = roleCalls.incrementAndGet();
                    if (n <= roleFailTimes) {
                        respond(exchange, 500, "server error");
                    } else if (roleFailTimes == -1) {
                        respond(exchange, 200, "{\"code\":400,\"message\":\"role not found\"}");
                    } else {
                        respond(exchange, 200, "{\"code\":0,\"data\":[{\"userId\":\"r1\",\"userName\":\"roleUser\",\"active\":true}]}");
                    }
                } else if ("/identity/org/leaders".equals(path)) {
                    respond(exchange, 200, "{\"code\":0,\"data\":[{\"userId\":\"orgboss\",\"userName\":\"orgboss\"}]}");
                } else {
                    respond(exchange, 404, "not found");
                }
            }
        });
        server.start();
        port = server.getAddress().getPort();
        configService = new FakeBpmIdentityConfigService();
        BpmIdentityConfig config = configService.simple("S1");
        config.setBaseUrl("http://127.0.0.1:" + port);
        provider = new HttpBpmIdentityProvider(configService, new BpmIdentityProperties());
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    @Test
    public void queriesUsersWithPagingContract() {
        BpmIdentityModels.UserQuery query = new BpmIdentityModels.UserQuery();
        query.keyword = "zhang";
        BpmIdentityModels.PageResult<BpmIdentityModels.User> page = provider.queryUsers("S1", query);
        Assert.assertEquals(2, page.records.size());
        Assert.assertEquals(Long.valueOf(2L), page.total);
        Assert.assertEquals("u1", page.records.get(0).userId);
        Assert.assertEquals("张三", page.records.get(0).displayName);
        Assert.assertEquals("u2", page.records.get(1).userId);
        Assert.assertEquals("POST", requests.get(0).method);
        Assert.assertEquals("/identity/users/query", requests.get(0).path);
        Assert.assertTrue(requests.get(0).body.contains("\"keyword\":\"zhang\""));
    }

    @Test
    public void getsUserByEncodedPathAndMapsAliases() {
        BpmIdentityModels.User user = provider.getUser("S1", "u 1");
        Assert.assertEquals("u1", user.userId);
        Assert.assertEquals("zhangsan", user.userName);
        Assert.assertEquals("张三", user.displayName);
        Assert.assertEquals("d1", user.deptId);
        Assert.assertEquals("z@example.com", user.email);
        Assert.assertEquals("GET", requests.get(0).method);
        Assert.assertEquals("/identity/users/u%201", requests.get(0).path);
    }

    @Test
    public void queriesOrgTreeOrgUsersRoleUsersAndLeaders() {
        List<BpmIdentityModels.OrgNode> tree = provider.queryOrgTree("S1", new BpmIdentityModels.OrgUsersQuery());
        Assert.assertEquals(1, tree.size());
        Assert.assertEquals("root", tree.get(0).orgId);
        Assert.assertEquals(1, tree.get(0).children.size());
        Assert.assertEquals("研发部", tree.get(0).children.get(0).orgName);

        BpmIdentityModels.OrgUsersQuery ouq = new BpmIdentityModels.OrgUsersQuery();
        ouq.orgId = "d1";
        Assert.assertEquals("u1", provider.queryOrgUsers("S1", ouq).records.get(0).userId);

        BpmIdentityModels.RoleUsersQuery rq = new BpmIdentityModels.RoleUsersQuery();
        rq.roleCode = "R1";
        Assert.assertEquals("r1", provider.queryRoleUsers("S1", rq).records.get(0).userId);

        BpmIdentityModels.UserLeadersQuery ulq = new BpmIdentityModels.UserLeadersQuery();
        ulq.userId = "u1";
        ulq.level = 2;
        Assert.assertEquals("boss1", provider.queryUserLeaders("S1", ulq).get(0).userId);

        BpmIdentityModels.OrgLeadersQuery olq = new BpmIdentityModels.OrgLeadersQuery();
        olq.orgId = "d1";
        Assert.assertEquals("orgboss", provider.queryOrgLeaders("S1", olq).get(0).userId);
    }

    @Test
    public void appliesBasicAndBearerAuthHeaders() {
        BpmIdentityConfig config = configService.configs.get("S1");
        config.setAuthType("BASIC");
        config.setAuthUsername("api-user");
        config.setAuthSecret("api-pass");
        provider.queryOrgTree("S1", null);
        Assert.assertEquals("Basic " + java.util.Base64.getEncoder().encodeToString("api-user:api-pass".getBytes(StandardCharsets.UTF_8)),
                requests.get(0).headers.getFirst("Authorization"));

        config.setAuthType("BEARER");
        config.setAuthSecret("bearer-token");
        provider.queryOrgTree("S1", null);
        Assert.assertEquals("Bearer bearer-token", requests.get(1).headers.getFirst("Authorization"));
    }

    @Test
    public void appliesAkSkSignaturePerSpec() throws Exception {
        BpmIdentityConfig config = configService.configs.get("S1");
        config.setAuthType("AK_SK");
        config.setAccessKey("AK123");
        config.setAuthSecret("SECRET456");
        BpmIdentityModels.RoleUsersQuery rq = new BpmIdentityModels.RoleUsersQuery();
        rq.roleCode = "R1";
        provider.queryRoleUsers("S1", rq);
        Recorded rec = requests.get(0);
        Assert.assertEquals("AK123", rec.headers.getFirst("X-BPM-Access-Key"));
        Assert.assertEquals("AK123", rec.headers.getFirst("X-BPM-AK"));
        String ts = rec.headers.getFirst("X-BPM-Timestamp");
        String nonce = rec.headers.getFirst("X-BPM-Nonce");
        Assert.assertNotNull(ts);
        Assert.assertNotNull(nonce);
        String canonical = "AK123\nPOST\n/identity/roles/users\n" + ts + "\n" + nonce + "\n" + rec.body;
        Assert.assertEquals(hmac("SECRET456", canonical), rec.headers.getFirst("X-BPM-Signature"));

        config.setAuthType("HMAC");
        provider.queryRoleUsers("S1", rq);
        Assert.assertNull(requests.get(1).headers.getFirst("X-BPM-AK"));
        Assert.assertNotNull(requests.get(1).headers.getFirst("X-BPM-Signature"));
    }

    @Test
    public void mapsBusinessErrorCodeAndRetriesHttp5xx() {
        roleFailTimes = -1;
        BpmIdentityModels.RoleUsersQuery rq = new BpmIdentityModels.RoleUsersQuery();
        rq.roleCode = "R1";
        try {
            provider.queryRoleUsers("S1", rq);
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_REMOTE_ERROR, e.getCode());
            Assert.assertTrue(e.getMessage().contains("code=400"));
        }
        Assert.assertEquals(1, roleCalls.get());

        roleFailTimes = 1;
        roleCalls.set(0);
        configService.configs.get("S1").setRetryCount(1);
        List<BpmIdentityModels.User> users = provider.queryRoleUsers("S1", rq).records;
        Assert.assertEquals("r1", users.get(0).userId);
        Assert.assertEquals(2, roleCalls.get());
    }

    @Test
    public void timeoutFailsWithRemoteError() {
        slowMillis = 500;
        configService.configs.get("S1").setReadTimeoutMs(100);
        configService.configs.get("S1").setRetryCount(0);
        long start = System.currentTimeMillis();
        try {
            provider.queryOrgTree("S1", null);
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_REMOTE_ERROR, e.getCode());
        }
        Assert.assertTrue(System.currentTimeMillis() - start < 1000);
    }

    @Test
    public void supportsPerSystemPathOverride() {
        BpmIdentityConfig config = configService.configs.get("S1");
        JSONObject paths = new JSONObject();
        paths.put("orgTree", "/identity/org/tree");
        config.setPathsJson(paths.toJSONString());
        provider.queryOrgTree("S1", null);
        Assert.assertEquals("/identity/org/tree", requests.get(0).path);
    }

    private static String hmac(String secret, String content) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] bytes = mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }
}