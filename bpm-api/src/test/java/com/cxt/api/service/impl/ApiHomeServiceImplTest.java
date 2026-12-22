package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiHomeMapper;
import com.cxt.util.BusinessException;
import com.cxt.vo.HomeChartItemVo;
import com.cxt.vo.HomeSummaryVo;
import com.cxt.vo.HomeTimeoutTodoVo;
import com.cxt.vo.HomeTrendVo;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 首页聚合服务单测（U-18）。
 *
 * <p>重点覆盖：C-16 修订口径（只看 DUE_DATE_、未配置不算超时）、本人/全局范围、
 * 白名单权限、Top5 截断与 7 日趋势分桶。使用手写 Fake Mapper，不依赖数据库。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiHomeServiceImplTest {

    private ApiHomeServiceImpl service;
    private FakeApiHomeMapper fakeMapper;

    public ApiHomeServiceImplTest() throws Exception {
        service = new ApiHomeServiceImpl();
        fakeMapper = new FakeApiHomeMapper();
        Field field = ApiHomeServiceImpl.class.getDeclaredField("apiHomeMapper");
        field.setAccessible(true);
        field.set(service, fakeMapper);
    }

    @Test
    public void summaryShouldAggregateCountsAndTimeoutTop5() {
        fakeMapper.todo = 3L;
        fakeMapper.started = 12L;
        fakeMapper.approved = 9L;
        fakeMapper.timeouts = timeoutsWithHours(2, 5, 1, 10, 3, 4);
        fakeMapper.bySystem.add(chartItem("演示", 1, 2, 3));
        for (int i = 1; i <= 6; i++) {
            HomeChartItemVo item = new HomeChartItemVo();
            item.setName("流程" + i);
            item.setCount(i);
            fakeMapper.byProcess.add(item);
        }
        HomeTrendVo today = new HomeTrendVo();
        today.setStartTime(new Date());
        today.setEndTime(new Date());
        HomeTrendVo old = new HomeTrendVo();
        old.setStartTime(new Date(System.currentTimeMillis() - 10L * 24 * 3600 * 1000));
        fakeMapper.trendTimes.add(today);
        fakeMapper.trendTimes.add(old);

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        Assert.assertEquals(3L, vo.getCounts().getTodo());
        Assert.assertEquals(12L, vo.getCounts().getStarted());
        Assert.assertEquals(9L, vo.getCounts().getApproved());
        Assert.assertEquals(0L, vo.getCounts().getReadTodo());
        Assert.assertEquals("mine", vo.getScope());
        Assert.assertEquals("ADMIN", fakeMapper.lastTimeoutLoginUser);
        Assert.assertEquals(5, vo.getTimeoutTodos().size());
        Assert.assertEquals(10L, vo.getTimeoutTodos().get(0).getOverdueHours());
        Assert.assertEquals(2L, vo.getTimeoutTodos().get(4).getOverdueHours());
        Assert.assertEquals(1, vo.getCharts().getBySystem().size());
        Assert.assertEquals(5, vo.getCharts().getByProcess().size());
        Assert.assertEquals("流程6", vo.getCharts().getByProcess().get(0).getName());
        Assert.assertEquals(ApiHomeServiceImpl.TREND_DAYS, vo.getCharts().getTrend7d().size());
        HomeTrendVo lastDay = vo.getCharts().getTrend7d().get(ApiHomeServiceImpl.TREND_DAYS - 1);
        Assert.assertEquals(1L, lastDay.getStarted());
        Assert.assertEquals(1L, lastDay.getFinished());
    }

    @Test
    public void summaryShouldSkipRowsWithoutDueDateOrFutureDueDate() {
        HomeTimeoutTodoVo noDue = new HomeTimeoutTodoVo();
        noDue.setTaskId("NO-DUE");
        HomeTimeoutTodoVo future = new HomeTimeoutTodoVo();
        future.setTaskId("FUTURE");
        future.setDueDate(new Date(System.currentTimeMillis() + 3600 * 1000));
        HomeTimeoutTodoVo overdue = new HomeTimeoutTodoVo();
        overdue.setTaskId("OVERDUE");
        overdue.setDueDate(new Date(System.currentTimeMillis() - 3 * 3600 * 1000));
        fakeMapper.timeouts.add(noDue);
        fakeMapper.timeouts.add(future);
        fakeMapper.timeouts.add(overdue);

        HomeSummaryVo vo = service.summary("ADMIN", null);

        Assert.assertEquals(1, vo.getTimeoutTodos().size());
        Assert.assertEquals("OVERDUE", vo.getTimeoutTodos().get(0).getTaskId());
        Assert.assertEquals(3L, vo.getTimeoutTodos().get(0).getOverdueHours());
        Assert.assertEquals("mine", vo.getScope());
    }

    @Test
    public void summaryShouldGroupTimeoutByNodeAndSystem() {
        fakeMapper.timeouts = timeoutsWithHours(1);
        fakeMapper.timeouts.get(0).setNodeName("部门领导审批");
        fakeMapper.timeouts.get(0).setSystemName("演示");
        fakeMapper.timeouts.add(timeoutWithHours(2, "部门领导审批", "演示"));
        fakeMapper.timeouts.add(timeoutWithHours(3, "直线领导审批", "演示"));

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        Assert.assertEquals(2, vo.getCharts().getTimeoutByNode().size());
        HomeChartItemVo deptGroup = findByName(vo.getCharts().getTimeoutByNode(), "部门领导审批");
        Assert.assertNotNull(deptGroup);
        Assert.assertEquals(2L, deptGroup.getCount());
        Assert.assertEquals("演示", deptGroup.getSystemName());
        Assert.assertEquals(1L, findByName(vo.getCharts().getTimeoutByNode(), "直线领导审批").getCount());
    }

    @Test
    public void summaryShouldTreatNullMapperListsAsEmpty() {
        fakeMapper.timeouts = null;
        fakeMapper.bySystem = null;
        fakeMapper.byProcess = null;
        fakeMapper.trendTimes = null;

        HomeSummaryVo vo = service.summary("LISI", "mine");

        Assert.assertTrue(vo.getTimeoutTodos().isEmpty());
        Assert.assertTrue(vo.getCharts().getBySystem().isEmpty());
        Assert.assertTrue(vo.getCharts().getByProcess().isEmpty());
        Assert.assertTrue(vo.getCharts().getTimeoutByNode().isEmpty());
        Assert.assertEquals(ApiHomeServiceImpl.TREND_DAYS, vo.getCharts().getTrend7d().size());
        Assert.assertFalse(vo.isCanViewAll());
    }

    @Test
    public void summaryShouldAllowAllScopeForAdmin() {
        if (!ApiHomeServiceImpl.isAdmin("ADMIN")) {
            return;
        }
        HomeSummaryVo vo = service.summary("ADMIN", "ALL");
        Assert.assertEquals("all", vo.getScope());
        Assert.assertTrue(vo.isCanViewAll());
        Assert.assertNull(fakeMapper.lastTimeoutLoginUser);
    }

    @Test
    public void summaryShouldRejectAllScopeForNonAdmin() {
        try {
            service.summary("LISI", "all");
            Assert.fail("非管理员不应查看全局超时待办");
        } catch (BusinessException e) {
            Assert.assertEquals("无权查看全局超时待办", e.getMessage());
        }
    }

    @Test
    public void summaryShouldRejectUnknownScope() {
        try {
            service.summary("ADMIN", "everyone");
            Assert.fail("非法范围应被拒绝");
        } catch (BusinessException e) {
            Assert.assertEquals("查询范围参数错误，仅支持 mine 或 all", e.getMessage());
        }
    }

    /** U-20：运行中实例数与超时总数进入统计卡 */
    @Test
    public void summaryShouldExposeRunningAndTimeoutCounts() {
        fakeMapper.runningInstances = 7L;
        fakeMapper.timeouts = timeoutsWithHours(1, 2, 3, 4);

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        Assert.assertEquals(7L, vo.getCounts().getRunningInstances());
        // U-24：超时总数由超时集合派生，不再依赖独立的 COUNT SQL
        Assert.assertEquals(4L, vo.getCounts().getTimeoutTotal());
        // 运行中实例数按「我发起的」统计，始终带登录人，不随 scope 放开
        Assert.assertEquals("ADMIN", fakeMapper.lastRunningLoginUser);
        // 超时列表在本人范围下同样按登录人过滤
        Assert.assertEquals("ADMIN", fakeMapper.lastTimeoutLoginUser);
    }

    /** U-20：全局范围下超时总数放开登录人过滤，运行中实例数仍按本人 */
    @Test
    public void summaryShouldOpenTimeoutTotalForAdminGlobalScope() {
        if (!ApiHomeServiceImpl.isAdmin("ADMIN")) {
            return;
        }
        fakeMapper.runningInstances = 3L;
        fakeMapper.timeouts = timeoutsWithHours(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);

        HomeSummaryVo vo = service.summary("ADMIN", "all");

        Assert.assertEquals(11L, vo.getCounts().getTimeoutTotal());
        Assert.assertNull(fakeMapper.lastTimeoutLoginUser);
        Assert.assertEquals("ADMIN", fakeMapper.lastRunningLoginUser);
        Assert.assertEquals(3L, vo.getCounts().getRunningInstances());
    }

    /** U-24：超时总数与 Top5 列表同源——列表截断到 Top5 时总数仍保留真实值 */
    @Test
    public void summaryShouldKeepTimeoutTotalBeyondTop5() {
        fakeMapper.timeouts = timeoutsWithHours(1, 2, 3, 4, 5, 6);

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        Assert.assertEquals(5, vo.getTimeoutTodos().size());
        Assert.assertEquals(6L, vo.getCounts().getTimeoutTotal());
    }

    /**
     * U-24：超时总量、节点分布加总、列表条数三者必须来自同一份集合。
     *
     * <p>这是本次修复的核心断言：此前节点分布由「已截断的 Top5 列表」聚合，
     * 全局范围下会出现「总量 9 / 节点加总 5 / 列表 5」的对不上。</p>
     */
    @Test
    public void summaryShouldKeepTimeoutTotalNodeSumAndListConsistent() {
        fakeMapper.timeouts = new ArrayList<HomeTimeoutTodoVo>();
        // 造 7 条：三个节点分布（2 + 3 + 2），列表按 Top5 截断
        for (int i = 0; i < 2; i++) {
            fakeMapper.timeouts.add(timeoutWithHours(10 - i, "部门领导审批", "演示"));
        }
        for (int i = 0; i < 3; i++) {
            fakeMapper.timeouts.add(timeoutWithHours(8 - i, "财务审核", "演示"));
        }
        for (int i = 0; i < 2; i++) {
            fakeMapper.timeouts.add(timeoutWithHours(5 - i, "总经理审批", "财务"));
        }

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        // 超时总量 = 全量条数
        Assert.assertEquals(7L, vo.getCounts().getTimeoutTotal());
        // 列表按 Top5 截断
        Assert.assertEquals(5, vo.getTimeoutTodos().size());
        // 节点分布基于全量聚合，加总必须等于超时总量
        long nodeSum = 0L;
        for (HomeChartItemVo item : vo.getCharts().getTimeoutByNode()) {
            nodeSum += item.getCount();
        }
        Assert.assertEquals(7L, nodeSum);
        Assert.assertEquals(3, vo.getCharts().getTimeoutByNode().size());
    }

    /** U-24：节点分布按数量倒序，便于定位高发节点 */
    @Test
    public void summaryShouldSortTimeoutByNodeByCountDesc() {
        fakeMapper.timeouts = new ArrayList<HomeTimeoutTodoVo>();
        fakeMapper.timeouts.add(timeoutWithHours(1, "低频节点", "演示"));
        fakeMapper.timeouts.add(timeoutWithHours(2, "高频节点", "演示"));
        fakeMapper.timeouts.add(timeoutWithHours(3, "高频节点", "演示"));

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        List<HomeChartItemVo> nodes = vo.getCharts().getTimeoutByNode();
        Assert.assertEquals(2, nodes.size());
        Assert.assertEquals("高频节点", nodes.get(0).getName());
        Assert.assertEquals(2L, nodes.get(0).getCount());
        Assert.assertEquals("低频节点", nodes.get(1).getName());
        Assert.assertEquals(1L, nodes.get(1).getCount());
    }

    /** U-24：JOIN 扇出导致同一任务查出多行时按 taskId 去重，总量不被虚高 */
    @Test
    public void summaryShouldDeduplicateTimeoutRowsByTaskId() {
        fakeMapper.timeouts = new ArrayList<HomeTimeoutTodoVo>();
        HomeTimeoutTodoVo first = timeoutWithHours(3, "部门领导审批", "演示");
        first.setTaskId("DUP-1");
        HomeTimeoutTodoVo duplicate = timeoutWithHours(3, "部门领导审批", "演示");
        duplicate.setTaskId("DUP-1");
        HomeTimeoutTodoVo other = timeoutWithHours(2, "财务审核", "演示");
        other.setTaskId("DUP-2");
        fakeMapper.timeouts.add(first);
        fakeMapper.timeouts.add(duplicate);
        fakeMapper.timeouts.add(other);

        HomeSummaryVo vo = service.summary("ADMIN", "mine");

        Assert.assertEquals(2L, vo.getCounts().getTimeoutTotal());
        Assert.assertEquals(2, vo.getTimeoutTodos().size());
    }

    private static HomeChartItemVo findByName(List<HomeChartItemVo> rows, String name) {
        for (HomeChartItemVo row : rows) {
            if (name.equals(row.getName())) {
                return row;
            }
        }
        return null;
    }

    private static HomeChartItemVo chartItem(String name, long todo, long running, long finished) {
        HomeChartItemVo item = new HomeChartItemVo();
        item.setName(name);
        item.setTodo(todo);
        item.setRunning(running);
        item.setFinished(finished);
        return item;
    }

    private static List<HomeTimeoutTodoVo> timeoutsWithHours(long... hours) {
        List<HomeTimeoutTodoVo> rows = new ArrayList<HomeTimeoutTodoVo>();
        for (long h : hours) {
            rows.add(timeoutWithHours(h, "Leader", "演示"));
        }
        return rows;
    }

    private static HomeTimeoutTodoVo timeoutWithHours(long hours, String node, String system) {
        HomeTimeoutTodoVo row = new HomeTimeoutTodoVo();
        row.setTaskId("T" + hours);
        row.setNodeName(node);
        row.setSystemName(system);
        row.setDueDate(new Date(System.currentTimeMillis() - hours * 3600 * 1000));
        return row;
    }

    /** 手写 Fake Mapper，避免引入 Mockito */
    private static class FakeApiHomeMapper implements ApiHomeMapper {
        private long todo;
        private long started;
        private long approved;
        private long readTodo;
        private long runningInstances;
        private List<HomeTimeoutTodoVo> timeouts = new ArrayList<HomeTimeoutTodoVo>();
        private List<HomeChartItemVo> bySystem = new ArrayList<HomeChartItemVo>();
        private List<HomeChartItemVo> byProcess = new ArrayList<HomeChartItemVo>();
        private List<HomeTrendVo> trendTimes = new ArrayList<HomeTrendVo>();
        private String lastTimeoutLoginUser;
        private String lastRunningLoginUser;

        @Override
        public long countTodo(String loginUser) {
            return todo;
        }

        @Override
        public long countStarted(String loginUser) {
            return started;
        }

        @Override
        public long countApproved(String loginUser) {
            return approved;
        }

        @Override
        public long countReadTodo(String loginUser) {
            return readTodo;
        }

        @Override
        public long countRunningInstances(String loginUser) {
            lastRunningLoginUser = loginUser;
            return runningInstances;
        }

        @Override
        public List<HomeTimeoutTodoVo> listTimeoutTodos(Date now, String loginUser) {
            lastTimeoutLoginUser = loginUser;
            return timeouts;
        }

        @Override
        public List<HomeChartItemVo> countBySystem() {
            return bySystem;
        }

        @Override
        public List<HomeChartItemVo> countByProcess() {
            return byProcess;
        }

        @Override
        public List<HomeTrendVo> listTrendTimes() {
            return trendTimes;
        }
    }
}
