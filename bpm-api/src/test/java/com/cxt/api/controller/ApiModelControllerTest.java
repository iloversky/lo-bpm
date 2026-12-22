package com.cxt.api.controller;

import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.dto.ModelListQuery;
import com.cxt.api.service.ApiModelService;
import com.cxt.vo.ModelVo;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * 流程定义列表 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiModelControllerTest {

    private ApiModelController controller;
    private FakeApiModelService fakeService;

    public ApiModelControllerTest() throws Exception {
        controller = new ApiModelController();
        fakeService = new FakeApiModelService();
        Field field = ApiModelController.class.getDeclaredField("apiModelService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listModelsShouldReturnSuccessWhenParamsValid() {
        ModelListQuery query = new ModelListQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ModelVo> page = new PageResult<ModelVo>(new ArrayList<ModelVo>(), 0L, 1, 10);
        fakeService.result = page;

        Result<PageResult<ModelVo>> result = controller.listModels(query);

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(page, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
    }

    @Test
    public void listModelsShouldReturnParamErrorWhenPageNumZero() {
        ModelListQuery query = new ModelListQuery();
        query.setPageNum(0);
        query.setPageSize(10);

        Result<PageResult<ModelVo>> result = controller.listModels(query);

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertNull(result.getData());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listModelsShouldReturnParamErrorWhenPageSizeExceedsMax() {
        ModelListQuery query = new ModelListQuery();
        query.setPageNum(1);
        query.setPageSize(201);

        Result<PageResult<ModelVo>> result = controller.listModels(query);

        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listModelsShouldReturnParamErrorWhenQueryNull() {
        Result<PageResult<ModelVo>> result = controller.listModels(null);
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
    }

    /**
     * 流程定义服务的手写替身。
     */
    private static class FakeApiModelService implements ApiModelService {
        private PageResult<ModelVo> result;
        private int callCount;

        @Override
        public PageResult<ModelVo> listModels(ModelListQuery query) {
            this.callCount++;
            return result;
        }
    }
}
