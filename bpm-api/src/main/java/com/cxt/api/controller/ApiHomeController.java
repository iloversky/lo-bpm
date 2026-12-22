package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.service.ApiHomeService;
import com.cxt.util.BusinessException;
import com.cxt.vo.HomeSummaryVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;

/**
 * 首页工作台聚合接口：GET /api/home/summary（U-18）。
 *
 * <p>新增接口，受 SessionInterceptor 保护；登录人固定取当前会话，
 * 管理员白名单校验在 Service 内完成，避免前端绕过 UI 直接取全局数据。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@RestController
@RequestMapping("/api")
public class ApiHomeController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiHomeController.class);

    /** 首页聚合服务 */
    @Resource
    private ApiHomeService apiHomeService;

    /**
     * 查询首页统计、超时待办与图表数据。
     *
     * @param scope   mine（默认）/ all（仅管理员）
     * @param session 当前会话（取登录人）
     * @return 统一响应
     */
    @GetMapping("/home/summary")
    public Result<HomeSummaryVo> summary(@RequestParam(required = false) String scope,
                                         HttpSession session) {
        LOGGER.debug("GET /api/home/summary，scope={}", scope);
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiHomeService.summary(loginUser, scope));
        } catch (BusinessException e) {
            return Result.fail(ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("查询首页聚合数据失败", e);
            String message = e.getMessage();
            return Result.fail(ResultCodeEnum.BIZ_ERROR,
                    message == null || message.trim().isEmpty() ? "查询首页数据失败" : message);
        }
    }
}
