package com.cxt.api.controller;

import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.common.Result;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.api.service.BpmAuthService;
import com.cxt.util.BusinessException;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmSystemRegisteredVo;
import com.cxt.vo.BpmSystemVo;
import com.cxt.vo.BpmTokenIssuedVo;
import com.cxt.vo.BpmTokenVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * B-01 管理端 Controller 单测：管理员白名单、错误映射、操作参数透传。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmSystemAdminControllerTest {

    private StubAuthService authService;
    private BpmSystemAdminController controller;

    @Before
    public void setUp() {
        authService = new StubAuthService();
        controller = new BpmSystemAdminController(authService);
    }

    @Test
    public void shouldReturn401WhenNotLoggedIn() {
        ResponseEntity<Result<?>> response = controller.listSystems(new MockHttpServletRequest());
        Assert.assertEquals(401, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1002), response.getBody().getCode());
    }

    @Test
    public void shouldReturn403WhenNotAdmin() {
        MockHttpServletRequest req = adminRequest("LISI");
        ResponseEntity<Result<?>> response = controller.listSystems(req);
        Assert.assertEquals(403, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1004), response.getBody().getCode());
        Assert.assertEquals("无权限", response.getBody().getMessage());
        Assert.assertEquals(0, authService.listSystemsCalls);
    }

    @Test
    public void registerSystemShouldReturn200AndPassOperator() {
        BpmSystemRegisterRequest req = new BpmSystemRegisterRequest();
        req.setSystemCode("SYS_A");
        BpmSystemRegisteredVo vo = new BpmSystemRegisteredVo();
        vo.setSystemCode("SYS_A");
        authService.registerResult = vo;

        ResponseEntity<Result<?>> response = controller.registerSystem(req, adminRequest("ADMIN"));

        Assert.assertEquals(200, response.getStatusCodeValue());
        Assert.assertTrue(response.getBody().isSuccess());
        Assert.assertSame(vo, response.getBody().getData());
        Assert.assertSame(req, authService.lastRegister);
        Assert.assertEquals("ADMIN", authService.lastOperator);
    }

    @Test
    public void registerSystemShouldMapBusinessAndUnexpectedErrors() {
        authService.registerError = new BusinessException("业务系统编码已存在");
        ResponseEntity<Result<?>> business = controller.registerSystem(
                new BpmSystemRegisterRequest(), adminRequest("ADMIN"));
        Assert.assertEquals(400, business.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), business.getBody().getCode());
        Assert.assertEquals("业务系统编码已存在", business.getBody().getMessage());

        authService.registerError = new RuntimeException("db down");
        ResponseEntity<Result<?>> unexpected = controller.registerSystem(
                new BpmSystemRegisterRequest(), adminRequest("ADMIN"));
        Assert.assertEquals(500, unexpected.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), unexpected.getBody().getCode());
        Assert.assertEquals("注册业务系统失败", unexpected.getBody().getMessage());
    }

    @Test
    public void listAndIssueAndListTokensShouldDelegate() {
        BpmSystemVo systemVo = new BpmSystemVo();
        systemVo.setSystemCode("SYS_A");
        authService.listSystemsResult = Collections.singletonList(systemVo);
        ResponseEntity<Result<?>> list = controller.listSystems(adminRequest("ADMIN"));
        Assert.assertEquals(200, list.getStatusCodeValue());
        Assert.assertEquals(1, ((List<?>) list.getBody().getData()).size());

        BpmTokenIssueRequest issueReq = new BpmTokenIssueRequest();
        issueReq.setTokenType("STATIC");
        BpmTokenIssuedVo issued = new BpmTokenIssuedVo();
        issued.setTokenId("T1");
        authService.issueResult = issued;
        ResponseEntity<Result<?>> issue = controller.issueToken("SYS_A", issueReq, adminRequest("ADMIN"));
        Assert.assertEquals(200, issue.getStatusCodeValue());
        Assert.assertSame(issued, issue.getBody().getData());
        Assert.assertEquals("SYS_A", authService.lastSystemCode);
        Assert.assertSame(issueReq, authService.lastIssue);
        Assert.assertEquals("ADMIN", authService.lastOperator);

        BpmTokenVo tokenVo = new BpmTokenVo();
        tokenVo.setId("T1");
        authService.listTokensResult = Collections.singletonList(tokenVo);
        ResponseEntity<Result<?>> tokens = controller.listTokens("SYS_A", adminRequest("ADMIN"));
        Assert.assertEquals(200, tokens.getStatusCodeValue());
        Assert.assertEquals(1, ((List<?>) tokens.getBody().getData()).size());
    }

    @Test
    public void issueTokenShouldMapBusinessError() {
        authService.issueError = new BusinessException("业务系统不存在");
        ResponseEntity<Result<?>> response = controller.issueToken(
                "NO_SYS", new BpmTokenIssueRequest(), adminRequest("ADMIN"));
        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals("业务系统不存在", response.getBody().getMessage());
    }

    @Test
    public void rotateAndRevokeShouldDelegateAndHandleFailure() {
        BpmTokenIssuedVo rotated = new BpmTokenIssuedVo();
        rotated.setTokenId("T2");
        authService.rotateResult = rotated;
        ResponseEntity<Result<?>> rotate = controller.rotateToken("T1", adminRequest("ADMIN"));
        Assert.assertEquals(200, rotate.getStatusCodeValue());
        Assert.assertSame(rotated, rotate.getBody().getData());
        Assert.assertEquals("T1", authService.lastTokenId);
        Assert.assertEquals("ADMIN", authService.lastOperator);

        authService.rotateError = new BusinessException("Token 已吊销，无法轮换");
        ResponseEntity<Result<?>> rotateFail = controller.rotateToken("T1", adminRequest("ADMIN"));
        Assert.assertEquals(400, rotateFail.getStatusCodeValue());
        Assert.assertEquals("Token 已吊销，无法轮换", rotateFail.getBody().getMessage());

        authService.revokeResult = true;
        ResponseEntity<Result<?>> revoke = controller.revokeToken("T1", adminRequest("ADMIN"));
        Assert.assertEquals(200, revoke.getStatusCodeValue());
        Assert.assertEquals(Boolean.TRUE, revoke.getBody().getData());

        authService.revokeResult = false;
        ResponseEntity<Result<?>> revokeFail = controller.revokeToken("T1", adminRequest("ADMIN"));
        Assert.assertEquals(400, revokeFail.getStatusCodeValue());
        Assert.assertEquals("Token 不存在或已吊销", revokeFail.getBody().getMessage());
    }

    @Test
    public void listTokensShouldMapBusinessError() {
        authService.listTokensError = new BusinessException("业务系统编码不能为空");
        ResponseEntity<Result<?>> response = controller.listTokens(" ", adminRequest("ADMIN"));
        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals("业务系统编码不能为空", response.getBody().getMessage());
    }

    private static MockHttpServletRequest adminRequest(String username) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginUser", username);
        request.setSession(session);
        return request;
    }

    private static class StubAuthService implements BpmAuthService {
        private BpmSystemRegisteredVo registerResult;
        private RuntimeException registerError;
        private BpmSystemRegisterRequest lastRegister;
        private String lastOperator;
        private String lastSystemCode;
        private String lastTokenId;
        private BpmTokenIssueRequest lastIssue;
        private List<BpmSystemVo> listSystemsResult = new ArrayList<BpmSystemVo>();
        private int listSystemsCalls;
        private BpmTokenIssuedVo issueResult;
        private RuntimeException issueError;
        private List<BpmTokenVo> listTokensResult = new ArrayList<BpmTokenVo>();
        private RuntimeException listTokensError;
        private BpmTokenIssuedVo rotateResult;
        private RuntimeException rotateError;
        private boolean revokeResult;

        @Override
        public BpmSystemRegisteredVo registerSystem(BpmSystemRegisterRequest request, String operator) {
            lastRegister = request;
            lastOperator = operator;
            if (registerError != null) {
                throw registerError;
            }
            return registerResult;
        }

        @Override
        public List<BpmSystemVo> listSystems() {
            listSystemsCalls++;
            return listSystemsResult;
        }

        @Override
        public BpmTokenIssuedVo issueToken(String systemCode, BpmTokenIssueRequest request, String operator) {
            lastSystemCode = systemCode;
            lastIssue = request;
            lastOperator = operator;
            if (issueError != null) {
                throw issueError;
            }
            return issueResult;
        }

        @Override
        public BpmTokenIssuedVo rotateToken(String tokenId, String operator) {
            lastTokenId = tokenId;
            lastOperator = operator;
            if (rotateError != null) {
                throw rotateError;
            }
            return rotateResult;
        }

        @Override
        public boolean revokeToken(String tokenId, String operator) {
            lastTokenId = tokenId;
            lastOperator = operator;
            return revokeResult;
        }

        @Override
        public List<BpmTokenVo> listTokens(String systemCode) {
            lastSystemCode = systemCode;
            if (listTokensError != null) {
                throw listTokensError;
            }
            return listTokensResult;
        }

        @Override
        public BpmAuthTokenVo exchangeToken(BpmTokenExchangeRequest request, String clientIp) {
            throw new UnsupportedOperationException();
        }

        @Override
        public BpmAuthPrincipal authenticate(String rawToken, String expectedSystemCode, String clientIp) {
            throw new UnsupportedOperationException();
        }
    }
}