package com.cxt.api.service.impl;

import com.cxt.api.auth.BpmAuthException;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTokenCrypto;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.api.support.InMemoryBpmAuthMapper;
import com.cxt.api.support.RecordingBpmAuditService;
import com.cxt.entity.BpmApiToken;
import com.cxt.entity.BpmSystem;
import com.cxt.util.BusinessException;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmSystemRegisteredVo;
import com.cxt.vo.BpmSystemVo;
import com.cxt.vo.BpmTokenIssuedVo;
import com.cxt.vo.BpmTokenVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.List;

/**
 * B-01 鉴权与租户服务实现单测。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthServiceImplTest {

    private InMemoryBpmAuthMapper mapper;
    private RecordingBpmAuditService audit;
    private BpmAuthServiceImpl service;

    @Before
    public void setUp() {
        mapper = new InMemoryBpmAuthMapper();
        audit = new RecordingBpmAuditService();
        service = new BpmAuthServiceImpl();
        ReflectionTestUtils.setField(service, "bpmAuthMapper", mapper);
        ReflectionTestUtils.setField(service, "bpmAuditService", audit);
    }

    @Test
    public void registerSystemShouldPersistHashesAndReturnSecretOnce() {
        BpmSystemRegisterRequest req = new BpmSystemRegisterRequest();
        req.setSystemCode("leave-sys");
        req.setSystemName("请假系统");
        req.setContact("张三");

        BpmSystemRegisteredVo vo = service.registerSystem(req, "ADMIN");

        Assert.assertNotNull(vo.getId());
        Assert.assertEquals("leave-sys", vo.getSystemCode());
        Assert.assertEquals("请假系统", vo.getSystemName());
        Assert.assertEquals("leave-sys", vo.getProcessCategory());
        Assert.assertEquals("ENABLED", vo.getStatus());
        Assert.assertTrue(vo.getAppKey().matches("^AK[0-9A-F]{16}$"));
        Assert.assertNotNull(vo.getAppSecret());
        Assert.assertTrue(vo.getAppSecret().length() >= 40);
        Assert.assertEquals("*", vo.getAllowedScopes());
        Assert.assertEquals(Integer.valueOf(60), vo.getTokenTtlMinutes());
        Assert.assertNotNull(vo.getCreatedAt());

        Assert.assertEquals(1, mapper.insertSystemCalls);
        BpmSystem stored = mapper.selectSystemByCode("leave-sys");
        Assert.assertNotNull(stored);
        Assert.assertNotEquals(vo.getAppSecret(), stored.getAppSecretHash());
        Assert.assertTrue(BpmTokenCrypto.verifyAppSecret(vo.getAppSecret(), stored.getAppSecretHash()));
        Assert.assertEquals("ADMIN", stored.getCreatedBy());

        Assert.assertEquals(1, audit.count("SYSTEM_REGISTER", "SUCCESS"));
        Assert.assertEquals("leave-sys", audit.last().getSystemCode());
        Assert.assertFalse(audit.last().getDetail().contains(vo.getAppSecret()));
    }

    @Test
    public void registerSystemShouldValidateDuplicatesAndFields() {
        BpmSystemRegisterRequest req = new BpmSystemRegisterRequest();
        req.setSystemCode("SYS_A");
        req.setSystemName("系统A");
        req.setProcessCategory("CAT_A");
        req.setAllowedScopes(" flow:read , flow:write ");
        req.setTokenTtlMinutes(45);
        req.setIpWhitelist("127.0.0.1,10.0.0.0/8");
        BpmSystemRegisteredVo vo = service.registerSystem(req, " ADMIN ");
        Assert.assertEquals("CAT_A", vo.getProcessCategory());
        Assert.assertEquals("flow:read,flow:write", vo.getAllowedScopes());
        Assert.assertEquals(Integer.valueOf(45), vo.getTokenTtlMinutes());
        Assert.assertEquals("127.0.0.1,10.0.0.0/8", vo.getIpWhitelist());

        try {
            service.registerSystem(req, "ADMIN");
            Assert.fail("重复编码应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("业务系统编码已存在", e.getMessage());
        }
        Assert.assertEquals(1, mapper.insertSystemCalls);

        String[] invalidCodes = {null, "", "x", "bad code", "中文编码", repeat("A", 33)};
        for (String code : invalidCodes) {
            BpmSystemRegisterRequest bad = new BpmSystemRegisterRequest();
            bad.setSystemCode(code);
            bad.setSystemName("名称");
            try {
                service.registerSystem(bad, "ADMIN");
                Assert.fail("非法编码应失败：" + code);
            } catch (BusinessException e) {
                Assert.assertTrue(e.getMessage().contains("业务系统编码"));
            }
        }

        BpmSystemRegisterRequest blankName = new BpmSystemRegisterRequest();
        blankName.setSystemCode("SYS_B");
        blankName.setSystemName(" ");
        try {
            service.registerSystem(blankName, "ADMIN");
            Assert.fail("空名称应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("业务系统名称不能为空", e.getMessage());
        }

        BpmSystemRegisterRequest badTtl = new BpmSystemRegisterRequest();
        badTtl.setSystemCode("SYS_C");
        badTtl.setSystemName("系统C");
        badTtl.setTokenTtlMinutes(0);
        try {
            service.registerSystem(badTtl, "ADMIN");
            Assert.fail("非法 TTL 应失败");
        } catch (BusinessException e) {
            Assert.assertTrue(e.getMessage().contains("Token 有效期"));
        }
        badTtl.setTokenTtlMinutes(43201);
        try {
            service.registerSystem(badTtl, "ADMIN");
            Assert.fail("超上限 TTL 应失败");
        } catch (BusinessException e) {
            Assert.assertTrue(e.getMessage().contains("Token 有效期"));
        }
    }

    @Test
    public void issueTokenShouldSupportStaticAndAccessWithScopesAndExpiry() {
        BpmSystemRegisteredVo registered = register("SYS_TOKEN", "flow:read,flow:write", 30);

        BpmTokenIssuedVo staticToken = service.issueToken("SYS_TOKEN", null, "ADMIN");
        Assert.assertEquals("STATIC", staticToken.getTokenType());
        Assert.assertTrue(staticToken.getToken().startsWith(BpmAuthServiceImpl.TOKEN_PREFIX_STATIC));
        Assert.assertEquals(BpmTokenCrypto.tokenPrefix(staticToken.getToken()), staticToken.getTokenPrefix());
        Assert.assertEquals("flow:read,flow:write", staticToken.getScopes());
        Assert.assertNull(staticToken.getExpiresAt());
        Assert.assertEquals("ACTIVE", staticToken.getStatus());
        Assert.assertEquals(1, mapper.insertTokenCalls);
        BpmApiToken stored = mapper.selectTokenById(staticToken.getTokenId());
        Assert.assertEquals(BpmTokenCrypto.hashToken(staticToken.getToken()), stored.getTokenHash());
        Assert.assertNotEquals(staticToken.getToken(), stored.getTokenHash());
        Assert.assertEquals(1, audit.count("TOKEN_ISSUE", "SUCCESS"));
        Assert.assertNotNull(registered.getAppKey());

        BpmTokenIssuedVo accessToken = service.issueToken("SYS_TOKEN", accessRequest(null, null), "ADMIN");
        Assert.assertEquals("ACCESS", accessToken.getTokenType());
        Assert.assertTrue(accessToken.getToken().startsWith(BpmAuthServiceImpl.TOKEN_PREFIX_ACCESS));
        Assert.assertNotNull(accessToken.getExpiresAt());
        long delta = accessToken.getExpiresAt().getTime() - accessToken.getCreatedAt().getTime();
        Assert.assertEquals(30 * 60L * 1000L, delta);

        BpmTokenIssueRequest narrow = new BpmTokenIssueRequest();
        narrow.setTokenType("STATIC");
        narrow.setScopes(" flow:read ");
        BpmTokenIssuedVo narrowToken = service.issueToken("SYS_TOKEN", narrow, "ADMIN");
        Assert.assertEquals("flow:read", narrowToken.getScopes());

        BpmTokenIssueRequest forbidden = new BpmTokenIssueRequest();
        forbidden.setScopes("flow:read,admin:all");
        try {
            service.issueToken("SYS_TOKEN", forbidden, "ADMIN");
            Assert.fail("越权 scope 应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("权限范围超出业务系统配置", e.getMessage());
        }

        BpmTokenIssueRequest forever = new BpmTokenIssueRequest();
        forever.setTokenType("ACCESS");
        forever.setTtlMinutes(0);
        BpmTokenIssuedVo foreverToken = service.issueToken("SYS_TOKEN", forever, "ADMIN");
        Assert.assertNull(foreverToken.getExpiresAt());

        BpmTokenIssueRequest badType = new BpmTokenIssueRequest();
        badType.setTokenType("BAD");
        try {
            service.issueToken("SYS_TOKEN", badType, "ADMIN");
            Assert.fail("非法 tokenType 应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("Token 类型仅支持 ACCESS 或 STATIC", e.getMessage());
        }

        try {
            service.issueToken("NOT_EXISTS", null, "ADMIN");
            Assert.fail("不存在系统应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("业务系统不存在", e.getMessage());
        }

        mapper.selectSystemByCode("SYS_TOKEN").setStatus("DISABLED");
        try {
            service.issueToken("SYS_TOKEN", null, "ADMIN");
            Assert.fail("停用系统应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("业务系统已停用", e.getMessage());
        }
    }

    @Test
    public void exchangeTokenShouldValidateSecretAndIssueAccessToken() {
        BpmSystemRegisteredVo registered = register("SYS_EX", "flow:read", 45);

        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey(registered.getAppKey());
        req.setAppSecret(registered.getAppSecret());
        BpmAuthTokenVo vo = service.exchangeToken(req, "127.0.0.1");

        Assert.assertEquals("Bearer", vo.getTokenType());
        Assert.assertEquals("SYS_EX", vo.getSystemCode());
        Assert.assertTrue(vo.getAccessToken().startsWith(BpmAuthServiceImpl.TOKEN_PREFIX_ACCESS));
        Assert.assertEquals(Integer.valueOf(45), vo.getExpiresIn());
        Assert.assertEquals("flow:read", vo.getScopes());
        Assert.assertNotNull(vo.getExpiresAt());
        long delta = vo.getExpiresAt().getTime() - System.currentTimeMillis();
        Assert.assertTrue(delta > 44 * 60L * 1000L && delta <= 45 * 60L * 1000L);
        BpmApiToken stored = mapper.selectTokenById(vo.getTokenId());
        Assert.assertEquals("ACCESS", stored.getTokenType());
        Assert.assertEquals(BpmTokenCrypto.hashToken(vo.getAccessToken()), stored.getTokenHash());
        Assert.assertEquals(1, audit.count("TOKEN_EXCHANGE", "SUCCESS"));

        // 兼容 account 字段
        BpmTokenExchangeRequest alias = new BpmTokenExchangeRequest();
        alias.setAccount(registered.getAppKey());
        alias.setAppSecret(registered.getAppSecret());
        Assert.assertNotNull(service.exchangeToken(alias, "127.0.0.1").getAccessToken());

        // 错误 secret
        int before = mapper.tokensById.size();
        BpmTokenExchangeRequest wrong = new BpmTokenExchangeRequest();
        wrong.setAppKey(registered.getAppKey());
        wrong.setAppSecret("wrong-secret");
        try {
            service.exchangeToken(wrong, "10.0.0.1");
            Assert.fail("错误 secret 应失败");
        } catch (BpmAuthException e) {
            Assert.assertEquals("未授权", e.getMessage());
        }
        Assert.assertEquals(before, mapper.tokensById.size());

        // 未知 appKey
        BpmTokenExchangeRequest unknown = new BpmTokenExchangeRequest();
        unknown.setAppKey("AK0000000000000000");
        unknown.setAppSecret("whatever");
        try {
            service.exchangeToken(unknown, "10.0.0.1");
            Assert.fail("未知 appKey 应失败");
        } catch (BpmAuthException e) {
            Assert.assertEquals("未授权", e.getMessage());
        }

        // 缺少凭证
        try {
            service.exchangeToken(new BpmTokenExchangeRequest(), "10.0.0.1");
            Assert.fail("缺少凭证应失败");
        } catch (BpmAuthException e) {
            Assert.assertEquals("未授权", e.getMessage());
        }

        // 停用系统
        mapper.selectSystemByCode("SYS_EX").setStatus("DISABLED");
        try {
            service.exchangeToken(req, "10.0.0.1");
            Assert.fail("停用系统应失败");
        } catch (BpmAuthException e) {
            Assert.assertEquals("未授权", e.getMessage());
        }
        Assert.assertTrue(audit.count("TOKEN_EXCHANGE", "DENIED") >= 4);
        Assert.assertFalse(audit.logs.toString().contains(registered.getAppSecret()));
    }

    @Test
    public void authenticateShouldAcceptActiveTokenAndRejectInvalidStates() {
        BpmSystemRegisteredVo registered = register("SYS_AUTH", "*", 60);
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey(registered.getAppKey());
        req.setAppSecret(registered.getAppSecret());
        BpmAuthTokenVo token = service.exchangeToken(req, "127.0.0.1");

        BpmAuthPrincipal principal = service.authenticate(token.getAccessToken(), null, "127.0.0.1");
        Assert.assertNotNull(principal);
        Assert.assertEquals("SYS_AUTH", principal.getSystemCode());
        Assert.assertEquals(token.getTokenId(), principal.getTokenId());
        Assert.assertEquals("ACCESS", principal.getTokenType());
        Assert.assertEquals("TOKEN", principal.getAuthType());
        Assert.assertTrue(principal.hasScope("*"));
        Assert.assertTrue(principal.hasScope("anything"));
        Assert.assertNotNull(principal.getExpiresAt());
        Assert.assertEquals(1, mapper.updateLastUsedCalls);
        Assert.assertNotNull(mapper.selectTokenById(token.getTokenId()).getLastUsedAt());

        Assert.assertNotNull(service.authenticate(token.getAccessToken(), "sys_auth", "127.0.0.1"));
        Assert.assertNull(service.authenticate(token.getAccessToken(), "OTHER", "127.0.0.1"));
        Assert.assertEquals("SYSTEM_MISMATCH", service.diagnoseFailure(token.getAccessToken(), "OTHER", "127.0.0.1"));
        Assert.assertEquals("INVALID_TOKEN", service.diagnoseFailure("not-a-token", null, "127.0.0.1"));
        Assert.assertNull(service.authenticate("not-a-token", null, "127.0.0.1"));
        Assert.assertNull(service.authenticate(" ", null, "127.0.0.1"));
        Assert.assertNull(service.authenticate(null, null, "127.0.0.1"));

        // 过期
        BpmApiToken stored = mapper.selectTokenById(token.getTokenId());
        stored.setExpiresAt(new Date(System.currentTimeMillis() - 1000L));
        Assert.assertNull(service.authenticate(token.getAccessToken(), null, "127.0.0.1"));
        Assert.assertEquals("TOKEN_EXPIRED", service.diagnoseFailure(token.getAccessToken(), null, "127.0.0.1"));
        stored.setExpiresAt(new Date(System.currentTimeMillis() + 60000L));

        // 系统停用
        mapper.selectSystemByCode("SYS_AUTH").setStatus("DISABLED");
        Assert.assertNull(service.authenticate(token.getAccessToken(), null, "127.0.0.1"));
        Assert.assertEquals("SYSTEM_DISABLED", service.diagnoseFailure(token.getAccessToken(), null, "127.0.0.1"));
        mapper.selectSystemByCode("SYS_AUTH").setStatus("ENABLED");

        // 最近使用时间更新失败不影响鉴权
        mapper.updateLastUsedCalls = 0;
        mapper.throwOnUpdateLastUsed = true;
        Assert.assertNotNull(service.authenticate(token.getAccessToken(), null, "127.0.0.1"));
        Assert.assertEquals(1, mapper.updateLastUsedFailures);
    }

    @Test
    public void rotateTokenShouldRevokeOldAndIssueReplacement() {
        register("SYS_ROT", "flow:read", 30);
        BpmTokenIssuedVo oldToken = service.issueToken("SYS_ROT", null, "ADMIN");

        BpmTokenIssuedVo newToken = service.rotateToken(oldToken.getTokenId(), "ADMIN");

        Assert.assertNotEquals(oldToken.getTokenId(), newToken.getTokenId());
        Assert.assertNotEquals(oldToken.getToken(), newToken.getToken());
        Assert.assertEquals(oldToken.getTokenId(), newToken.getRotatedFrom());
        Assert.assertEquals("STATIC", newToken.getTokenType());
        Assert.assertEquals("flow:read", newToken.getScopes());
        Assert.assertNull(newToken.getExpiresAt());
        Assert.assertEquals("REVOKED", mapper.selectTokenById(oldToken.getTokenId()).getStatus());
        Assert.assertNotNull(mapper.selectTokenById(oldToken.getTokenId()).getRevokedAt());
        Assert.assertNull(service.authenticate(oldToken.getToken(), null, "127.0.0.1"));
        Assert.assertNotNull(service.authenticate(newToken.getToken(), null, "127.0.0.1"));
        Assert.assertEquals(1, audit.count("TOKEN_ROTATE", "SUCCESS"));

        BpmTokenIssueRequest accessReq = accessRequest(25, null);
        BpmTokenIssuedVo access = service.issueToken("SYS_ROT", accessReq, "ADMIN");
        BpmTokenIssuedVo rotatedAccess = service.rotateToken(access.getTokenId(), "ADMIN");
        Assert.assertNotNull(rotatedAccess.getExpiresAt());
        long ttl = rotatedAccess.getExpiresAt().getTime() - rotatedAccess.getCreatedAt().getTime();
        Assert.assertEquals(25 * 60L * 1000L, ttl);

        try {
            service.rotateToken(oldToken.getTokenId(), "ADMIN");
            Assert.fail("已吊销 Token 不能再次轮换");
        } catch (BusinessException e) {
            Assert.assertEquals("Token 已吊销，无法轮换", e.getMessage());
        }
        try {
            service.rotateToken("not-exists", "ADMIN");
            Assert.fail("不存在 Token 应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("Token 不存在", e.getMessage());
        }
    }

    @Test
    public void revokeTokenShouldBeIdempotentAndBlockAuthentication() {
        register("SYS_REV", "*", 60);
        BpmTokenIssuedVo token = service.issueToken("SYS_REV", null, "ADMIN");

        Assert.assertTrue(service.revokeToken(token.getTokenId(), "ADMIN"));
        BpmApiToken stored = mapper.selectTokenById(token.getTokenId());
        Assert.assertEquals("REVOKED", stored.getStatus());
        Assert.assertNotNull(stored.getRevokedAt());
        Assert.assertEquals(1, audit.count("TOKEN_REVOKE", "SUCCESS"));
        Assert.assertNull(service.authenticate(token.getToken(), null, "127.0.0.1"));

        Assert.assertFalse(service.revokeToken(token.getTokenId(), "ADMIN"));
        Assert.assertFalse(service.revokeToken("not-exists", "ADMIN"));
        Assert.assertEquals(1, audit.count("TOKEN_REVOKE", "SUCCESS"));
    }

    @Test
    public void listSystemsAndTokensShouldMapMetadataOnly() {
        register("SYS_LIST", "flow:read,flow:write", 60);
        service.issueToken("SYS_LIST", null, "ADMIN");
        service.issueToken("SYS_LIST", accessRequest(10, null), "ADMIN");

        List<BpmSystemVo> systems = service.listSystems();
        Assert.assertEquals(1, systems.size());
        Assert.assertEquals("SYS_LIST", systems.get(0).getSystemCode());
        Assert.assertEquals("SYS_LIST", systems.get(0).getProcessCategory());
        Assert.assertNotNull(systems.get(0).getCreatedAt());

        List<BpmTokenVo> tokens = service.listTokens("SYS_LIST");
        Assert.assertEquals(2, tokens.size());
        for (BpmTokenVo vo : tokens) {
            Assert.assertEquals("SYS_LIST", vo.getSystemCode());
            Assert.assertNotNull(vo.getTokenPrefix());
            Assert.assertNotNull(vo.getId());
        }
        Assert.assertTrue(service.listTokens("SYS_NONE").isEmpty());

        try {
            service.listTokens(" ");
            Assert.fail("空系统编码应失败");
        } catch (BusinessException e) {
            Assert.assertEquals("业务系统编码不能为空", e.getMessage());
        }
    }

    private BpmSystemRegisteredVo register(String code, String scopes, int ttl) {
        BpmSystemRegisterRequest req = new BpmSystemRegisterRequest();
        req.setSystemCode(code);
        req.setSystemName("测试系统-" + code);
        req.setAllowedScopes(scopes);
        req.setTokenTtlMinutes(ttl);
        return service.registerSystem(req, "ADMIN");
    }

    private static BpmTokenIssueRequest accessRequest(Integer ttl, String scopes) {
        BpmTokenIssueRequest req = new BpmTokenIssueRequest();
        req.setTokenType("ACCESS");
        req.setTtlMinutes(ttl);
        req.setScopes(scopes);
        return req;
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(s);
        }
        return sb.toString();
    }
}