package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.config.BpmAgentConfigService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 四期 Q-25：代理配置管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/agent-config")
public class BpmAgentConfigAdminController {

    private final BpmAgentConfigService agentConfigService;

    public BpmAgentConfigAdminController(BpmAgentConfigService agentConfigService) {
        this.agentConfigService = agentConfigService;
    }

    @GetMapping
    public ResponseEntity<Result<?>> getConfig(@RequestParam(required = false) String systemCode,
                                               @RequestParam(required = false) String processKey,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> agentConfigService.getConfig(systemCode, processKey));
    }

    @PostMapping
    public ResponseEntity<Result<?>> saveConfig(@RequestBody(required = false) Map<String, Object> body,
                                                HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> agentConfigService.saveConfig(body, operator));
    }

    @PostMapping("/test")
    public ResponseEntity<Result<?>> test(@RequestBody(required = false) Map<String, Object> body,
                                          HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> agentConfigService.testConnection(body));
    }

    @PostMapping("/query")
    public ResponseEntity<Result<?>> query(@RequestBody(required = false) Map<String, Object> body,
                                           HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> agentConfigService.queryAgents(str(body, "systemCode"), str(body, "processKey"),
                str(body, "taskId"), str(body, "assignee")));
    }

    @GetMapping("/audit")
    public ResponseEntity<Result<?>> audit(@RequestParam(required = false) String systemCode,
                                           @RequestParam(defaultValue = "100") int limit,
                                           HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> agentConfigService.audit(systemCode, limit));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "代理配置操作失败: " + e.getMessage());
        }
    }

    private ResponseEntity<Result<?>> checkAdmin(String operator) {
        if (operator == null) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.NOT_LOGIN.getMessage());
        }
        if (!BpmAdminWhitelist.isAdmin(operator)) {
            return error(HttpStatus.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage());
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

    private static String str(Map<String, Object> body, String key) {
        if (body == null) {
            return null;
        }
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }
}