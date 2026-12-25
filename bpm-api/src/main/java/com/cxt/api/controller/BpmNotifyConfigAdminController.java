package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.event.BpmNotifyChannelConfigService;
import com.cxt.api.event.BpmNotifyConfigService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 四期 Q-21：待办通知配置管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/notify-config")
public class BpmNotifyConfigAdminController {

    private final BpmNotifyConfigService notifyConfigService;
    private final BpmNotifyChannelConfigService channelConfigService;

    public BpmNotifyConfigAdminController(BpmNotifyConfigService notifyConfigService,
                                          BpmNotifyChannelConfigService channelConfigService) {
        this.notifyConfigService = notifyConfigService;
        this.channelConfigService = channelConfigService;
    }

    @GetMapping("/templates")
    public ResponseEntity<Result<?>> templates(@RequestParam(required = false) String systemCode,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.templates(systemCode));
    }

    @PostMapping("/templates")
    public ResponseEntity<Result<?>> saveTemplate(@RequestBody(required = false) Map<String, Object> body,
                                                  HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.saveTemplate(body));
    }

    @GetMapping("/channels")
    public ResponseEntity<Result<?>> channels(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(notifyConfigService.channels()));
    }

    /** 全局通知渠道账号配置（邮件 SMTP / 钉钉机器人），固定 GLOBAL，不区分作用域。 */
    @GetMapping("/channel-settings")
    public ResponseEntity<Result<?>> channelSettings(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(channelConfigService.getSettings()));
    }

    @PutMapping("/channel-settings")
    public ResponseEntity<Result<?>> saveChannelSettings(@RequestBody(required = false) Map<String, Object> body,
                                                         HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> channelConfigService.saveSettings(body, operator));
    }

    @GetMapping("/policy")
    public ResponseEntity<Result<?>> policy(@RequestParam(required = false) String systemCode,
                                            @RequestParam(required = false) String processKey,
                                            HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.getPolicy(systemCode, processKey));
    }

    @GetMapping("/policies")
    public ResponseEntity<Result<?>> policies(@RequestParam(required = false) String scopeType,
                                              HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.listPolicies(scopeType));
    }

    @DeleteMapping("/policies/{scopeType}/{scopeKey}")
    public ResponseEntity<Result<?>> deletePolicy(@PathVariable String scopeType,
                                                  @PathVariable String scopeKey,
                                                  HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.deletePolicy(scopeType, scopeKey, operator));
    }

    @PostMapping("/policy")
    public ResponseEntity<Result<?>> savePolicy(@RequestBody(required = false) Map<String, Object> body,
                                                HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.savePolicy(body, operator));
    }

    @PostMapping("/test-send")
    public ResponseEntity<Result<?>> testSend(@RequestBody(required = false) Map<String, Object> body,
                                              HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.testSend(body));
    }

    @GetMapping("/logs")
    public ResponseEntity<Result<?>> logs(@RequestParam(required = false) String systemCode,
                                          @RequestParam(defaultValue = "100") int limit,
                                          HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.logs(systemCode, limit));
    }

    @PostMapping("/logs/{id}/retry")
    public ResponseEntity<Result<?>> retry(@PathVariable String id, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> notifyConfigService.retryLog(id));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "通知配置操作失败: " + e.getMessage());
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