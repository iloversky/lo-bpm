package com.cxt.api.identity;

import com.cxt.api.support.FakeBpmIdentityConfigService;
import com.cxt.api.support.FakeBpmIdentityProvider;
import com.cxt.api.support.RecordingIdentityLogService;
import com.cxt.entity.BpmIdentityConfig;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * B-02 参与者解析管线测试。
 */
public class BpmParticipantResolverTest {

    private FakeBpmIdentityProvider provider;
    private FakeBpmIdentityConfigService configService;
    private RecordingIdentityLogService logService;
    private BpmParticipantResolver resolver;

    @Before
    public void setUp() {
        provider = new FakeBpmIdentityProvider();
        configService = new FakeBpmIdentityConfigService();
        configService.simple("S1");
        logService = new RecordingIdentityLogService();
        resolver = new BpmParticipantResolver(provider, configService, logService);
    }

    private ParticipantResolveRequest req(String expression) {
        return new ParticipantResolveRequest(expression, "starter", new HashMap<String, Object>());
    }

    @Test
    public void resolvesUserAndUsesPositiveCache() {
        provider.addUser("u1");
        ParticipantResolveResult r1 = resolver.resolve("S1", req("user:u1"));
        Assert.assertEquals(1, r1.users.size());
        Assert.assertEquals("u1", r1.users.get(0).userId);
        Assert.assertFalse(r1.cacheHit);
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("getUser:u1"));

        ParticipantResolveResult r2 = resolver.resolve("S1", req("user:u1"));
        Assert.assertEquals(1, r2.users.size());
        Assert.assertTrue(r2.cacheHit);
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("getUser:u1"));
        Assert.assertEquals(2, logService.logs.size());
        Assert.assertEquals(Integer.valueOf(1), logService.logs.get(1).getCacheHit());
    }

    @Test
    public void resolvesRoleAndDedupesInactiveAndDuplicates() {
        FakeBpmIdentityProvider.user("a");
        provider.roleUsers.put("R1", new ArrayList<BpmIdentityModels.User>(Arrays.asList(
                FakeBpmIdentityProvider.user("a"),
                FakeBpmIdentityProvider.user("a"),
                FakeBpmIdentityProvider.user("b"),
                inactive("c")
        )));
        ParticipantResolveResult r = resolver.resolve("S1", req("role:R1"));
        Assert.assertEquals(2, r.users.size());
        Assert.assertEquals("a", r.users.get(0).userId);
        Assert.assertEquals("b", r.users.get(1).userId);
        Assert.assertEquals("ROLE", r.resolveType);
    }

    private BpmIdentityModels.User inactive(String id) {
        BpmIdentityModels.User u = FakeBpmIdentityProvider.user(id);
        u.active = Boolean.FALSE;
        return u;
    }

    @Test
    public void resolvesDeptLeaderOrgLeaderAndInitiatorLeader() {
        provider.userLeaders.put("u1", Collections.singletonList(FakeBpmIdentityProvider.user("boss1")));
        provider.userLeaders.put("starter", Collections.singletonList(FakeBpmIdentityProvider.user("boss0")));
        provider.orgLeaders.put("org1", Collections.singletonList(FakeBpmIdentityProvider.user("orgboss")));

        Assert.assertEquals("boss1", resolver.resolve("S1", req("deptLeader:u1")).users.get(0).userId);
        Assert.assertEquals("orgboss", resolver.resolve("S1", req("orgLeader:org1:2")).users.get(0).userId);
        Assert.assertEquals("boss0", resolver.resolve("S1", req("initiatorLeader")).users.get(0).userId);
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("queryUserLeaders:u1:1"));
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("queryOrgLeaders:org1:2"));
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("queryUserLeaders:starter:1"));
    }

    @Test
    public void resolvesExpressionVariableWithMixedTypedItemsAndDedupes() {
        provider.addUser("u1");
        provider.roleUsers.put("R1", Collections.singletonList(FakeBpmIdentityProvider.user("u2")));
        Map<String, Object> vars = new HashMap<String, Object>();
        vars.put("approvers", Arrays.asList("user:u1", "role:R1", "u2"));
        ParticipantResolveRequest request = new ParticipantResolveRequest("${approvers}", "starter", vars);
        ParticipantResolveResult r = resolver.resolve("S1", request);
        Assert.assertEquals(2, r.users.size());
        Assert.assertEquals("u1", r.users.get(0).userId);
        Assert.assertEquals("u2", r.users.get(1).userId);
        Assert.assertEquals("USER", r.resolveType);
    }

    @Test
    public void resolvesInitiatorExpressionAndCommaSeparatedUsers() {
        provider.addUser("starter");
        provider.addUser("u2");
        ParticipantResolveRequest request = req("${initiator}");
        request.variables.put("ignored", "x");
        ParticipantResolveResult r = resolver.resolve("S1", request);
        Assert.assertEquals(1, r.users.size());
        Assert.assertEquals("starter", r.users.get(0).userId);

        ParticipantResolveResult r2 = resolver.resolve("S1", req("user:starter,u2"));
        Assert.assertEquals(2, r2.users.size());
    }

    @Test
    public void missingVariableAndInvalidExpressionsFail() {
        assertCode(3001, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("${missing}"));
            }
        });
        assertCode(3001, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("unknown:x"));
            }
        });
        assertCode(3001, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("role:"));
            }
        });
        assertCode(3001, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("deptLeader:u1:abc"));
            }
        });
    }

    @Test
    public void resolvesCustomParser() {
        resolver.setCustomParsers(Collections.<BpmCustomParticipantParser>singletonList(new BpmCustomParticipantParser() {
            @Override
            public String name() {
                return "projectOwner";
            }

            @Override
            public List<BpmIdentityModels.User> resolve(String systemCode, String parameter, ParticipantResolveRequest request) {
                return Collections.singletonList(new BpmIdentityModels.User("owner-" + parameter, "owner", "负责人"));
            }
        }));
        ParticipantResolveResult r = resolver.resolve("S1", req("custom:projectOwner:P9"));
        Assert.assertEquals(1, r.users.size());
        Assert.assertEquals("owner-P9", r.users.get(0).userId);
        assertCode(3001, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("custom:unknown:P9"));
            }
        });
    }

    @Test
    public void emptyResultSupportsFailAutoPassAndAdminFallback() {
        assertCode(3005, new Runnable() {
            @Override
            public void run() {
                resolver.resolve("S1", req("role:none"));
            }
        });
        ParticipantResolveRequest autoReq = req("role:none");
        autoReq.emptyPolicy = "AUTO_PASS";
        ParticipantResolveResult auto = resolver.resolve("S1", autoReq);
        Assert.assertTrue(auto.autoPass);
        Assert.assertTrue(auto.users.isEmpty());
        Assert.assertEquals("AUTO_PASS", auto.emptyPolicy);

        ParticipantResolveRequest adminReq = req("role:none");
        adminReq.emptyPolicy = "ADMIN_FALLBACK";
        adminReq.fallbackAdmin = "ADMIN";
        ParticipantResolveResult admin = resolver.resolve("S1", adminReq);
        Assert.assertEquals(1, admin.users.size());
        Assert.assertEquals("ADMIN", admin.users.get(0).userId);
        Assert.assertFalse(admin.autoPass);
    }

    @Test
    public void providerFailureDegradesByEmptyPolicyAndCachesNegative() {
        provider.failRoleUsers = true;
        ParticipantResolveRequest request = req("role:R1");
        request.emptyPolicy = "ADMIN_FALLBACK";
        request.fallbackAdmin = "ADMIN";
        ParticipantResolveResult r = resolver.resolve("S1", request);
        Assert.assertTrue(r.degraded);
        Assert.assertEquals("ADMIN", r.users.get(0).userId);
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("queryRoleUsers:R1"));

        ParticipantResolveResult r2 = resolver.resolve("S1", request);
        Assert.assertTrue(r2.degraded);
        Assert.assertTrue(r2.message.contains("负缓存"));
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("queryRoleUsers:R1"));
    }

    @Test
    public void providerFailureWithFailPolicyThrowsRemoteError() {
        provider.failGetUser = true;
        try {
            resolver.resolve("S1", req("user:u1"));
            Assert.fail("should throw");
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_REMOTE_ERROR, e.getCode());
        }
        BpmIdentityResolveLogView view = new BpmIdentityResolveLogView(logService);
        Assert.assertEquals(1, logService.logs.size());
        Assert.assertEquals(Integer.valueOf(0), logService.logs.get(0).getSuccess());
    }

    @Test
    public void circuitOpensAfterThresholdAndSkipsProvider() {
        BpmIdentityConfig config = configService.configs.get("S1");
        config.setEmptyPolicy("AUTO_PASS");
        config.setFailureThreshold(2);
        provider.failGetUser = true;
        Assert.assertTrue(resolver.resolve("S1", req("user:u1")).degraded);
        Assert.assertTrue(resolver.resolve("S1", req("user:u2")).degraded);
        ParticipantResolveResult third = resolver.resolve("S1", req("user:u3"));
        Assert.assertTrue(third.degraded);
        Assert.assertTrue(third.message.contains("熔断中"));
        Assert.assertNull(provider.calls.get("getUser:u3"));
    }

    @Test
    public void configChangeRebuildsCache() {
        provider.addUser("u1");
        resolver.resolve("S1", req("user:u1"));
        Assert.assertEquals(Integer.valueOf(1), provider.calls.get("getUser:u1"));
        BpmIdentityConfig config = configService.configs.get("S1");
        config.setVersion(2);
        resolver.resolve("S1", req("user:u1"));
        Assert.assertEquals(Integer.valueOf(2), provider.calls.get("getUser:u1"));
    }

    private void assertCode(int code, Runnable action) {
        try {
            action.run();
            Assert.fail("should throw code " + code);
        } catch (BpmIdentityException e) {
            Assert.assertEquals(code, e.getCode());
        }
    }

    private static final class BpmIdentityResolveLogView {
        private BpmIdentityResolveLogView(RecordingIdentityLogService logs) {
            Assert.assertNotNull(logs);
        }
    }
}