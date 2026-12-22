package com.cxt.util;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;

/**
 * 安全 XML 工具（Q-17 替代 Activiti explorer 的 XmlUtil）。
 * 统一关闭 DTD 与外部实体，防止 XXE。
 */
public final class XmlUtil {

    private XmlUtil() {
    }

    public static XMLInputFactory createSafeXmlInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        try {
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        } catch (Exception ignored) {
            // 部分 StAX 实现不支持该属性，DTD 与外部实体已关闭
        }
        return factory;
    }
}