package com.cxt.api.common;

import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Result 统一响应单元测试。
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public class ResultTest {

    @Test
    public void successShouldReturnCodeZero() {
        Result<String> result = Result.success("done");
        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertEquals("done", result.getData());
        Assert.assertEquals("ok", result.getMessage());
    }

    @Test
    public void successWithoutDataShouldHaveNullData() {
        Result<String> result = Result.success();
        Assert.assertTrue(result.isSuccess());
        Assert.assertNull(result.getData());
    }

    @Test
    public void successWithCustomMessageShouldReturnMessage() {
        List<String> data = Collections.singletonList("item");
        Result<List<String>> result = Result.success(data, "查询成功");
        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(data, result.getData());
        Assert.assertEquals("查询成功", result.getMessage());
    }

    @Test
    public void failShouldReturnEnumCodeAndMessage() {
        Result<String> result = Result.fail(ResultCodeEnum.PARAM_ERROR);
        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(Integer.valueOf(1001), result.getCode());
        Assert.assertEquals("参数错误", result.getMessage());
        Assert.assertNull(result.getData());
    }

    @Test
    public void failWithCustomMessageShouldOverrideEnumMessage() {
        Result<String> result = Result.fail(ResultCodeEnum.BIZ_ERROR, "流程已部署，禁止删除");
        Assert.assertEquals(Integer.valueOf(2001), result.getCode());
        Assert.assertEquals("流程已部署，禁止删除", result.getMessage());
    }

    @Test
    public void toStringShouldContainAllFields() {
        Result<String> result = new Result<>(0, "data", "ok");
        String text = result.toString();
        Assert.assertTrue(text.contains("code=0"));
        Assert.assertTrue(text.contains("data=data"));
        Assert.assertTrue(text.contains("message='ok'"));
    }
}
