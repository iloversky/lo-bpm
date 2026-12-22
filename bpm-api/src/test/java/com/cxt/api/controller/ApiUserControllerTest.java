package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.service.ApiUserService;
import com.cxt.vo.ParticipantVo;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户选择列表 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiUserControllerTest {

    private ApiUserController controller;
    private FakeApiUserService fakeService;

    public ApiUserControllerTest() throws Exception {
        controller = new ApiUserController();
        fakeService = new FakeApiUserService();
        Field field = ApiUserController.class.getDeclaredField("apiUserService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listUsersShouldReturnSuccessWithData() {
        List<ParticipantVo> data = new ArrayList<ParticipantVo>();
        ParticipantVo vo = new ParticipantVo();
        vo.setUsername("ZHANGSAN");
        vo.setRealname("张三");
        data.add(vo);
        fakeService.result = data;

        Result<List<ParticipantVo>> result = controller.listUsers("张");

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(data, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
        Assert.assertEquals("张", fakeService.lastKeyword);
    }

    @Test
    public void listUsersShouldPassNullKeywordAndReturnEmptyList() {
        fakeService.result = new ArrayList<ParticipantVo>();

        Result<List<ParticipantVo>> result = controller.listUsers(null);

        Assert.assertTrue(result.isSuccess());
        Assert.assertNotNull(result.getData());
        Assert.assertTrue(result.getData().isEmpty());
        Assert.assertNull(fakeService.lastKeyword);
    }

    /**
     * 用户服务的手写替身。
     */
    private static class FakeApiUserService implements ApiUserService {
        private List<ParticipantVo> result;
        private int callCount;
        private String lastKeyword;

        @Override
        public List<ParticipantVo> listUsers(String keyword) {
            this.callCount++;
            this.lastKeyword = keyword;
            return result;
        }
    }
}
