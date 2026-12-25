package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.timeout.BpmTimeoutPolicyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 四期 Q-22：超时通知策略与工作日历配置管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/timeout-config")
public class BpmTimeoutConfigAdminController {

    private final BpmTimeoutPolicyService timeoutPolicyService;

    public BpmTimeoutConfigAdminController(BpmTimeoutPolicyService timeoutPolicyService) {
        this.timeoutPolicyService = timeoutPolicyService;
    }

    @GetMapping("/policies")
    public ResponseEntity<Result<?>> listPolicies(@RequestParam(required = false) String scopeType,
                                                  @RequestParam(required = false) String systemCode,
                                                  @RequestParam(required = false) String processKey,
                                                  HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.listPolicies(scopeType, systemCode, processKey));
    }

    @GetMapping("/policy")
    public ResponseEntity<Result<?>> getPolicy(@RequestParam(required = false) String systemCode,
                                               @RequestParam(required = false) String processKey,
                                               @RequestParam(required = false) String nodeId,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.getPolicy(systemCode, processKey, nodeId));
    }

    @PostMapping("/policy")
    public ResponseEntity<Result<?>> savePolicy(@RequestBody(required = false) Map<String, Object> body,
                                                HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.savePolicy(body, operator));
    }

    @DeleteMapping("/policy")
    public ResponseEntity<Result<?>> deletePolicy(@RequestParam String scopeType,
                                                  @RequestParam String scopeKey,
                                                  HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.deletePolicy(scopeType, scopeKey, operator));
    }

    @GetMapping("/process-nodes")
    public ResponseEntity<Result<?>> processNodes(@RequestParam String processKey,
                                                  HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.listProcessNodes(processKey));
    }

    @PostMapping("/default-calendar/ensure")
    public ResponseEntity<Result<?>> ensureDefaultCalendar(HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.ensureDefaultCalendar(operator));
    }

    @GetMapping("/calendar-config")
    public ResponseEntity<Result<?>> calendarConfig(@RequestParam(required = false) String calendarCode,
                                                    @RequestParam(required = false) String scope,
                                                    @RequestParam(required = false) String systemCode,
                                                    HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.getCalendarConfig(calendarCode, scope, systemCode));
    }

    @PostMapping("/holiday-source")
    public ResponseEntity<Result<?>> saveHolidaySource(@RequestBody(required = false) Map<String, Object> body,
                                                       HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.saveHolidaySource(body, operator));
    }

    @PostMapping("/holiday-sync")
    public ResponseEntity<Result<?>> syncHolidays(@RequestBody(required = false) Map<String, Object> body,
                                                  HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> timeoutPolicyService.syncHolidays(body, operator));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "超时配置操作失败: " + e.getMessage());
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