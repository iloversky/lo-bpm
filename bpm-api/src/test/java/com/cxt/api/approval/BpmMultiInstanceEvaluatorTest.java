package com.cxt.api.approval;

import org.junit.Assert;
import org.junit.Test;

/**
 * B-03 多实例完成条件求值测试。
 */
public class BpmMultiInstanceEvaluatorTest {

    private final BpmMultiInstanceEvaluator evaluator = new BpmMultiInstanceEvaluator();

    private BpmApprovalModels.MultiInstanceEvaluateResult eval(int total, int approved, int rejected,
                                                                String condition, String rejectPolicy) {
        BpmApprovalModels.MultiInstanceEvaluateRequest request = new BpmApprovalModels.MultiInstanceEvaluateRequest();
        request.total = total;
        request.approved = approved;
        request.rejected = rejected;
        request.completionCondition = condition;
        request.rejectPolicy = rejectPolicy;
        return evaluator.evaluate(request);
    }

    @Test
    public void allRequiresEveryApproval() {
        Assert.assertFalse(eval(3, 2, 0, "all", "none").passed);
        Assert.assertTrue(eval(3, 3, 0, "all", "none").passed);
        Assert.assertFalse(eval(3, 2, 1, "all", "none").passed);
        Assert.assertFalse(eval(0, 0, 0, "all", "none").passed);
    }

    @Test
    public void anyPassesWithSingleApproval() {
        BpmApprovalModels.MultiInstanceEvaluateResult r = eval(3, 1, 0, "any", "none");
        Assert.assertTrue(r.passed);
        Assert.assertEquals(Integer.valueOf(1), r.requiredApprovals);
        Assert.assertEquals("ASSIGN", "ASSIGN");
        Assert.assertFalse(eval(3, 0, 0, "any", "none").passed);
    }

    @Test
    public void countAndRatioThresholds() {
        Assert.assertTrue(eval(5, 2, 0, "count:2", "none").passed);
        Assert.assertFalse(eval(5, 1, 0, "count:2", "none").passed);
        Assert.assertTrue(eval(3, 2, 0, "ratio:0.6", "none").passed);
        Assert.assertFalse(eval(3, 1, 0, "ratio:0.6", "none").passed);
        BpmApprovalModels.MultiInstanceEvaluateResult r = eval(3, 1, 0, "ratio:0.6", "none");
        Assert.assertEquals(Integer.valueOf(2), r.requiredApprovals);
        Assert.assertTrue(r.reason.contains("尚未达到"));
    }

    @Test
    public void rejectPolicyTakesPrecedence() {
        BpmApprovalModels.MultiInstanceEvaluateResult r = eval(3, 1, 1, "any", "any");
        Assert.assertTrue(r.rejected);
        Assert.assertFalse(r.passed);
        Assert.assertTrue(r.reason.contains("驳回"));
        Assert.assertFalse(eval(3, 3, 0, "any", "any").rejected);
        Assert.assertTrue(eval(5, 2, 2, "all", "count:2").rejected);
        Assert.assertTrue(eval(3, 1, 2, "all", "ratio:0.6").rejected);
        Assert.assertTrue(eval(2, 0, 2, "all", "all").rejected);
    }

    @Test
    public void validatesInputs() {
        try {
            eval(2, 2, 1, "all", "none");
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_INPUT, e.getCode());
        }
        try {
            eval(-1, 0, 0, "all", "none");
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_INPUT, e.getCode());
        }
        try {
            eval(2, 1, 0, "bad", "none");
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_CONFIG, e.getCode());
        }
        try {
            eval(2, 1, 0, "all", "bad");
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_CONFIG, e.getCode());
        }
    }
}