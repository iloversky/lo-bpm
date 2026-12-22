package com.cxt.api.service;

import com.cxt.vo.HomeSummaryVo;

/**
 * 首页工作台聚合服务（U-18）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiHomeService {

    /**
     * 汇总首页统计、超时待办与图表数据。
     *
     * @param loginUser 会话登录人
     * @param scope     mine（默认）/ all（仅管理员白名单允许）
     * @return 首页聚合数据
     */
    HomeSummaryVo summary(String loginUser, String scope);
}
