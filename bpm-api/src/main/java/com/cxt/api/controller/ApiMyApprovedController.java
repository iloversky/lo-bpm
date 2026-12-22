package com.cxt.api.controller;

import com.cxt.api.common.ApiParamValidator;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MyApprovedQuery;
import com.cxt.api.service.ApiMyApprovedService;
import com.cxt.vo.ApprovedVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;

/**
 * 我的已办接口：GET /api/my/approved（U-09）。
 *
 * <p>新增接口，受 SessionInterceptor 保护；登录人固定取当前会话，
 * 返回统一 {@code Result}，异常转 JSON 失败响应而非纯文本。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@RestController
@RequestMapping("/api")
public class ApiMyApprovedController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiMyApprovedController.class);

    /** 我的已办查询服务 */
    @Resource
    private ApiMyApprovedService apiMyApprovedService;

    /**
     * 分页查询当前登录人实际审批过的流程实例。
     *
     * @param query   查询参数（status/busKey/pageNum/pageSize）
     * @param session 当前会话（取登录人）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/my/approved")
    public Result<PageResult<ApprovedVo>> listApproved(MyApprovedQuery query, HttpSession session) {
        LOGGER.debug("GET /api/my/approved，query={}", query);
        Result<PageResult<ApprovedVo>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiMyApprovedService.listApproved(loginUser, query));
        } catch (Exception e) {
            LOGGER.error("查询我的已办列表失败", e);
            String message = e.getMessage();
            return Result.fail(ResultCodeEnum.BIZ_ERROR,
                    message == null || message.trim().isEmpty() ? "查询我的已办列表失败" : message);
        }
    }
}
