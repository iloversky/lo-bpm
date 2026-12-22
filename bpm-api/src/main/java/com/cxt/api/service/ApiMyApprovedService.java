package com.cxt.api.service;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyApprovedQuery;
import com.cxt.vo.ApprovedVo;

/**
 * 我的已办列表服务。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiMyApprovedService {

    /**
     * 分页查询当前登录人实际审批过的流程实例。
     *
     * @param loginUser 会话登录人
     * @param query     筛选与分页参数
     * @return 分页结果
     */
    PageResult<ApprovedVo> listApproved(String loginUser, MyApprovedQuery query);
}
