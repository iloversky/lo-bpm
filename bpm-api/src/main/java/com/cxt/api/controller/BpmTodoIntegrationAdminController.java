package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.event.BpmTodoIntegrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 四期 Q-23：统一待办对接管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/todo-integration")
public class BpmTodoIntegrationAdminController {

    private final BpmTodoIntegrationService todoIntegrationService;

    public BpmTodoIntegrationAdminController(BpmTodoIntegrationService todoIntegrationService) {
        this.todoIntegrationService = todoIntegrationService;
    }

    @GetMapping("/config")
    public ResponseEntity<Result<?>> getConfig(@RequestParam(required = false) String systemCode,
                                               @RequestParam(required = false) String processKey,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.getConfig(systemCode, processKey));
    }

    @PostMapping("/config")
    public ResponseEntity<Result<?>> saveConfig(@RequestBody(required = false) Map<String, Object> body,
                                                HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.saveConfig(body, operator));
    }

    @PostMapping("/test-push")
    public ResponseEntity<Result<?>> testPush(@RequestBody(required = false) Map<String, Object> body,
                                              HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.publishTestEvent(body));
    }

    @PostMapping("/dispatch")
    public ResponseEntity<Result<?>> dispatch(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(todoIntegrationService::dispatchNow);
    }

    @GetMapping("/events")
    public ResponseEntity<Result<?>> events(@RequestParam(required = false) String systemCode,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(defaultValue = "100") int limit,
                                            HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.taskEvents(systemCode, status, limit));
    }

    @GetMapping("/monitor")
    public ResponseEntity<Result<?>> monitor(@RequestParam(required = false) String systemCode,
                                             HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.monitor(systemCode));
    }

    @PostMapping("/events/{id}/replay")
    public ResponseEntity<Result<?>> replay(@PathVariable String id, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> todoIntegrationService.replayEvent(id));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "统一待办操作失败: " + e.getMessage());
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

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }
}