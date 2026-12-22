package com.cxt.api.service;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyStartedQuery;
import com.cxt.entity.ProcInstance;
import com.cxt.util.BusinessException;

/**
 * 我的发起查询与操作服务，供 GET /api/my/started 与 POST /api/my/terminate 使用。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiMyStartedService {

    /**
     * 分页查询指定发起人的流程实例列表。
     *
     * @param loginUser 当前登录人（来自会话，精确匹配发起人）
     * @param query     查询参数（运行状态、业务单号、分页）
     * @return 分页结果
     */
    PageResult<ProcInstance> listStarted(String loginUser, MyStartedQuery query);

    /**
     * 发起人终止本人发起的运行中流程实例。
     *
     * @param loginUser  当前登录人（来自会话）
     * @param procInstId 流程实例号
     * @param comment    终止原因（空时使用默认原因）
     * @throws BusinessException 参数缺失、实例不存在、已结束、非发起人或引擎操作失败（中文提示）
     */
    void terminate(String loginUser, String procInstId, String comment) throws BusinessException;
}
