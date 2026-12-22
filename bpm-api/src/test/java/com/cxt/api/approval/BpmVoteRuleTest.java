package com.cxt.api.approval;

import org.junit.Assert;
import org.junit.Test;

/**
 * B-03 票数 / 比例规则测试。
 */
public class BpmVoteRuleTest {

    @Test
    public void parsesAllAnyCountRatio() {
        Assert.assertEquals(BpmVoteRule.Type.ALL, BpmVoteRule.parseCompletion("all").getType());
        Assert.assertEquals(BpmVoteRule.Type.ANY, BpmVoteRule.parseCompletion("ANY").getType());
        Assert.assertEquals(3, BpmVoteRule.parseCompletion("count:3").getCount());
        Assert.assertEquals(0.6, BpmVoteRule.parseCompletion("ratio:0.6").getRatio(), 0.0001);

        BpmVoteRule r = BpmVoteRule.parseCompletion("ratio:0.6");
        Assert.assertEquals(2, r.requiredVotes(3));
        Assert.assertEquals(3, r.requiredVotes(5));
        Assert.assertEquals(1, r.requiredVotes(1));
        Assert.assertEquals(5, BpmVoteRule.parseCompletion("all").requiredVotes(5));
    }

    @Test
    public void satisfactionRules() {
        Assert.assertTrue(BpmVoteRule.parseCompletion("all").isSatisfied(3, 3));
        Assert.assertFalse(BpmVoteRule.parseCompletion("all").isSatisfied(3, 2));
        Assert.assertTrue(BpmVoteRule.parseCompletion("any").isSatisfied(3, 1));
        Assert.assertFalse(BpmVoteRule.parseCompletion("any").isSatisfied(3, 0));
        Assert.assertTrue(BpmVoteRule.parseCompletion("count:2").isSatisfied(5, 2));
        Assert.assertFalse(BpmVoteRule.parseCompletion("count:2").isSatisfied(5, 1));
        Assert.assertTrue(BpmVoteRule.parseCompletion("ratio:0.6").isSatisfied(3, 2));
        Assert.assertFalse(BpmVoteRule.parseCompletion("ratio:0.6").isSatisfied(3, 1));
        Assert.assertFalse(BpmVoteRule.parseCompletion("all").isSatisfied(0, 0));
        Assert.assertFalse(BpmVoteRule.parseReject("none").isSatisfied(3, 3));
    }

    @Test
    public void rejectsInvalidRules() {
        String[] bad = {"", "half", "count:0", "count:x", "ratio:0", "ratio:1.2", "ratio:abc"};
        for (String expr : bad) {
            try {
                BpmVoteRule.parseCompletion(expr);
                Assert.fail("should reject " + expr);
            } catch (BpmApprovalException e) {
                Assert.assertEquals(BpmApprovalException.CODE_INVALID_CONFIG, e.getCode());
            }
        }
        Assert.assertEquals(BpmVoteRule.Type.NONE, BpmVoteRule.parseReject(null).getType());
    }
}