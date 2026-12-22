package com.cxt.api.controller;

import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.identity.BpmIdentityException;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.identity.ParticipantResolveRequest;
import com.cxt.api.identity.ParticipantResolveResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * B-02 对外参与者解析接口（需业务系统 Bearer Token，自动按租户隔离）。
 *
 * <ul>
 *   <li>POST /api/v1/identity/resolve：按表达式解析审批人</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@RestController
@RequestMapping("/api/v1/identity")
public class BpmIdentityController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmIdentityController.class);

    private final BpmParticipantResolver resolver;

    public BpmIdentityController(BpmParticipantResolver resolver) {
        this.resolver = resolver;
    }

    @PostMapping("/resolve")
    public ResponseEntity<Result<?>> resolve(@RequestBody(required = false) ParticipantResolveRequest request) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage());
        }
        try {
            ParticipantResolveResult result = resolver.resolve(systemCode, request);
            return ok(result);
        } catch (BpmIdentityException e) {
            HttpStatus status = e.getCode() == BpmIdentityException.CODE_REMOTE_ERROR
                    || e.getCode() == BpmIdentityException.CODE_CIRCUIT_OPEN
                    ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_REQUEST;
            return error(status, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-02] 参与者解析异常，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "参与者解析失败");
        }
    }

    private static ResponseEntity<Result<?>> ok(Object data) {
        return ResponseEntity.ok(Result.success(data));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        return ResponseEntity.status(status).body(Result.fail(code, message));
    }
}