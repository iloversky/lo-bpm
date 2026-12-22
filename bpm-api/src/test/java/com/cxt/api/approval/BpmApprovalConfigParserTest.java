package com.cxt.api.approval;

import org.junit.Assert;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * B-03 节点配置解析测试。
 */
public class BpmApprovalConfigParserTest {

    @Test
    public void defaultsWhenNoAttributes() {
        BpmApprovalNodeConfig c = BpmApprovalConfigParser.parse(null);
        Assert.assertTrue(c.isDedupe());
        Assert.assertEquals("KEEP", c.getAdjacentPolicy());
        Assert.assertEquals("all", c.getCompletionCondition());
        Assert.assertEquals("none", c.getRejectPolicy());
        Assert.assertFalse(c.isAutoPassEnabled());
        Assert.assertEquals(20, c.getMaxAutoPassChain());
    }

    @Test
    public void parsesPrefixedAttributesCaseInsensitively() {
        Map<String, Object> attrs = new HashMap<String, Object>();
        attrs.put("activiti:approvalDedupe", "false");
        attrs.put("bpm:approvalAdjacentPolicy", "merge");
        attrs.put("approvalCompletionCondition", "ratio:0.75");
        attrs.put("ACTIVITI:ApprovalRejectPolicy", "count:2");
        attrs.put("activiti:approvalAutoPassEnabled", "TRUE");
        attrs.put("activiti:approvalMaxAutoPassChain", "8");
        BpmApprovalNodeConfig c = BpmApprovalConfigParser.parse(attrs);
        Assert.assertFalse(c.isDedupe());
        Assert.assertEquals("MERGE", c.getAdjacentPolicy());
        Assert.assertEquals("ratio:0.75", c.getCompletionCondition());
        Assert.assertEquals("count:2", c.getRejectPolicy());
        Assert.assertTrue(c.isAutoPassEnabled());
        Assert.assertEquals(8, c.getMaxAutoPassChain());
    }

    @Test
    public void parsesFromBpmnXmlById() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" xmlns:activiti=\"http://activiti.org/bpmn\">"
                + "<process id=\"p1\"><userTask id=\"Task_1\" activiti:approvalAdjacentPolicy=\"skip\" "
                + "activiti:approvalCompletionCondition=\"count:2\" activiti:approvalAutoPassEnabled=\"true\"/>"
                + "<userTask id=\"Task_2\"/></process></definitions>";
        BpmApprovalNodeConfig c = BpmApprovalConfigParser.parseFromXml(xml, "Task_1");
        Assert.assertEquals("SKIP", c.getAdjacentPolicy());
        Assert.assertEquals("count:2", c.getCompletionCondition());
        Assert.assertTrue(c.isAutoPassEnabled());
        BpmApprovalNodeConfig d = BpmApprovalConfigParser.parseFromXml(xml, "Task_2");
        Assert.assertEquals("KEEP", d.getAdjacentPolicy());
        BpmApprovalNodeConfig missing = BpmApprovalConfigParser.parseFromXml(xml, "NOPE");
        Assert.assertEquals("all", missing.getCompletionCondition());
    }

    @Test
    public void rejectsInvalidConfig() {
        Map<String, Object> attrs = new HashMap<String, Object>();
        attrs.put("activiti:approvalCompletionCondition", "ratio:2");
        try {
            BpmApprovalConfigParser.parse(attrs);
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_CONFIG, e.getCode());
        }
        attrs.clear();
        attrs.put("activiti:approvalAdjacentPolicy", "whatever");
        try {
            BpmApprovalConfigParser.parse(attrs);
            Assert.fail();
        } catch (BpmApprovalException e) {
            Assert.assertEquals(BpmApprovalException.CODE_INVALID_CONFIG, e.getCode());
        }
    }
}