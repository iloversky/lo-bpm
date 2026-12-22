package com.cxt.api.dto;

import com.cxt.api.common.PageParam;

/**
 * 我的已办列表查询参数，对应 GET /api/my/approved。
 *
 * <p>登录人固定取当前会话，不由前端传入；前端只可传运行状态与业务单号筛选。
 * 分页字段继承 {@link PageParam}。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class MyApprovedQuery extends PageParam {

    /** 运行状态（可选）：1=运行中，0=已结束，空=全部 */
    private String status;

    /** 业务单号（可选，模糊匹配） */
    private String busKey;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    @Override
    public String toString() {
        return "MyApprovedQuery{status=" + status + ", busKey=" + busKey + ", pageNum=" + getPageNum()
                + ", pageSize=" + getPageSize() + "}";
    }
}
