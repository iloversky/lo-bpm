package com.cxt.vo;

/**
 * 首页统计数量（U-18）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class HomeCountsVo {

    /** 我的待办数 */
    private long todo;

    /** 我的发起数 */
    private long started;

    /** 我的已办数 */
    private long approved;

    /** 我的待阅数：U-15 未实施，固定 0 */
    private long readTodo;

    /** 运行中实例数：我发起的、尚未结束的流程实例数（U-20） */
    private long runningInstances;

    /** 超时总数：到期日期已过的任务数，不受 Top5 截断影响；随 scope 变化（U-20） */
    private long timeoutTotal;

    public long getTodo() {
        return todo;
    }

    public void setTodo(long todo) {
        this.todo = todo;
    }

    public long getStarted() {
        return started;
    }

    public void setStarted(long started) {
        this.started = started;
    }

    public long getApproved() {
        return approved;
    }

    public void setApproved(long approved) {
        this.approved = approved;
    }

    public long getReadTodo() {
        return readTodo;
    }

    public void setReadTodo(long readTodo) {
        this.readTodo = readTodo;
    }

    public long getRunningInstances() {
        return runningInstances;
    }

    public void setRunningInstances(long runningInstances) {
        this.runningInstances = runningInstances;
    }

    public long getTimeoutTotal() {
        return timeoutTotal;
    }

    public void setTimeoutTotal(long timeoutTotal) {
        this.timeoutTotal = timeoutTotal;
    }
}
