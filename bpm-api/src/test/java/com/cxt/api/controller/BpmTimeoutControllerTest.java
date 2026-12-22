package com.cxt.api.controller;

import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.support.InMemoryBpmTimeoutMapper;
import com.cxt.api.support.RecordingBpmAuditService;
import com.cxt.api.timeout.BpmTimeoutModels;
import com.cxt.api.timeout.BpmTimeoutServiceImpl;
import com.cxt.api.timeout.BpmTimeoutServiceImplTest;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.util.ArrayList;
import java.util.Collections;

/**
 * B-04 超时任务对外接口与管理端接口测试。
 */
public class BpmTimeoutControllerTest {
    private InMemoryBpmTimeoutMapper mapper;
    private BpmTimeoutServiceImpl service;
    private BpmTimeoutController controller;
    private BpmTimeoutAdminController adminController;

    @Before
    public void setUp() {
        mapper = new InMemoryBpmTimeoutMapper();
        BpmTimeoutServiceImplTest.FakeGateway gateway = new BpmTimeoutServiceImplTest.FakeGateway();
        BpmTimeoutServiceImplTest.FakeResolver resolver = new BpmTimeoutServiceImplTest.FakeResolver();
        BpmTimeoutServiceImplTest.RecordingNotifier notifier = new BpmTimeoutServiceImplTest.RecordingNotifier();
        service = new BpmTimeoutServiceImpl(mapper, gateway, resolver, new RecordingBpmAuditService(),
                new ArrayList<com.cxt.api.timeout.BpmTimeoutNotifier>(Collections.singletonList(notifier)));
        controller = new BpmTimeoutController(service);
        adminController = new BpmTimeoutAdminController(service);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    private MockHttpServletRequest request(String user) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (user != null) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("loginUser", user);
            req.setSession(session);
        }
        return req;
    }

    private BpmTimeoutModels.TaskRegisterRequest registerReq() {
        BpmTimeoutModels.TaskRegisterRequest r = new BpmTimeoutModels.TaskRegisterRequest();
        r.taskId = "CT1";
        r.nodeName = "经理审批";
        r.assignee = "ZHANGSAN";
        r.dueHours = 8D;
        return r;
    }

    @Test
    public void bizApiRequiresTenantAndRegistersTask() {
        ResponseEntity<Result<?>> denied = controller.register(registerReq());
        Assert.assertEquals(401, denied.getStatusCodeValue());

        BpmAuthPrincipal p = new BpmAuthPrincipal();
        p.setSystemCode("S1");
        BpmTenantContext.set(p);

        ResponseEntity<Result<?>> ok = controller.register(registerReq());
        Assert.assertEquals(200, ok.getStatusCodeValue());
        Assert.assertNotNull(ok.getBody());
        Assert.assertTrue(ok.getBody().isSuccess());

        ResponseEntity<Result<?>> state = controller.state("CT1");
        Assert.assertEquals(200, state.getStatusCodeValue());
        ResponseEntity<Result<?>> done = controller.complete("CT1");
        Assert.assertEquals(200, done.getStatusCodeValue());
        ResponseEntity<Result<?>> missing = controller.state("NOT_EXIST");
        Assert.assertEquals(400, missing.getStatusCodeValue());
    }

    @Test
    public void adminApiRequiresAdminAndManagesCalendar() {
        ResponseEntity<Result<?>> noLogin = adminController.getCalendar("DEFAULT", null, request(null));
        Assert.assertEquals(401, noLogin.getStatusCodeValue());
        ResponseEntity<Result<?>> notAdmin = adminController.getCalendar("DEFAULT", null, request("LISI"));
        Assert.assertEquals(403, notAdmin.getStatusCodeValue());

        BpmTimeoutModels.CalendarSaveRequest req = new BpmTimeoutModels.CalendarSaveRequest();
        req.calendarCode = "DEFAULT";
        req.name = "默认日历";
        ResponseEntity<Result<?>> saved = adminController.saveCalendar(req, request("ADMIN"));
        Assert.assertEquals(200, saved.getStatusCodeValue());
        ResponseEntity<Result<?>> got = adminController.getCalendar("DEFAULT", "GLOBAL", request("ADMIN"));
        Assert.assertEquals(200, got.getStatusCodeValue());
        ResponseEntity<Result<?>> scan = adminController.scan(new BpmTimeoutModels.ScanRequest(), request("ADMIN"));
        Assert.assertEquals(200, scan.getStatusCodeValue());
        Assert.assertTrue(scan.getBody().isSuccess());
    }
}
