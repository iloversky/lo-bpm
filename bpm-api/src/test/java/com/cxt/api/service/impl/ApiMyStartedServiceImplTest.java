package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyStartedQuery;
import com.cxt.api.mapper.ApiMyStartedMapper;
import com.cxt.api.support.StartedInstanceGateway;
import com.cxt.api.support.StartedInstanceInfo;
import com.cxt.entity.ProcInstance;
import com.cxt.util.BusinessException;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 我的发起列表服务单测。
 *
 * <p>Mapper 使用手写 Fake 实现并反射注入，避开老版本 Mockito 在 JDK17 下的兼容问题。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiMyStartedServiceImplTest {

    private ApiMyStartedServiceImpl service;
    private FakeApiMyStartedMapper fakeMapper;
    private FakeStartedInstanceGateway fakeGateway;

    @Before
    public void setUp() throws Exception {
        service = new ApiMyStartedServiceImpl();
        fakeMapper = new FakeApiMyStartedMapper();
        fakeGateway = new FakeStartedInstanceGateway();
        Field field = ApiMyStartedServiceImpl.class.getDeclaredField("apiMyStartedMapper");
        field.setAccessible(true);
        field.set(service, fakeMapper);
        Field gatewayField = ApiMyStartedServiceImpl.class.getDeclaredField("startedInstanceGateway");
        gatewayField.setAccessible(true);
        gatewayField.set(service, fakeGateway);
    }

    @After
    public void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    public void listStartedShouldReturnPageResultWithTotal() {
        Page<ProcInstance> page = new Page<ProcInstance>();
        page.setTotal(3L);
        page.setPageNum(1);
        page.setPageSize(10);
        page.add(new ProcInstance());
        page.add(new ProcInstance());
        page.add(new ProcInstance());
        fakeMapper.result = page;

        MyStartedQuery query = new MyStartedQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ProcInstance> result = service.listStarted("ADMIN", query);

        Assert.assertEquals(3, result.getList().size());
        Assert.assertEquals(3L, result.getTotal());
        Assert.assertTrue(result.getPageNum() > 0);
        Assert.assertTrue(result.getPageSize() > 0);
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listStartedShouldPassStartUserAndFiltersToMapper() {
        Page<ProcInstance> page = new Page<ProcInstance>();
        page.setTotal(0L);
        fakeMapper.result = page;

        MyStartedQuery query = new MyStartedQuery();
        query.setStatus("1");
        query.setBusKey("  BX-001 ");
        query.setPageNum(2);
        query.setPageSize(5);
        service.listStarted(" ADMIN ", query);

        Assert.assertEquals("ADMIN", fakeMapper.startUser);
        Assert.assertEquals("1", fakeMapper.status);
        Assert.assertEquals("BX-001", fakeMapper.busKey);
    }

    @Test
    public void listStartedShouldHandleNullMapperResult() {
        fakeMapper.result = null;

        PageResult<ProcInstance> result = service.listStarted("ADMIN", new MyStartedQuery());

        Assert.assertNotNull(result.getList());
        Assert.assertTrue(result.getList().isEmpty());
        Assert.assertEquals(0L, result.getTotal());
    }

    @Test
    public void listStartedShouldHandleNullLoginUserAndNullQuery() {
        fakeMapper.result = null;

        PageResult<ProcInstance> result = service.listStarted(null, null);

        Assert.assertNotNull(result.getList());
        Assert.assertEquals("", fakeMapper.startUser);
        Assert.assertNull(fakeMapper.status);
        Assert.assertNull(fakeMapper.busKey);
    }

    @Test
    public void terminateShouldDeleteWhenStarterAndRunning() {
        fakeGateway.info = instance("25099", "ADMIN", false);

        service.terminate(" ADMIN ", " 25099 ", " 不再需要 ");

        Assert.assertEquals(1, fakeGateway.findCount);
        Assert.assertEquals("25099", fakeGateway.lastDeletedId);
        Assert.assertEquals("不再需要", fakeGateway.lastReason);
    }

    @Test
    public void terminateShouldUseDefaultReasonWhenCommentBlank() {
        fakeGateway.info = instance("25099", "ADMIN", false);

        service.terminate("ADMIN", "25099", "   ");

        Assert.assertEquals("发起人终止流程", fakeGateway.lastReason);
    }

    @Test
    public void terminateShouldRejectWhenOperatorIsNotStarter() {
        fakeGateway.info = instance("25099", "ADMIN", false);

        try {
            service.terminate("LISI", "25099", "reason");
            Assert.fail("非发起人应拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("仅发起人可以终止该流程", e.getMessage());
        }
        Assert.assertEquals(0, fakeGateway.deleteCount);
    }

    @Test
    public void terminateShouldRejectWhenInstanceEnded() {
        fakeGateway.info = instance("25099", "ADMIN", true);

        try {
            service.terminate("ADMIN", "25099", "reason");
            Assert.fail("已结束实例应拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("流程已结束，无法终止", e.getMessage());
        }
        Assert.assertEquals(0, fakeGateway.deleteCount);
    }

    @Test
    public void terminateShouldRejectWhenInstanceMissing() {
        fakeGateway.info = null;

        try {
            service.terminate("ADMIN", "99999", "reason");
            Assert.fail("不存在实例应拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("流程实例不存在", e.getMessage());
        }
        Assert.assertEquals(0, fakeGateway.deleteCount);
    }

    @Test
    public void terminateShouldRejectBlankArguments() {
        try {
            service.terminate("ADMIN", "  ", "reason");
            Assert.fail("空实例号应拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("流程实例号不能为空", e.getMessage());
        }
        try {
            service.terminate(" ", "25099", "reason");
            Assert.fail("空登录人应拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("未登录，无法终止流程", e.getMessage());
        }
        Assert.assertEquals(0, fakeGateway.findCount);
    }

    @Test
    public void terminateShouldWrapGatewayException() {
        fakeGateway.info = instance("25099", "ADMIN", false);
        fakeGateway.deleteError = new RuntimeException("实例已不存在");

        try {
            service.terminate("ADMIN", "25099", "reason");
            Assert.fail("引擎异常应转换为业务异常");
        } catch (BusinessException e) {
            Assert.assertEquals("终止流程失败：实例已不存在", e.getMessage());
        }
    }

    /** 构造成员实例信息 */
    private static StartedInstanceInfo instance(String procInstId, String startUser, boolean ended) {
        StartedInstanceInfo info = new StartedInstanceInfo();
        info.setProcInstId(procInstId);
        info.setStartUser(startUser);
        info.setEnded(ended);
        return info;
    }

    /**
     * 我的发起 Mapper 的手写替身。
     */
    private static class FakeApiMyStartedMapper implements ApiMyStartedMapper {
        private List<ProcInstance> result;
        private String startUser;
        private String status;
        private String busKey;
        private int callCount;

        @Override
        public List<ProcInstance> listStarted(String startUser, String status, String busKey) {
            this.callCount++;
            this.startUser = startUser;
            this.status = status;
            this.busKey = busKey;
            return result;
        }
    }

    /**
     * 实例网关的手写替身。
     */
    private static class FakeStartedInstanceGateway implements StartedInstanceGateway {
        private StartedInstanceInfo info;
        private RuntimeException deleteError;
        private int findCount;
        private int deleteCount;
        private String lastDeletedId;
        private String lastReason;

        @Override
        public StartedInstanceInfo findInstance(String procInstId) {
            this.findCount++;
            return info;
        }

        @Override
        public void deleteInstance(String procInstId, String reason) {
            this.deleteCount++;
            this.lastDeletedId = procInstId;
            this.lastReason = reason;
            if (deleteError != null) {
                throw deleteError;
            }
        }
    }
}
