package com.cxt.api.dto;

import com.cxt.api.common.PageParam;

/**
 * 流程实例列表查询参数，对应 GET /api/proc-insts。
 *
 * <p>字段名与前端契约一致（systemId/procName/busKey/submitter/status/pageNum/pageSize），
 * 分页字段继承 {@link PageParam}。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ProcInstListQuery extends PageParam {

    /** 系统 ID（可选） */
    private String systemId;

    /** 流程名称，模糊匹配（可选） */
    private String procName;

    /** 业务单号，模糊匹配（可选） */
    private String busKey;

    /** 提交人（可选） */
    private String submitter;

    /** 运行状态（可选） */
    private String status;

    public String getSystemId() {
        return systemId;
    }

    public void setSystemId(String systemId) {
        this.systemId = systemId;
    }

    public String getProcName() {
        return procName;
    }

    public void setProcName(String procName) {
        this.procName = procName;
    }

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getSubmitter() {
        return submitter;
    }

    public void setSubmitter(String submitter) {
        this.submitter = submitter;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
