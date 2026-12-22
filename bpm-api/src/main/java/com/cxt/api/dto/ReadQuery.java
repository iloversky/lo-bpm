package com.cxt.api.dto;

import com.cxt.api.common.PageParam;

/**
 * 待阅 / 已阅列表查询参数（GET /api/my/read-todo、GET /api/my/read-done）。
 *
 * <p>登录人固定取当前会话，不由前端传入；前端只可传业务单号与知会来源类型筛选。
 * 分页字段继承 {@link PageParam}。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class ReadQuery extends PageParam {

    /** 业务单号（可选，模糊匹配） */
    private String busKey;

    /** 知会来源类型（可选）：USER / ROLE / STARTER / SUBMITTER / VAR */
    private String ccType;

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getCcType() {
        return ccType;
    }

    public void setCcType(String ccType) {
        this.ccType = ccType;
    }

    @Override
    public String toString() {
        return "ReadQuery{busKey=" + busKey + ", ccType=" + ccType + ", pageNum=" + getPageNum()
                + ", pageSize=" + getPageSize() + "}";
    }
}
