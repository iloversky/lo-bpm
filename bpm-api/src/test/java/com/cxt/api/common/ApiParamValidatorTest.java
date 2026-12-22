package com.cxt.api.common;

import org.junit.Assert;
import org.junit.Test;

/**
 * ApiParamValidator 参数校验工具单元测试。
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public class ApiParamValidatorTest {

    @Test
    public void validatePageWithValidParamShouldReturnNull() {
        Result<Object> error = ApiParamValidator.validatePage(new PageParam(1, 20));
        Assert.assertNull(error);
    }

    @Test
    public void validatePageWithNullParamShouldReturnError() {
        Result<Object> error = ApiParamValidator.validatePage(null);
        Assert.assertNotNull(error);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), error.getCode());
    }

    @Test
    public void validatePageWithInvalidParamShouldReturnError() {
        Result<Object> error = ApiParamValidator.validatePage(new PageParam(1, 0));
        Assert.assertNotNull(error);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), error.getCode());
    }

    @Test
    public void requireNotBlankWithValueShouldReturnNull() {
        Result<Object> error = ApiParamValidator.requireNotBlank("ADMIN", " userName ");
        Assert.assertNull(error);
    }

    @Test
    public void requireNotBlankWithNullShouldReturnError() {
        Result<Object> error = ApiParamValidator.requireNotBlank(null, "userName");
        Assert.assertNotNull(error);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), error.getCode());
        Assert.assertTrue(error.getMessage().contains("userName"));
    }

    @Test
    public void requireNotBlankWithBlankShouldReturnError() {
        Result<Object> error = ApiParamValidator.requireNotBlank("   ", "modelName");
        Assert.assertNotNull(error);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), error.getCode());
    }
}
