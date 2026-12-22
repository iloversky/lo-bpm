package com.cxt.api.service.impl;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 流程实例列表去重 SQL 守卫：一对多信息必须使用标量子查询，避免实例行重复。 */
public class ApiProcInstMapperXmlTest {

    private static String xml() throws Exception {
        InputStream in = ApiProcInstMapperXmlTest.class.getResourceAsStream("/mybatis/mapper/ApiProcInstMapper.xml");
        Assert.assertNotNull(in);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    public void listProcInstsMustNotMultiplyRowsByOneToManyJoins() throws Exception {
        String sql = xml().replaceAll("(?s)<!--.*?-->", "");
        // 主查询不能再直接 join 任务/历史活动/变量/模型明细（均可能一对多）
        Assert.assertFalse(sql.contains("left join ACT_RU_TASK"));
        Assert.assertFalse(sql.contains("left join ACT_HI_ACTINST"));
        Assert.assertFalse(sql.contains("left join ACT_HI_VARINST"));
        Assert.assertFalse(sql.contains("left join model_detail"));
        // 一对多字段通过 LIMIT 1 标量子查询取值
        Assert.assertTrue(sql.contains("limit 1"));
        Assert.assertTrue(sql.contains("from ACT_HI_PROCINST a"));
        Assert.assertTrue(sql.contains("e.name_ = 'submitUser'") || sql.contains("e.name_='submitUser'"));
    }
}