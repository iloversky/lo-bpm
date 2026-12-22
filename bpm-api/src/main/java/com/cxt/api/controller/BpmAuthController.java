package com.cxt.api.controller;

import com.cxt.api.auth.BpmAuthException;
import com.cxt.api.auth.BpmAuthHttpUtils;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.service.BpmAuthService;
import com.cxt.vo.BpmAuthMeVo;
import com.cxt.vo.BpmAuthTokenVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;

/**
 * B-01 对外认证接口。
 *
 * <ul>
 *   <li>POST /api/v1/auth/token：appKey（兼容 account）+ appSecret 换短期 Bearer Token（公开）</li>
 *   <li>GET  /api/v1/auth/me：校验当前 Bearer Token 并返回主体信息（需 Token）</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@RestController
@RequestMapping("/api/v1/auth")
public class BpmAuthController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmAuthController.class);

    private final BpmAuthService bpmAuthService;

    public BpmAuthController(BpmAuthService bpmAuthService) {
        this.bpmAuthService = bpmAuthService;
    }

    /**
     * appKey + appSecret 换取短期 Access Token。
     *
     * @param request 换取请求
     * @param httpRequest 原始请求（取客户端 IP）
     * @return 成功 200；参数缺失 400；凭证错误 401 统一"未授权"
     */
    @PostMapping("/token")
    public ResponseEntity<Result<?>> token(@RequestBody(required = false) BpmTokenExchangeRequest request,
                                           HttpServletRequest httpRequest) {
        String appKey = request == null ? null : trimToNull(request.getAppKey());
        if (appKey == null && request != null) {
            appKey = trimToNull(request.getAccount());
        }
        String appSecret = request == null ? null : request.getAppSecret();
        if (appKey == null || appSecret == null || appSecret.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.PARAM_ERROR, "appKey 和 appSecret 不能为空");
        }
        try {
            BpmAuthTokenVo vo = bpmAuthService.exchangeToken(request,
                    BpmAuthHttpUtils.clientIp(httpRequest));
            return ok(vo);
        } catch (BpmAuthException e) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage());
        } catch (Exception e) {
            LOGGER.error("B-01 换取 Token 失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "系统异常，请稍后重试");
        }
    }

    /**
     * 当前 Token 主体信息。
     *
     * @return 主体信息；上下文缺失返回 401
     */
    @GetMapping("/me")
    public ResponseEntity<Result<?>> me() {
        BpmAuthPrincipal principal = BpmTenantContext.get();
        if (principal == null) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage());
        }
        BpmAuthMeVo vo = new BpmAuthMeVo();
        vo.setSystemCode(principal.getSystemCode());
        vo.setTokenId(principal.getTokenId());
        vo.setTokenType(principal.getTokenType());
        vo.setAuthType(principal.getAuthType());
        vo.setScopes(new ArrayList<String>(principal.getScopes()));
        vo.setExpiresAt(principal.getExpiresAt());
        return ok(vo);
    }

    private static ResponseEntity<Result<?>> ok(Object data) {
        Result<?> body = Result.success(data);
        return ResponseEntity.ok(body);
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        Result<?> body = Result.fail(code, message);
        return ResponseEntity.status(status).body(body);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}