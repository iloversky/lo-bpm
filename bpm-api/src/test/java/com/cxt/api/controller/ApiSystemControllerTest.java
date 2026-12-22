package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.service.ApiSystemService;
import com.cxt.entity.SystemType;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统别字典 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiSystemControllerTest {

    private ApiSystemController controller;
    private FakeApiSystemService fakeService;

    public ApiSystemControllerTest() throws Exception {
        controller = new ApiSystemController();
        fakeService = new FakeApiSystemService();
        Field field = ApiSystemController.class.getDeclaredField("apiSystemService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listSystemsShouldReturnSuccessWithData() {
        List<SystemType> data = new ArrayList<SystemType>();
        SystemType s = new SystemType();
        s.setId("1");
        s.setSysName("OA系统");
        data.add(s);
        fakeService.result = data;

        Result<List<SystemType>> result = controller.listSystems();

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(data, result.getData());
        Assert.assertEquals(1, data.size());
        Assert.assertEquals(1, fakeService.callCount);
    }

    @Test
    public void listSystemsShouldReturnSuccessWithEmptyList() {
        fakeService.result = new ArrayList<SystemType>();

        Result<List<SystemType>> result = controller.listSystems();

        Assert.assertTrue(result.isSuccess());
        Assert.assertNotNull(result.getData());
        Assert.assertTrue(result.getData().isEmpty());
    }

    /**
     * 系统别服务的手写替身。
     */
    private static class FakeApiSystemService implements ApiSystemService {
        private List<SystemType> result;
        private int callCount;

        @Override
        public List<SystemType> listSystems() {
            this.callCount++;
            return result;
        }
    }
}
