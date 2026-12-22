package com.cxt.api.controller;

import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MarkReadRequest;
import com.cxt.api.dto.ReadQuery;
import com.cxt.api.service.ApiReadService;
import com.cxt.api.service.impl.ApiReadServiceImpl;
import com.cxt.util.BusinessException;
import com.cxt.vo.ReadRecordVo;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.mock.web.MockHttpSession;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 待阅 / 已阅接口 Controller 单测（U-16 / U-17）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class ApiMyReadControllerTest {

    private ApiMyReadController controller;
    private FakeApiReadService fakeService;

    public ApiMyReadControllerTest() throws Exception {
        controller = new ApiMyReadController();
        fakeService = new FakeApiReadService();
        Field field = ApiMyReadController.class.getDeclaredField("apiReadService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void listTodoShouldPassTrimmedLoginUserAndQuery() {
        PageResult<ReadRecordVo> page = new PageResult<ReadRecordVo>();
        fakeService.todo = page;
        ReadQuery query = new ReadQuery();
        query.setBusKey("B1");
        query.setCcType("USER");

        Result<PageResult<ReadRecordVo>> result = controller.listTodo(query, sessionOf(" ADMIN "));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(page, result.getData());
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertSame(query, fakeService.lastQuery);
        Assert.assertEquals(1, fakeService.todoCount);
    }

    @Test
    public void listTodoShouldReturnParamErrorOnInvalidPage() {
        ReadQuery query = new ReadQuery();
        query.setPageSize(0);

        Result<PageResult<ReadRecordVo>> result = controller.listTodo(query, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.todoCount);
    }

    @Test
    public void listTodoShouldReturnNotLoginWhenSessionMissing() {
        Result<PageResult<ReadRecordVo>> result = controller.listTodo(new ReadQuery(), new MockHttpSession());

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.todoCount);
    }

    @Test
    public void listDoneShouldMapBusinessExceptionToBizError() {
        fakeService.error = new BusinessException("查询已阅失败");

        Result<PageResult<ReadRecordVo>> result = controller.listDone(new ReadQuery(), sessionOf("LISI"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("查询已阅失败", result.getMessage());
    }

    @Test
    public void listDoneShouldFallbackMessageWhenExceptionHasNoMessage() {
        fakeService.error = new BusinessException("");

        Result<PageResult<ReadRecordVo>> result = controller.listDone(new ReadQuery(), sessionOf("LISI"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals("查询已阅列表失败", result.getMessage());
    }

    @Test
    public void markReadShouldReturnUpdatedCount() {
        fakeService.updated = 2;
        MarkReadRequest body = new MarkReadRequest();
        body.setIds(Arrays.asList("r1", "r2"));

        Result<Integer> result = controller.markRead(body, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(Integer.valueOf(2), result.getData());
        Assert.assertEquals(Arrays.asList("r1", "r2"), fakeService.lastIds);
    }

    @Test
    public void markReadShouldRejectEmptyIds() {
        MarkReadRequest body = new MarkReadRequest();
        body.setIds(Collections.<String>emptyList());

        Result<Integer> result = controller.markRead(body, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertTrue(result.getMessage().contains("ids"));
        Assert.assertEquals(0, fakeService.markCount);
    }

    @Test
    public void markReadShouldRejectNullBody() {
        Result<Integer> result = controller.markRead(null, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
    }

    @Test
    public void markReadShouldRejectOverMaxSize() {
        List<String> ids = new ArrayList<String>();
        for (int i = 0; i <= ApiReadServiceImpl.MAX_MARK_SIZE; i++) {
            ids.add("r" + i);
        }
        MarkReadRequest body = new MarkReadRequest();
        body.setIds(ids);

        Result<Integer> result = controller.markRead(body, sessionOf("ADMIN"));

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertTrue(result.getMessage().contains(String.valueOf(ApiReadServiceImpl.MAX_MARK_SIZE)));
        Assert.assertEquals(0, fakeService.markCount);
    }

    @Test
    public void markReadShouldReturnNotLoginWhenSessionMissing() {
        MarkReadRequest body = new MarkReadRequest();
        body.setIds(Collections.singletonList("r1"));

        Result<Integer> result = controller.markRead(body, new MockHttpSession());

        Assert.assertFalse(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.markCount);
    }

    /** 构造带登录人的会话 */
    private MockHttpSession sessionOf(String loginUser) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, loginUser);
        return session;
    }

    /**
     * 假服务：只记录调用，便于断言 Controller 的参数校验与异常映射。
     */
    private static class FakeApiReadService implements ApiReadService {

        private PageResult<ReadRecordVo> todo = new PageResult<ReadRecordVo>();
        private BusinessException error;
        private int updated;
        private String lastLoginUser;
        private ReadQuery lastQuery;
        private List<String> lastIds;
        private int todoCount;
        private int markCount;

        @Override
        public PageResult<ReadRecordVo> listTodo(String loginUser, ReadQuery query) {
            todoCount++;
            lastLoginUser = loginUser;
            lastQuery = query;
            if (error != null) {
                throw error;
            }
            return todo;
        }

        @Override
        public PageResult<ReadRecordVo> listDone(String loginUser, ReadQuery query) {
            lastLoginUser = loginUser;
            lastQuery = query;
            if (error != null) {
                throw error;
            }
            return new PageResult<ReadRecordVo>();
        }

        @Override
        public int markRead(String loginUser, List<String> ids) {
            markCount++;
            lastLoginUser = loginUser;
            lastIds = ids;
            return updated;
        }
    }
}
