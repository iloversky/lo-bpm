package com.cxt.api.controller;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import com.cxt.api.common.Result;
import com.cxt.api.ops.BpmProcOpsService;

/**
 * Q-27~Q-30 管理端流程运维接口鉴权与参数透传测试。
 */
public class BpmProcOpsAdminControllerTest {

    private BpmProcOpsService service;
    private BpmProcOpsAdminController controller;

    @Before
    public void setUp() {
        service = mock(BpmProcOpsService.class);
        controller = new BpmProcOpsAdminController(service);
    }

    private MockHttpServletRequest request(String user) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", "10.0.0.8, 10.0.0.1");
        if (user != null) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("loginUser", user);
            req.setSession(session);
        }
        return req;
    }

    private Map<String, Object> body(String... kv) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return map;
    }

    @Test
    public void sessionAndOpsAdminAreRequired() {
        ResponseEntity<Result<?>> noLogin = controller.activeTasks("pi-1", request(null));
        assertEquals(401, noLogin.getStatusCodeValue());

        ResponseEntity<Result<?>> forbidden = controller.activeTasks("pi-1", request("LISI"));
        assertEquals(403, forbidden.getStatusCodeValue());

        // 白名单回调默认 ADMIN 放行，进入服务调用
        when(service.listActiveTasks("pi-1")).thenReturn(Collections.singletonMap("tasks", Collections.emptyList()));
        ResponseEntity<Result<?>> ok = controller.activeTasks("pi-1", request("admin"));
        assertEquals(200, ok.getStatusCodeValue());
    }

    @Test
    public void terminateAndReassignPassReasonOperatorClientIp() {
        when(service.terminate(eq("pi-1"), eq("ADMIN"), eq("10.0.0.8"), eq("重复流程")))
                .thenReturn(Collections.singletonMap("ended", Boolean.TRUE));
        ResponseEntity<Result<?>> terminated = controller.terminate("pi-1",
                body("reason", "重复流程"), request("ADMIN"));
        assertEquals(200, terminated.getStatusCodeValue());
        verify(service).terminate("pi-1", "ADMIN", "10.0.0.8", "重复流程");

        when(service.reassign(eq("pi-1"), eq("t-1"), eq("LISI"), eq("ADMIN"), eq("10.0.0.8"), eq("请假")))
                .thenReturn(Collections.singletonMap("assignee", "LISI"));
        ResponseEntity<Result<?>> reassigned = controller.reassign("pi-1", "t-1",
                body("assignee", "LISI", "reason", "请假"), request("ADMIN"));
        assertEquals(200, reassigned.getStatusCodeValue());
        verify(service).reassign("pi-1", "t-1", "LISI", "ADMIN", "10.0.0.8", "请假");
    }

    @Test
    public void jumpAndStartAtPassFields() {
        when(service.jump(eq("pi-1"), eq("review"), eq("ZHANGSAN"), eq("ADMIN"), eq("10.0.0.8"), eq("修正路由")))
                .thenReturn(Collections.singletonMap("targetActivityId", "review"));
        ResponseEntity<Result<?>> jumped = controller.jump("pi-1",
                body("targetActivityId", "review", "assignee", "ZHANGSAN", "reason", "修正路由"), request("ADMIN"));
        assertEquals(200, jumped.getStatusCodeValue());
        verify(service).jump("pi-1", "review", "ZHANGSAN", "ADMIN", "10.0.0.8", "修正路由");

        when(service.startAt(eq("demo"), eq("approve"), eq("LISI"), eq("BIZ-1"), eq("ADMIN"), eq("10.0.0.8"), eq("补录")))
                .thenReturn(Collections.singletonMap("procInstId", "pi-2"));
        ResponseEntity<Result<?>> started = controller.startAt(body("procDefKey", "demo", "activityId", "approve",
                "assignee", "LISI", "businessKey", "BIZ-1", "reason", "补录"), request("ADMIN"));
        assertEquals(200, started.getStatusCodeValue());
        verify(service).startAt("demo", "approve", "LISI", "BIZ-1", "ADMIN", "10.0.0.8", "补录");
    }

    @Test
    public void businessErrorsMapTo400And409() {
        when(service.terminate(eq("pi-1"), any(), any(), any())).thenThrow(new IllegalArgumentException("操作原因不能为空"));
        assertEquals(400, controller.terminate("pi-1", body("reason", ""), request("ADMIN")).getStatusCodeValue());

        when(service.jump(eq("pi-1"), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("流程实例已结束，无法跳转：pi-1"));
        ResponseEntity<Result<?>> conflict = controller.jump("pi-1",
                body("targetActivityId", "review", "assignee", "LISI", "reason", "x"), request("ADMIN"));
        assertEquals(409, conflict.getStatusCodeValue());
    }
}