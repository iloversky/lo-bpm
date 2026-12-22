package com.cxt.api.common;

import org.junit.Assert;
import org.junit.Test;

/**
 * PageParam 分页参数单元测试。
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public class PageParamTest {

    @Test
    public void defaultConstructorShouldUseDefaults() {
        PageParam param = new PageParam();
        Assert.assertEquals(Integer.valueOf(PageParam.DEFAULT_PAGE_NUM), param.getPageNum());
        Assert.assertEquals(Integer.valueOf(PageParam.DEFAULT_PAGE_SIZE), param.getPageSize());
        Assert.assertTrue(param.isValid());
    }

    @Test
    public void validParamShouldPass() {
        PageParam param = new PageParam(1, PageParam.MAX_PAGE_SIZE);
        Assert.assertTrue(param.isValid());
    }

    @Test
    public void zeroPageNumShouldFail() {
        PageParam param = new PageParam(0, 10);
        Assert.assertFalse(param.isValid());
    }

    @Test
    public void zeroPageSizeShouldFail() {
        PageParam param = new PageParam(1, 0);
        Assert.assertFalse(param.isValid());
    }

    @Test
    public void oversizePageSizeShouldFail() {
        PageParam param = new PageParam(1, PageParam.MAX_PAGE_SIZE + 1);
        Assert.assertFalse(param.isValid());
    }

    @Test
    public void nullValueShouldFailValidation() {
        PageParam param = new PageParam(null, null);
        Assert.assertFalse(param.isValid());
    }

    @Test
    public void normalizeShouldFillNullWithDefaults() {
        PageParam param = new PageParam(null, null);
        PageParam normalized = param.normalize();
        Assert.assertSame(param, normalized);
        Assert.assertEquals(Integer.valueOf(PageParam.DEFAULT_PAGE_NUM), param.getPageNum());
        Assert.assertEquals(Integer.valueOf(PageParam.DEFAULT_PAGE_SIZE), param.getPageSize());
    }

    @Test
    public void normalizeShouldKeepValidValues() {
        PageParam param = new PageParam(3, 50);
        param.normalize();
        Assert.assertEquals(Integer.valueOf(3), param.getPageNum());
        Assert.assertEquals(Integer.valueOf(50), param.getPageSize());
    }
}
