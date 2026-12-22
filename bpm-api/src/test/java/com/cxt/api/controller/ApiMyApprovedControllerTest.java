package com.cxt.api.controller;

import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MyApprovedQuery;
import com.cxt.api.service.ApiMyApprovedService;
import com.cxt.entity.User;
import com.cxt.vo.ApprovedVo;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.mock.web.MockHttpSession;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * 我的已办列表 Controller 单测（U-09）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiMyApprovedControllerTest {

    private ApiMyApprovedController controller;
    private FakeApiMyApprovedService fakeService;

    public ApiMyApprovedControllerTest() throws Exception {
        controller = new ApiMyApprovedController();
        fakeService = new FakeApiMyApprovedService();
        Field field = ApiMyApprovedController.class.getDeclaredField("apiMyApprovedService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listApprovedShouldReturnSuccessWithSessionLoginUser() {
        MyApprovedQuery query = new MyApprovedQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        query.setStatus("1");
        PageResult<ApprovedVo> page = new PageResult<ApprovedVo>(new ArrayList<ApprovedVo>(), 0L, 1, 10);
        fakeService.result = page;

        Result<PageResult<ApprovedVo>> result = controller.listApproved(query, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertSame(page, result.getData());
        Assert.assertEquals(1, fakeService.callCount);
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertSame(query, fakeService.lastQuery);
    }

    @Test
    public void listApprovedShouldTrimStringLoginUser() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, "  LISI ");
        fakeService.result = new PageResult<ApprovedVo>(new ArrayList<ApprovedVo>(), 0L, 1, 10);

        Result<PageResult<ApprovedVo>> result =
                controller.listApproved(new MyApprovedQuery(), session);

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals("LISI", fakeService.lastLoginUser);
    }

    @Test
    public void listApprovedShouldReturnNotLoginWhenSessionMissing() {
        Result<PageResult<ApprovedVo>> result =
                controller.listApproved(new MyApprovedQuery(), new MockHttpSession());

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listApprovedShouldReturnParamErrorWhenPageInvalid() {
        MyApprovedQuery query = new MyApprovedQuery();
        query.setPageNum(1);
        query.setPageSize(0);

        Result<PageResult<ApprovedVo>> result = controller.listApproved(query, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.callCount);
    }

    @Test
    public void listApprovedShouldReturnBizErrorWhenServiceThrows() {
        fakeService.error = new RuntimeException("数据库连接失败");

        Result<PageResult<ApprovedVo>> result =
                controller.listApproved(new MyApprovedQuery(), sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("数据库连接失败", result.getMessage());
    }

    /** 构造已登录会话（与存量 UserController 登录写入结构一致） */
    private static MockHttpSession sessionOf(String userName) {
        MockHttpSession session = new MockHttpSession();
        User user = new User();
        user.setUserName(userName);
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, user);
        return session;
    }

    /** 我的已办服务的手写替身 */
    private static class FakeApiMyApprovedService implements ApiMyApprovedService {
        private PageResult<ApprovedVo> result;
        private RuntimeException error;
        private int callCount;
        private String lastLoginUser;
        private MyApprovedQuery lastQuery;

        @Override
        public PageResult<ApprovedVo> listApproved(String loginUser, MyApprovedQuery query) {
            this.callCount++;
            this.lastLoginUser = loginUser;
            this.lastQuery = query;
            if (error != null) {
                throw error;
            }
            return result;
        }
    }
}
