package com.cxt.vo;

/**
 * 首页图表通用数据项（U-18）。
 *
 * <p>按图表场景使用不同字段：业务系统分布用 name/todo/running/finished；
 * 流程 Top5 与超时节点分布用 name/count/systemName。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class HomeChartItemVo {

    /** 名称：系统名 / 流程名 / 节点名 */
    private String name;

    private String systemName;

    private long todo;

    private long running;

    private long finished;

    private long count;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public long getTodo() {
        return todo;
    }

    public void setTodo(long todo) {
        this.todo = todo;
    }

    public long getRunning() {
        return running;
    }

    public void setRunning(long running) {
        this.running = running;
    }

    public long getFinished() {
        return finished;
    }

    public void setFinished(long finished) {
        this.finished = finished;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
