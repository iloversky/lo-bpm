package com.cxt.api.approval;

import com.cxt.api.support.RecordingBpmAuditService;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/**
 * B-03 去重与相邻重复审批人策略测试。
 */
public class BpmAdjacentPolicyServiceImplTest {

    private BpmAdjacentPolicyServiceImpl service;
    private RecordingBpmAuditService audit;

    @Before
    public void setUp() {
        service = new BpmAdjacentPolicyServiceImpl();
        audit = new RecordingBpmAuditService();
        service.setAuditService(audit);
    }

    private BpmApprovalModels.AdjacentEvaluateRequest req(String policy, List<String> candidates, List<String> previous) {
        BpmApprovalModels.AdjacentEvaluateRequest r = new BpmApprovalModels.AdjacentEvaluateRequest();
        r.nodeId = "Task_2";
        r.nodeType = "bpmn:UserTask";
        r.policy = policy;
        r.autoPassEnabled = Boolean.TRUE;
        r.candidates = candidates;
        r.previousApprovers = previous;
        return r;
    }

    @Test
    public void dedupePreservesOrderAndRemovesBlanks() {
        BpmApprovalModels.DedupeResult r = service.dedupe(Arrays.asList(" u1 ", "u2", "u1", "", null, "u2", "u3"));
        Assert.assertEquals(Arrays.asList("u1", "u2", "u3"), r.assignees);
        Assert.assertEquals(Integer.valueOf(2), r.removedCount);
        Assert.assertTrue(service.dedupe(null).assignees.isEmpty());
    }

    @Test
    public void keepKeepsAllDedupedCandidatesWithoutAudit() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("keep", Arrays.asList("u1", "u1", "u2"), Collections.singletonList("u1"));
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Arrays.asList("u1", "u2"), result.keptAssignees);
        Assert.assertTrue(result.autoPassed.isEmpty());
        Assert.assertEquals("ASSIGN", result.nextAction);
        Assert.assertEquals(Integer.valueOf(1), result.removedDuplicates);
        Assert.assertEquals(0, audit.logs.size());
    }

    @Test
    public void skipAutoPassesAllDuplicatesAndWritesSystemOpinionAndAudit() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("skip", Arrays.asList("u1", "u1"), Collections.singletonList("u1"));
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertTrue(result.keptAssignees.isEmpty());
        Assert.assertEquals(1, result.autoPassed.size());
        Assert.assertEquals("u1", result.autoPassed.get(0).userId);
        Assert.assertEquals("重复审批人自动通过", result.autoPassed.get(0).opinion);
        Assert.assertTrue(result.allAutoPassed);
        Assert.assertEquals("AUTO_ADVANCE", result.nextAction);
        Assert.assertEquals(1, audit.count("AUTO_PASS_DUPLICATE", "SUCCESS"));
        Assert.assertTrue(audit.last().getDetail().contains("policy=SKIP"));
    }

    @Test
    public void skipKeepsNonDuplicatesAndAutoPassesOnlyDuplicates() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("skip", Arrays.asList("u1", "u2", "u3"),
                Arrays.asList("u1", "u3"));
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Collections.singletonList("u2"), result.keptAssignees);
        Assert.assertEquals(2, result.autoPassed.size());
        Assert.assertFalse(result.allAutoPassed);
        Assert.assertEquals("ASSIGN", result.nextAction);
    }

    @Test
    public void mergeCopiesPreviousOpinionIntoSystemOpinion() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("merge", Collections.singletonList("u1"),
                Collections.singletonList("u1"));
        r.previousOpinions = new HashMap<String, String>();
        r.previousOpinions.put("u1", "同意，请尽快处理");
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(1, result.autoPassed.size());
        Assert.assertTrue(result.autoPassed.get(0).opinion.contains("同意，请尽快处理"));
        Assert.assertTrue(result.allAutoPassed);
    }

    @Test
    public void boundaryNodesAreForbiddenFromAutoPass() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("skip", Collections.singletonList("u1"), Collections.singletonList("u1"));
        r.nodeType = "bpmn:StartEvent";
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Collections.singletonList("u1"), result.keptAssignees);
        Assert.assertTrue(result.autoPassed.isEmpty());
        Assert.assertTrue(result.guardMessage.contains("开始 / 结束节点"));
        Assert.assertEquals(1, audit.count("AUTO_PASS_BLOCKED", "DENIED"));

        r.nodeType = "bpmn:EndEvent";
        Assert.assertEquals(Collections.singletonList("u1"), service.evaluateAdjacent("S1", r).keptAssignees);
    }

    @Test
    public void disabledSwitchBlocksAutoPass() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("skip", Collections.singletonList("u1"), Collections.singletonList("u1"));
        r.autoPassEnabled = Boolean.FALSE;
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Collections.singletonList("u1"), result.keptAssignees);
        Assert.assertTrue(result.autoPassed.isEmpty());
        Assert.assertTrue(result.guardMessage.contains("未开启自动通过"));
    }

    @Test
    public void loopGuardBlocksRepeatedNodeOrTooLongChain() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("skip", Collections.singletonList("u1"), Collections.singletonList("u1"));
        r.visitedAutoPassNodes = new ArrayList<String>(Collections.singletonList("Task_2"));
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Collections.singletonList("u1"), result.keptAssignees);
        Assert.assertTrue(result.guardMessage.contains("环路保护"));

        r.visitedAutoPassNodes = Arrays.asList("A", "B", "C");
        r.maxAutoPassChain = 3;
        BpmApprovalModels.AdjacentEvaluateResult result2 = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Collections.singletonList("u1"), result2.keptAssignees);
        Assert.assertTrue(result2.guardMessage.contains("超过上限"));
    }

    @Test
    public void dedupeCanBeDisabledAtNodeLevel() {
        BpmApprovalModels.AdjacentEvaluateRequest r = req("keep", Arrays.asList("u1", "u1"), Collections.emptyList());
        r.dedupe = Boolean.FALSE;
        BpmApprovalModels.AdjacentEvaluateResult result = service.evaluateAdjacent("S1", r);
        Assert.assertEquals(Arrays.asList("u1", "u1"), result.keptAssignees);
        Assert.assertEquals(Integer.valueOf(0), result.removedDuplicates);
    }
}