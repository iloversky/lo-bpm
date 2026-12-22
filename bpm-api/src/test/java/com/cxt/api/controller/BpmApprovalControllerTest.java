package com.cxt.api.controller;

import com.cxt.api.approval.BpmAdjacentPolicyServiceImpl;
import com.cxt.api.approval.BpmApprovalModels;
import com.cxt.api.approval.BpmMultiInstanceEvaluator;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.support.RecordingBpmAuditService;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * B-03 签批语义控制器测试。
 */
public class BpmApprovalControllerTest {

    private BpmApprovalController controller;

    @Before
    public void setUp() {
        BpmAdjacentPolicyServiceImpl service = new BpmAdjacentPolicyServiceImpl();
        service.setAuditService(new RecordingBpmAuditService());
        controller = new BpmApprovalController(service, new BpmMultiInstanceEvaluator());
        BpmAuthPrincipal principal = new BpmAuthPrincipal();
        principal.setSystemCode("S1");
        BpmTenantContext.set(principal);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    @Test
    public void requiresTenant() {
        BpmTenantContext.clear();
        Assert.assertEquals(401, controller.dedupe(new BpmApprovalModels.DedupeRequest()).getStatusCodeValue());
        Assert.assertEquals(401, controller.adjacent(new BpmApprovalModels.AdjacentEvaluateRequest()).getStatusCodeValue());
        Assert.assertEquals(401, controller.multiInstance(new BpmApprovalModels.MultiInstanceEvaluateRequest()).getStatusCodeValue());
        Assert.assertEquals(401, controller.parseNodeConfig(new HashMap<String, Object>()).getStatusCodeValue());
    }

    @Test
    public void dedupeAndAdjacentEndpointsReturnResult() {
        BpmApprovalModels.DedupeRequest d = new BpmApprovalModels.DedupeRequest();
        d.assignees = Arrays.asList("u1", "u1", "u2");
        ResponseEntity<Result<?>> dr = controller.dedupe(d);
        Assert.assertEquals(200, dr.getStatusCodeValue());
        Assert.assertEquals(2, ((BpmApprovalModels.DedupeResult) dr.getBody().getData()).assignees.size());

        BpmApprovalModels.AdjacentEvaluateRequest a = new BpmApprovalModels.AdjacentEvaluateRequest();
        a.nodeId = "Task_1";
        a.policy = "skip";
        a.autoPassEnabled = true;
        a.candidates = Arrays.asList("u1");
        a.previousApprovers = Arrays.asList("u1");
        ResponseEntity<Result<?>> ar = controller.adjacent(a);
        Assert.assertEquals(200, ar.getStatusCodeValue());
        Assert.assertTrue(((BpmApprovalModels.AdjacentEvaluateResult) ar.getBody().getData()).allAutoPassed);
    }

    @Test
    public void multiInstanceEndpointAndErrors() {
        BpmApprovalModels.MultiInstanceEvaluateRequest req = new BpmApprovalModels.MultiInstanceEvaluateRequest();
        req.total = 3;
        req.approved = 2;
        req.completionCondition = "ratio:0.6";
        ResponseEntity<Result<?>> ok = controller.multiInstance(req);
        Assert.assertEquals(200, ok.getStatusCodeValue());
        Assert.assertTrue(((BpmApprovalModels.MultiInstanceEvaluateResult) ok.getBody().getData()).passed);

        req.completionCondition = "bad";
        ResponseEntity<Result<?>> bad = controller.multiInstance(req);
        Assert.assertEquals(400, bad.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), bad.getBody().getCode());
    }

    @Test
    public void parseNodeConfigEndpoint() {
        Map<String, Object> attrs = new HashMap<String, Object>();
        attrs.put("activiti:approvalCompletionCondition", "count:2");
        ResponseEntity<Result<?>> ok = controller.parseNodeConfig(attrs);
        Assert.assertEquals(200, ok.getStatusCodeValue());
        Assert.assertEquals("count:2", ((com.cxt.api.approval.BpmApprovalNodeConfig) ok.getBody().getData()).getCompletionCondition());
    }
}