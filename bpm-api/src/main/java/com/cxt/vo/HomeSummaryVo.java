package com.cxt.vo;

import java.util.List;

/**
 * 首页工作台聚合数据（U-18）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class HomeSummaryVo {

    private HomeCountsVo counts;

    private List<HomeTimeoutTodoVo> timeoutTodos;

    private Charts charts;

    /** 当前登录人是否可用全局视图（环境变量白名单） */
    private boolean canViewAll;

    /** 本次查询范围：mine / all */
    private String scope;

    /** 图表数据集合 */
    public static class Charts {
        private List<HomeChartItemVo> bySystem;
        private List<HomeChartItemVo> byProcess;
        private List<HomeTrendVo> trend7d;
        private List<HomeChartItemVo> timeoutByNode;

        public List<HomeChartItemVo> getBySystem() {
            return bySystem;
        }

        public void setBySystem(List<HomeChartItemVo> bySystem) {
            this.bySystem = bySystem;
        }

        public List<HomeChartItemVo> getByProcess() {
            return byProcess;
        }

        public void setByProcess(List<HomeChartItemVo> byProcess) {
            this.byProcess = byProcess;
        }

        public List<HomeTrendVo> getTrend7d() {
            return trend7d;
        }

        public void setTrend7d(List<HomeTrendVo> trend7d) {
            this.trend7d = trend7d;
        }

        public List<HomeChartItemVo> getTimeoutByNode() {
            return timeoutByNode;
        }

        public void setTimeoutByNode(List<HomeChartItemVo> timeoutByNode) {
            this.timeoutByNode = timeoutByNode;
        }
    }

    public HomeCountsVo getCounts() {
        return counts;
    }

    public void setCounts(HomeCountsVo counts) {
        this.counts = counts;
    }

    public List<HomeTimeoutTodoVo> getTimeoutTodos() {
        return timeoutTodos;
    }

    public void setTimeoutTodos(List<HomeTimeoutTodoVo> timeoutTodos) {
        this.timeoutTodos = timeoutTodos;
    }

    public Charts getCharts() {
        return charts;
    }

    public void setCharts(Charts charts) {
        this.charts = charts;
    }

    public boolean isCanViewAll() {
        return canViewAll;
    }

    public void setCanViewAll(boolean canViewAll) {
        this.canViewAll = canViewAll;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }
}
