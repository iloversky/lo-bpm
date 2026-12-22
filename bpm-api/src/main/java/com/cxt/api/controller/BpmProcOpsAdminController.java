package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.ops.BpmProcOpsService;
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

/**
 * 四期 Q-27~Q-30：管理员流程运维接口（Session + BPM_OPS_ADMIN_USERS 白名单）。
 */
@RestController
@RequestMapping("/api/admin/proc-ops")
public class BpmProcOpsAdminController {

    private final BpmProcOpsService procOpsService;

    public BpmProcOpsAdminController(BpmProcOpsService procOpsService) {
        this.procOpsService = procOpsService;
    }

    @GetMapping("/instances/{procInstId}/tasks")
    public ResponseEntity<Result<?>> activeTasks(@PathVariable String procInstId, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkOpsAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.listActiveTasks(procInstId));
    }

    @PostMapping("/instances/{procInstId}/terminate")
    public ResponseEntity<Result<?>> terminate(@PathVariable String procInstId,
                                               @RequestBody(required = false) Map<String, Object> body,
                                               HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkOpsAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.terminate(procInstId, operator, clientIp(request), str(body, "reason")));
    }

    @PostMapping("/instances/{procInstId}/tasks/{taskId}/reassign")
    public ResponseEntity<Result<?>> reassign(@PathVariable String procInstId, @PathVariable String taskId,
                                              @RequestBody(required = false) Map<String, Object> body,
                                              HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkOpsAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.reassign(procInstId, taskId, str(body, "assignee"),
                operator, clientIp(request), str(body, "reason")));
    }

    @GetMapping("/instances/{procInstId}/user-tasks")
    public ResponseEntity<Result<?>> instanceUserTasks(@PathVariable String procInstId,
                                                       HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkOpsAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.listInstanceUserTasks(procInstId));
    }

    @GetMapping("/definitions")
    public ResponseEntity<Result<?>> definitions(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkOpsAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.listDefinitions());
    }

    @GetMapping("/definitions/{procDefKey}/user-tasks")
    public ResponseEntity<Result<?>> userTasks(@PathVariable String procDefKey, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkOpsAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.listUserTasks(procDefKey));
    }

    @PostMapping("/instances/{procInstId}/jump")
    public ResponseEntity<Result<?>> jump(@PathVariable String procInstId,
                                          @RequestBody(required = false) Map<String, Object> body,
                                          HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkOpsAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.jump(procInstId, str(body, "targetActivityId"),
                str(body, "assignee"), operator, clientIp(request), str(body, "reason")));
    }

    @PostMapping("/instances/start-at")
    public ResponseEntity<Result<?>> startAt(@RequestBody(required = false) Map<String, Object> body,
                                             HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkOpsAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.startAt(str(body, "procDefKey"), str(body, "activityId"),
                str(body, "assignee"), str(body, "businessKey"), operator, clientIp(request), str(body, "reason")));
    }

    @GetMapping("/audit")
    public ResponseEntity<Result<?>> audit(@RequestParam(required = false) String procInstId,
                                           @RequestParam(required = false) String action,
                                           @RequestParam(required = false, defaultValue = "50") int limit,
                                           HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkOpsAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> procOpsService.listAudit(procInstId, action, limit));
    }

    private ResponseEntity<Result<?>> execute(java.util.function.Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            return error(HttpStatus.CONFLICT, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "流程运维操作失败: " + e.getMessage());
        }
    }

    private ResponseEntity<Result<?>> checkOpsAdmin(String operator) {
        if (operator == null) {
            return error(HttpStatus.UNAUTHORIZED, ResultCodeEnum.NOT_LOGIN.getMessage());
        }
        if (!BpmAdminWhitelist.isOpsAdmin(operator)) {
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

    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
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