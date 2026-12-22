package com.cxt.api.controller;

import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MyStartedQuery;
import com.cxt.api.dto.TerminateRequest;
import com.cxt.api.service.ApiMyStartedService;
import com.cxt.entity.ProcInstance;
import com.cxt.entity.User;
import com.cxt.util.BusinessException;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.mock.web.MockHttpSession;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * 我的发起列表 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiMyStartedControllerTest {

    private ApiMyStartedController controller;
    private FakeApiMyStartedService fakeService;

    public ApiMyStartedControllerTest() throws Exception {
        controller = new ApiMyStartedController();
        fakeService = new FakeApiMyStartedService();
        Field field = ApiMyStartedController.class.getDeclaredField("apiMyStartedService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listStartedShouldReturnSuccessWithLoginUserFromSession() {
        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        query.setStatus("1");
        PageResult<ProcInstance> page = new PageResult<ProcInstance>(new ArrayList<ProcInstance>(), 0L, 1, 10);
        fakeService.result = page;

        Result<PageResult<ProcInstance>> result = controller.listStarted(query, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(page, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertSame(query, fakeService.lastQuery);
    }

    @Test
    public void listStartedShouldTrimLoginUserWhenStoredAsString() {
        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, "  LISI ");
        fakeService.result = new PageResult<ProcInstance>(new ArrayList<ProcInstance>(), 0L, 1, 10);

        Result<PageResult<ProcInstance>> result = controller.listStarted(query, session);

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals("LISI", fakeService.lastLoginUser);
    }

    @Test
    public void listStartedShouldReturnNotLoginWhenSessionMissing() {
        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(10);

        Result<PageResult<ProcInstance>> result = controller.listStarted(query, new MockHttpSession());

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listStartedShouldReturnParamErrorWhenPageSizeInvalid() {
        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(0);

        Result<PageResult<ProcInstance>> result = controller.listStarted(query, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listStartedShouldReturnBizErrorWhenServiceThrows() {
        fakeService.error = new RuntimeException("数据库连接失败");
        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(10);

        Result<PageResult<ProcInstance>> result = controller.listStarted(query, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("数据库连接失败", result.getMessage());
    }

    @Test
    public void terminateShouldReturnSuccessAndPassSessionUser() {
        TerminateRequest request = new TerminateRequest();
        request.setProcInstId("25099");
        request.setComment("不再需要");

        Result<Boolean> result = controller.terminate(request, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(Boolean.TRUE, result.getData());
        Assert.assertEquals(1, fakeService.terminateCallCount);
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertEquals("25099", fakeService.lastProcInstId);
        Assert.assertEquals("不再需要", fakeService.lastComment);
    }

    @Test
    public void terminateShouldReturnParamErrorWhenProcInstIdBlank() {
        TerminateRequest request = new TerminateRequest();
        request.setProcInstId("   ");

        Result<Boolean> result = controller.terminate(request, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.terminateCallCount);
    }

    @Test
    public void terminateShouldReturnParamErrorWhenBodyMissing() {
        Result<Boolean> result = controller.terminate(null, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
    }

    @Test
    public void terminateShouldReturnNotLoginWhenSessionMissing() {
        TerminateRequest request = new TerminateRequest();
        request.setProcInstId("25099");

        Result<Boolean> result = controller.terminate(request, new MockHttpSession());

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.terminateCallCount);
    }

    @Test
    public void terminateShouldReturnBizErrorWhenBusinessExceptionThrown() {
        fakeService.terminateError = new BusinessException("仅发起人可以终止该流程");
        TerminateRequest request = new TerminateRequest();
        request.setProcInstId("25099");

        Result<Boolean> result = controller.terminate(request, sessionOf("LISI"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("仅发起人可以终止该流程", result.getMessage());
    }

    @Test
    public void terminateShouldReturnBizErrorWhenUnexpectedExceptionThrown() {
        fakeService.terminateError = new RuntimeException("引擎异常");
        TerminateRequest request = new TerminateRequest();
        request.setProcInstId("25099");

        Result<Boolean> result = controller.terminate(request, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("引擎异常", result.getMessage());
    }

    /** 构造已登录会话（与存量 UserController 登录写入结构一致） */
    private static MockHttpSession sessionOf(String userName) {
        MockHttpSession session = new MockHttpSession();
        User user = new User();
        user.setUserName(userName);
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, user);
        return session;
    }

    /**
     * 我的发起服务的手写替身。
     */
    private static class FakeApiMyStartedService implements ApiMyStartedService {
        private PageResult<ProcInstance> result;
        private RuntimeException error;
        private int callCount;
        private String lastLoginUser;
        private MyStartedQuery lastQuery;
        private RuntimeException terminateError;
        private int terminateCallCount;
        private String lastProcInstId;
        private String lastComment;

        @Override
        public PageResult<ProcInstance> listStarted(String loginUser, MyStartedQuery query) {
            this.callCount++;
            this.lastLoginUser = loginUser;
            this.lastQuery = query;
            if (error != null) {
                throw error;
            }
            return result;
        }

        @Override
        public void terminate(String loginUser, String procInstId, String comment) {
            this.terminateCallCount++;
            this.lastLoginUser = loginUser;
            this.lastProcInstId = procInstId;
            this.lastComment = comment;
            if (terminateError != null) {
                throw terminateError;
            }
        }
    }
}
