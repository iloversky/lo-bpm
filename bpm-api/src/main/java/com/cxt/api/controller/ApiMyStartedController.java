package com.cxt.api.controller;

import com.cxt.api.common.ApiParamValidator;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MyStartedQuery;
import com.cxt.api.dto.TerminateRequest;
import com.cxt.api.service.ApiMyStartedService;
import com.cxt.entity.ProcInstance;
import com.cxt.util.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;

/**
 * 我的发起接口：GET /api/my/started（列表）、POST /api/my/terminate（发起人终止）。
 *
 * <p>新增接口，受现有 SessionInterceptor 保护（/api/** 不在白名单）；
 * 发起人/操作人固定取当前会话登录人，返回统一 {@code Result}。
 * 异常统一转为 JSON 失败响应，避免落入全局异常处理返回纯文本破坏契约。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@RestController
@RequestMapping("/api")
public class ApiMyStartedController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiMyStartedController.class);

    /** 我的发起查询与操作服务 */
    @Resource
    private ApiMyStartedService apiMyStartedService;

    /**
     * 分页查询当前登录人发起的流程实例。
     *
     * @param query   查询参数（status/busKey/pageNum/pageSize）
     * @param session 当前会话（取登录人）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/my/started")
    public Result<PageResult<ProcInstance>> listStarted(MyStartedQuery query, HttpSession session) {
        LOGGER.debug("GET /api/my/started，query={}", query);
        Result<PageResult<ProcInstance>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiMyStartedService.listStarted(loginUser, query));
        } catch (Exception e) {
            LOGGER.error("查询我的发起列表失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询我的发起列表失败"));
        }
    }

    /**
     * 发起人终止本人发起的运行中流程实例。
     *
     * @param request 请求体（procInstId、comment）
     * @param session 当前会话（取登录人）
     * @return 统一响应，成功 data 为 true
     */
    @PostMapping("/my/terminate")
    public Result<Boolean> terminate(@RequestBody(required = false) TerminateRequest request, HttpSession session) {
        LOGGER.debug("POST /api/my/terminate，procInstId={}", request == null ? null : request.getProcInstId());
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        if (request == null || request.getProcInstId() == null || request.getProcInstId().trim().isEmpty()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "流程实例号不能为空");
        }
        try {
            apiMyStartedService.terminate(loginUser, request.getProcInstId(), request.getComment());
            return Result.success(true);
        } catch (BusinessException e) {
            return Result.fail(ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("终止流程失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "终止流程失败"));
        }
    }

    /** 取异常消息，空时用兜底文案 */
    private static String messageOf(Exception e, String fallback) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? fallback : message;
    }
}
