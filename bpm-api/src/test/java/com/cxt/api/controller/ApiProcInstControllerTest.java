package com.cxt.api.controller;

import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.dto.ProcInstListQuery;
import com.cxt.api.service.ApiProcInstService;
import com.cxt.entity.ProcInstance;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * 流程实例列表 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiProcInstControllerTest {

    private ApiProcInstController controller;
    private FakeApiProcInstService fakeService;

    public ApiProcInstControllerTest() throws Exception {
        controller = new ApiProcInstController();
        fakeService = new FakeApiProcInstService();
        Field field = ApiProcInstController.class.getDeclaredField("apiProcInstService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listProcInstsShouldReturnSuccessWhenParamsValid() {
        ProcInstListQuery query = new ProcInstListQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ProcInstance> page = new PageResult<ProcInstance>(new ArrayList<ProcInstance>(), 0L, 1, 10);
        fakeService.result = page;

        Result<PageResult<ProcInstance>> result = controller.listProcInsts(query);

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(page, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
    }

    @Test
    public void listProcInstsShouldReturnParamErrorWhenPageSizeZero() {
        ProcInstListQuery query = new ProcInstListQuery();
        query.setPageNum(1);
        query.setPageSize(0);

        Result<PageResult<ProcInstance>> result = controller.listProcInsts(query);

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listProcInstsShouldReturnParamErrorWhenQueryNull() {
        Result<PageResult<ProcInstance>> result = controller.listProcInsts(null);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
    }

    /**
     * 流程实例服务的手写替身。
     */
    private static class FakeApiProcInstService implements ApiProcInstService {
        private PageResult<ProcInstance> result;
        private int callCount;

        @Override
        public PageResult<ProcInstance> listProcInsts(ProcInstListQuery query) {
            this.callCount++;
            return result;
        }
    }
}
