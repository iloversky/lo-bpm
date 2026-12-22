package com.cxt.api.support;

/**
 * 流程实例终止前查询到的最小信息（发起人、是否已结束）。
 *
 * <p>把 Flowable 的 HistoricProcessInstance 收敛为领域内简单对象，
 * 便于服务层单测用简单 Fake 覆盖，不直接依赖 Flowable 查询接口。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class StartedInstanceInfo {

    /** 流程实例号 */
    private String procInstId;

    /** 发起人登录名 */
    private String startUser;

    /** 是否已结束 */
    private boolean ended;

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
    }

    public String getStartUser() {
        return startUser;
    }

    public void setStartUser(String startUser) {
        this.startUser = startUser;
    }

    public boolean isEnded() {
        return ended;
    }

    public void setEnded(boolean ended) {
        this.ended = ended;
    }
}
