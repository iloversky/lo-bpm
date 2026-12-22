package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.service.ApiHomeService;
import com.cxt.util.BusinessException;
import com.cxt.vo.HomeSummaryVo;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.mock.web.MockHttpSession;

import java.lang.reflect.Field;

/**
 * 首页聚合接口 Controller 单测（U-18）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiHomeControllerTest {

    private ApiHomeController controller;
    private FakeApiHomeService fakeService;

    public ApiHomeControllerTest() throws Exception {
        controller = new ApiHomeController();
        fakeService = new FakeApiHomeService();
        Field field = ApiHomeController.class.getDeclaredField("apiHomeService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void summaryShouldReturnSuccessWithSessionLoginUser() {
        HomeSummaryVo vo = new HomeSummaryVo();
        fakeService.result = vo;

        Result<HomeSummaryVo> result = controller.summary("mine", sessionOf(" ADMIN "));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertEquals("mine", fakeService.lastScope);
    }

    @Test
    public void summaryShouldPassNullScope() {
        controller.summary(null, sessionOf("ADMIN"));
        Assert.assertNull(fakeService.lastScope);
        Assert.assertEquals(1, fakeService.callCount);
    }

    @Test
    public void summaryShouldReturnNotLoginWhenSessionMissing() {
        Result<HomeSummaryVo> result = controller.summary("mine", new MockHttpSession());
        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void summaryShouldMapBusinessExceptionToBizError() {
        fakeService.error = new BusinessException("无权查看全局超时待办");
        Result<HomeSummaryVo> result = controller.summary("all", sessionOf("LISI"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("无权查看全局超时待办", result.getMessage());
    }

    @Test
    public void summaryShouldMapUnknownExceptionToBizError() {
        fakeService.error = new RuntimeException("数据库不可用");
        Result<HomeSummaryVo> result = controller.summary("mine", sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("数据库不可用", result.getMessage());
    }

    @Test
    public void summaryShouldUseDefaultMessageWhenExceptionMessageEmpty() {
        fakeService.error = new RuntimeException();
        Result<HomeSummaryVo> result = controller.summary("mine", sessionOf("ADMIN"));
        Assert.assertEquals("查询首页数据失败", result.getMessage());
    }

    private static MockHttpSession sessionOf(String user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, user);
        return session;
    }

    /** 手写 Fake 服务，避免引入 Mockito */
    private static class FakeApiHomeService implements ApiHomeService {
        private HomeSummaryVo result;
        private RuntimeException error;
        private String lastLoginUser;
        private String lastScope;
        private int callCount;

        @Override
        public HomeSummaryVo summary(String loginUser, String scope) {
            callCount++;
            lastLoginUser = loginUser;
            lastScope = scope;
            if (error != null) {
                throw error;
            }
            return result;
        }
    }
}
