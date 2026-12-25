package com.cxt.security;

import com.cxt.api.auth.BpmAuthInterceptor;
import com.cxt.api.service.BpmAuditService;
import com.cxt.api.service.BpmAuthService;
import com.cxt.dao.mapper.UserMapper;
import com.cxt.entity.User;
import com.cxt.interceptor.SessionInterceptor;
import com.cxt.service.impl.UserServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import jakarta.servlet.http.Cookie;
import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Field;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Q-12 / Q-13 安全基线专项单测。
 */
public class Q12SecurityTest {

    @Test
    public void bcryptLoginAndLegacyPlaintextUpgrade() throws Exception {
        UserMapper mapper = mock(UserMapper.class);
        UserServiceImpl service = new UserServiceImpl();
        Field f = UserServiceImpl.class.getDeclaredField("userMapper");
        f.setAccessible(true);
        f.set(service, mapper);

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        User hashed = user("1", "alice", encoder.encode("secret"));
        when(mapper.selectByUsername("alice")).thenReturn(hashed);
        Assert.assertNotNull(service.login("alice", "secret"));
        Assert.assertNull(service.login("alice", "bad"));

        User plain = user("2", "bob", "123456");
        when(mapper.selectByUsername("bob")).thenReturn(plain);
        Assert.assertNotNull(service.login("bob", "123456"));
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mapper).updatePassword(org.mockito.ArgumentMatchers.eq("2"), captor.capture());
        Assert.assertTrue(captor.getValue().startsWith("$2a$"));
        Assert.assertTrue(encoder.matches("123456", captor.getValue()));
        Assert.assertNull(service.login("bob", "wrong"));
    }

    @Test
    public void loginAttemptShouldLockAfterFiveFailures() {
        LoginAttemptService service = new LoginAttemptService();
        for (int i = 0; i < 4; i++) {
            service.recordFailure("ADMIN", "127.0.0.1");
            Assert.assertFalse(service.isBlocked("ADMIN", "127.0.0.1"));
        }
        service.recordFailure("ADMIN", "127.0.0.1");
        Assert.assertTrue(service.isBlocked("ADMIN", "127.0.0.1"));
        Assert.assertFalse(service.isBlocked("LISI", "127.0.0.1"));
        service.reset("ADMIN", "127.0.0.1");
        Assert.assertFalse(service.isBlocked("ADMIN", "127.0.0.1"));
    }

    @Test
    public void csrfSafeMethodIssuesCookieAndUnsafeRequiresMatchingHeader() throws Exception {
        CsrfInterceptor csrf = new CsrfInterceptor();
        MockHttpServletRequest get = new MockHttpServletRequest("GET", "/api/designer/models");
        MockHttpServletResponse getResp = new MockHttpServletResponse();
        Assert.assertTrue(csrf.preHandle(get, getResp, new Object()));
        String setCookie = getResp.getHeader("Set-Cookie");
        Assert.assertNotNull(setCookie);
        Assert.assertTrue(setCookie.startsWith("XSRF-TOKEN="));
        String token = setCookie.substring("XSRF-TOKEN=".length(), setCookie.indexOf(';'));

        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/api/designer/models");
        post.setCookies(new Cookie[]{new Cookie("XSRF-TOKEN", token)});
        MockHttpServletResponse noHeaderResp = new MockHttpServletResponse();
        Assert.assertFalse(csrf.preHandle(post, noHeaderResp, new Object()));
        Assert.assertEquals(403, noHeaderResp.getStatus());

        MockHttpServletRequest ok = new MockHttpServletRequest("POST", "/api/designer/models");
        ok.setCookies(new Cookie[]{new Cookie("XSRF-TOKEN", token)});
        ok.addHeader("X-XSRF-TOKEN", token);
        Assert.assertTrue(csrf.preHandle(ok, new MockHttpServletResponse(), new Object()));
    }

    @Test
    public void apiV1Anonymous401AndBrowserSessionLeaf() throws Exception {
        BpmAuthInterceptor auth = new BpmAuthInterceptor(mock(BpmAuthService.class), mock(BpmAuditService.class),
                new ObjectMapper());
        SessionInterceptor session = new SessionInterceptor();

        // 外部调用 /api/v1/flow/** 无 Bearer Token 且无浏览器会话：拦截器 401
        MockHttpServletRequest anon = new MockHttpServletRequest("GET", "/api/v1/flow/tasks");
        anon.setServletPath("/api/v1/flow/tasks");
        MockHttpServletResponse anonResp = new MockHttpServletResponse();
        Assert.assertFalse(auth.preHandle(anon, anonResp, new Object()));
        Assert.assertEquals(401, anonResp.getStatus());

        // 管理端页面接口无会话：SessionInterceptor 返回 401/超时标记
        MockHttpServletRequest anon2 = new MockHttpServletRequest("GET", "/api/models");
        anon2.setServletPath("/api/models");
        anon2.addHeader("X-Requested-With", "XMLHttpRequest");
        MockHttpServletResponse anonResp2 = new MockHttpServletResponse();
        Assert.assertFalse(session.preHandle(anon2, anonResp2, new Object()));
        Assert.assertEquals("timeout", anonResp2.getHeader("logStat"));

        // 浏览器已登录会话可直接访问 /api/v1/flow/**（管理端与外部 Token 共用契约）
        MockHttpServletRequest browser = new MockHttpServletRequest("GET", "/api/v1/flow/tasks");
        browser.setServletPath("/api/v1/flow/tasks");
        MockHttpSession httpSession = new MockHttpSession();
        httpSession.setAttribute("loginUser", new User());
        browser.setSession(httpSession);
        Assert.assertTrue(auth.preHandle(browser, new MockHttpServletResponse(), new Object()));

        // 管理端页面接口带会话放行
        MockHttpServletRequest page = new MockHttpServletRequest("GET", "/api/models");
        page.setServletPath("/api/models");
        page.setSession(httpSession);
        Assert.assertTrue(session.preHandle(page, new MockHttpServletResponse(), new Object()));
    }

    @Test
    public void logoutShouldInvalidateSessionAndClearCookie() throws Exception {
        com.cxt.controller.UserController controller = new com.cxt.controller.UserController();
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginUser", new User());
        Assert.assertEquals("redirect:/login", controller.logOut(req, resp, session));
        Assert.assertTrue(session.isInvalid());
        Assert.assertTrue(resp.getHeader("Set-Cookie").contains("JSESSIONID=;"));
        Assert.assertTrue(resp.getHeader("Set-Cookie").contains("HttpOnly"));
        Assert.assertTrue(resp.getHeader("Set-Cookie").contains("SameSite=Lax"));
    }

    private static User user(String id, String name, String password) {
        User u = new User();
        u.setId(id);
        u.setUserName(name);
        u.setPassword(password);
        return u;
    }
}