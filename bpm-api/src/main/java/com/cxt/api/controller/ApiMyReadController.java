package com.cxt.api.controller;

import com.cxt.api.common.ApiParamValidator;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.MarkReadRequest;
import com.cxt.api.dto.ReadQuery;
import com.cxt.api.service.ApiReadService;
import com.cxt.api.service.impl.ApiReadServiceImpl;
import com.cxt.vo.ReadRecordVo;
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
 * 待阅 / 已阅接口（U-15b）。
 *
 * <p>三个接口：待阅分页、已阅分页、标记已阅。登录人固定取会话，
 * 受 SessionInterceptor 保护；异常统一转 {@code Result} 失败响应。</p>
 *
 * <ul>
 *   <li>GET  /api/my/read-todo?pageNum&amp;pageSize&amp;busKey&amp;ccType</li>
 *   <li>GET  /api/my/read-done?pageNum&amp;pageSize&amp;busKey&amp;ccType</li>
 *   <li>POST /api/my/read  body {"ids":["..."]}</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@RestController
@RequestMapping("/api")
public class ApiMyReadController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiMyReadController.class);

    /** 待阅 / 已阅服务 */
    @Resource
    private ApiReadService apiReadService;

    /**
     * 分页查询当前登录人的待阅列表（未阅）。
     *
     * @param query   查询参数（busKey/ccType/pageNum/pageSize）
     * @param session 当前会话（取登录人）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/my/read-todo")
    public Result<PageResult<ReadRecordVo>> listTodo(ReadQuery query, HttpSession session) {
        LOGGER.debug("GET /api/my/read-todo，query={}", query);
        Result<PageResult<ReadRecordVo>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiReadService.listTodo(loginUser, query));
        } catch (Exception e) {
            LOGGER.error("查询待阅列表失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询待阅列表失败"));
        }
    }

    /**
     * 分页查询当前登录人的已阅列表。
     *
     * @param query   查询参数（busKey/ccType/pageNum/pageSize）
     * @param session 当前会话（取登录人）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/my/read-done")
    public Result<PageResult<ReadRecordVo>> listDone(ReadQuery query, HttpSession session) {
        LOGGER.debug("GET /api/my/read-done，query={}", query);
        Result<PageResult<ReadRecordVo>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiReadService.listDone(loginUser, query));
        } catch (Exception e) {
            LOGGER.error("查询已阅列表失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询已阅列表失败"));
        }
    }

    /**
     * 标记已阅：单条与批量共用，只更新本人未阅记录，重复标记幂等。
     *
     * @param body    请求体（ids 非空，单次上限 200 条）
     * @param session 当前会话（取登录人）
     * @return 统一响应，data 为实际更新条数
     */
    @PostMapping("/my/read")
    public Result<Integer> markRead(@RequestBody(required = false) MarkReadRequest body, HttpSession session) {
        LOGGER.debug("POST /api/my/read，body={}", body);
        if (body == null || body.getIds() == null || body.getIds().isEmpty()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：ids 不能为空");
        }
        if (body.getIds().size() > ApiReadServiceImpl.MAX_MARK_SIZE) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR,
                    "参数错误：单次最多标记 " + ApiReadServiceImpl.MAX_MARK_SIZE + " 条");
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(apiReadService.markRead(loginUser, body.getIds()));
        } catch (Exception e) {
            LOGGER.error("标记已阅失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "标记已阅失败"));
        }
    }

    /**
     * 取异常提示，空值兜底为固定中文文案。
     *
     * @param e         异常
     * @param fallback  兜底文案
     * @return 可展示的中文提示
     */
    private String messageOf(Exception e, String fallback) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? fallback : message;
    }
}
