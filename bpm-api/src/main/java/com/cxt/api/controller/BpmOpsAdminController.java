package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.observability.BpmOpsDiagnosticsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;

/**
 * B-09 运维诊断接口（管理端 Session + 管理员白名单）：
 * 健康检查、指标快照、审计日志查询。
 */
@RestController
@RequestMapping("/api/admin/ops")
public class BpmOpsAdminController {
    private final BpmOpsDiagnosticsService diagnosticsService;

    public BpmOpsAdminController(BpmOpsDiagnosticsService diagnosticsService) {
        this.diagnosticsService = diagnosticsService;
    }

    @GetMapping("/health")
    public ResponseEntity<Result<?>> health(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        Map<String, Object> health = diagnosticsService.health();
        if ("DOWN".equals(health.get("status"))) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Result.success(health));
        }
        return ResponseEntity.ok(Result.success(health));
    }

    @GetMapping("/metrics")
    public ResponseEntity<Result<?>> metrics(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(diagnosticsService.metrics()));
    }

    @GetMapping("/audit")
    public ResponseEntity<Result<?>> audit(@RequestParam(required = false) String systemCode,
                                           @RequestParam(required = false) String action,
                                           @RequestParam(required = false, defaultValue = "50") int limit,
                                           HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(Result.success(diagnosticsService.audit(systemCode, action, limit)));
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "查询审计日志失败: " + e.getClass().getSimpleName());
        }
    }

    private ResponseEntity<Result<?>> checkAdmin(String operator) {
        if (operator == null) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.NOT_LOGIN, ResultCodeEnum.NOT_LOGIN.getMessage());
        }
        if (!BpmAdminWhitelist.isAdmin(operator)) {
            return error(HttpStatus.FORBIDDEN, ResultCodeEnum.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage());
        }
        return null;
    }

    private static String adminUser(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        HttpSession session = request.getSession(false);
        return SessionUserHelper.loginUserName(session);
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        return ResponseEntity.status(status).body(Result.fail(code, message));
    }
}