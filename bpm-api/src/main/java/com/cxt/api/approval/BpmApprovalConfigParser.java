package com.cxt.api.approval;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * B-03 从 BPMN XML 读取节点的签批语义扩展属性。
 *
 * <p>兼容设计器写入的 `activiti:approval*` / `bpm:approval*` 属性；不依赖命名空间前缀即可解析。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmApprovalConfigParser {

    private BpmApprovalConfigParser() {
    }

    public static BpmApprovalNodeConfig parse(Map<String, Object> attributes) {
        BpmApprovalNodeConfig config = new BpmApprovalNodeConfig();
        String dedupe = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_DEDUPE);
        if (dedupe != null && !dedupe.isEmpty()) {
            config.setDedupe(Boolean.parseBoolean(dedupe) || "1".equals(dedupe));
        }
        String adjacent = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_ADJACENT_POLICY);
        if (adjacent != null) {
            config.setAdjacentPolicy(BpmApprovalConstants.normalizeAdjacentPolicy(adjacent));
        }
        String completion = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_COMPLETION_CONDITION);
        if (completion != null && !completion.isEmpty()) {
            BpmVoteRule.parseCompletion(completion);
            config.setCompletionCondition(completion);
        }
        String reject = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_REJECT_POLICY);
        if (reject != null && !reject.isEmpty()) {
            BpmVoteRule.parseReject(reject);
            config.setRejectPolicy(reject);
        }
        String autoPass = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_AUTO_PASS_ENABLED);
        if (autoPass != null && !autoPass.isEmpty()) {
            config.setAutoPassEnabled(Boolean.parseBoolean(autoPass) || "1".equals(autoPass));
        }
        String maxChain = BpmApprovalConstants.attr(attributes, BpmApprovalConstants.ATTR_MAX_AUTO_PASS_CHAIN);
        if (maxChain != null && !maxChain.isEmpty()) {
            try {
                config.setMaxAutoPassChain(BpmApprovalConstants.parseMaxChain(Integer.parseInt(maxChain)));
            } catch (NumberFormatException e) {
                throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "自动通过环路保护上限格式非法：" + maxChain);
            }
        }
        return config;
    }

    /**
     * 从 BPMN XML 按节点 id 解析配置；未找到节点或未配置属性返回默认配置。
     */
    public static BpmApprovalNodeConfig parseFromXml(String bpmnXml, String nodeId) {
        if (bpmnXml == null || bpmnXml.trim().isEmpty() || nodeId == null || nodeId.trim().isEmpty()) {
            return new BpmApprovalNodeConfig();
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bpmnXml.getBytes(StandardCharsets.UTF_8)));
            NodeList all = doc.getElementsByTagName("*");
            for (int i = 0; i < all.getLength(); i++) {
                Node node = all.item(i);
                if (!(node instanceof Element)) {
                    continue;
                }
                Element element = (Element) node;
                String id = element.getAttribute("id");
                if (nodeId.equals(id)) {
                    Map<String, Object> attrs = new HashMap<String, Object>();
                    NamedNodeMap named = element.getAttributes();
                    for (int j = 0; j < named.getLength(); j++) {
                        Node attr = named.item(j);
                        attrs.put(attr.getNodeName(), attr.getNodeValue());
                    }
                    return parse(attrs);
                }
            }
            return new BpmApprovalNodeConfig();
        } catch (Exception e) {
            throw new BpmApprovalException(BpmApprovalException.CODE_INVALID_CONFIG, "解析 BPMN 签批配置失败：" + e.getMessage());
        }
    }
}