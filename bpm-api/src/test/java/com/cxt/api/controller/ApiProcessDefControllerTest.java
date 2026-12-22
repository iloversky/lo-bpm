package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.service.ApiProcessDefService;
import com.cxt.vo.ProcessDefVo;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 可发起流程定义选项 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiProcessDefControllerTest {

    private ApiProcessDefController controller;
    private FakeApiProcessDefService fakeService;

    public ApiProcessDefControllerTest() throws Exception {
        controller = new ApiProcessDefController();
        fakeService = new FakeApiProcessDefService();
        Field field = ApiProcessDefController.class.getDeclaredField("apiProcessDefService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listProcessDefsShouldReturnSuccessWithData() {
        List<ProcessDefVo> data = new ArrayList<ProcessDefVo>();
        ProcessDefVo vo = new ProcessDefVo();
        vo.setKey("PROC_DEMO");
        vo.setName("测试流程demo");
        vo.setVersion(1);
        data.add(vo);
        fakeService.result = data;

        Result<List<ProcessDefVo>> result = controller.listProcessDefs();

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(data, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
    }

    @Test
    public void listProcessDefsShouldReturnBizErrorWhenServiceThrows() {
        fakeService.error = new RuntimeException("查询失败");

        Result<List<ProcessDefVo>> result = controller.listProcessDefs();

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("查询失败", result.getMessage());
    }

    /**
     * 流程定义选项服务的手写替身。
     */
    private static class FakeApiProcessDefService implements ApiProcessDefService {
        private List<ProcessDefVo> result;
        private RuntimeException error;
        private int callCount;

        @Override
        public List<ProcessDefVo> listProcessDefs() {
            this.callCount++;
            if (error != null) {
                throw error;
            }
            return result;
        }
    }
}
