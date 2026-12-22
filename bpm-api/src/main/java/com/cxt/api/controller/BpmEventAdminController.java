package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.event.BpmEventMaps;
import com.cxt.api.event.BpmExternalCallLogger;
import com.cxt.api.event.BpmNotifyServiceImpl;
import com.cxt.api.event.BpmOutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;

/**
 * B-05 事件 / Webhook / 通知模板运维管理接口（管理端 Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/events")
public class BpmEventAdminController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmEventAdminController.class);

    private final BpmOutboxService outboxService;
    private final BpmNotifyServiceImpl notifyService;
    private final BpmExternalCallLogger callLogger;

    public BpmEventAdminController(BpmOutboxService outboxService, BpmNotifyServiceImpl notifyService,
                                   BpmExternalCallLogger callLogger) {
        this.outboxService = outboxService;
        this.notifyService = notifyService;
        this.callLogger = callLogger;
    }

    @PostMapping("/subscriptions")
    public ResponseEntity<Result<?>> saveSubscription(@RequestBody(required = false) Map<String, Object> body,
                                                      HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        try {
            return ok(outboxService.saveSubscription(body));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-05] 保存 Webhook 订阅失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "保存 Webhook 订阅失败");
        }
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<Result<?>> subscriptions(@RequestParam(value = "systemCode", required = false) String systemCode,
                                                   HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(outboxService.listSubscriptions(systemCode));
    }

    @GetMapping("/outbox")
    public ResponseEntity<Result<?>> outbox(@RequestParam(value = "systemCode", required = false) String systemCode,
                                            @RequestParam(value = "status", required = false) String status,
                                            @RequestParam(value = "limit", required = false, defaultValue = "100") int limit,
                                            HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(outboxService.listOutbox(systemCode, status, limit));
    }

    @PostMapping("/outbox/{id}/replay")
    public ResponseEntity<Result<?>> replayOutbox(@PathVariable("id") String id, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        boolean ok = outboxService.replayEvent(id);
        return ok ? ok(Boolean.TRUE) : error(HttpStatus.BAD_REQUEST, "事件不存在");
    }

    @GetMapping("/deliveries")
    public ResponseEntity<Result<?>> deliveries(@RequestParam(value = "systemCode", required = false) String systemCode,
                                                @RequestParam(value = "status", required = false) String status,
                                                @RequestParam(value = "limit", required = false, defaultValue = "100") int limit,
                                                HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(outboxService.listDeliveries(systemCode, status, limit));
    }

    @PostMapping("/deliveries/{id}/replay")
    public ResponseEntity<Result<?>> replayDelivery(@PathVariable("id") String id, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        boolean ok = outboxService.replayDelivery(id);
        return ok ? ok(Boolean.TRUE) : error(HttpStatus.BAD_REQUEST, "投递记录不存在");
    }

    @PostMapping("/dispatch")
    public ResponseEntity<Result<?>> dispatch(@RequestBody(required = false) Map<String, Object> body,
                                              HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        try {
            Long now = body != null && body.get("now") instanceof Number ? ((Number) body.get("now")).longValue() : null;
            return ok(outboxService.dispatch(now, BpmEventMaps.intVal(body, "limit", 50)));
        } catch (Exception e) {
            LOGGER.error("[B-05] 调度分派失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "调度分派失败");
        }
    }

    @PostMapping("/templates")
    public ResponseEntity<Result<?>> saveTemplate(@RequestBody(required = false) Map<String, Object> body,
                                                  HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        try {
            return ok(notifyService.saveTemplate(body));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-05] 保存通知模板失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "保存通知模板失败");
        }
    }

    @GetMapping("/templates")
    public ResponseEntity<Result<?>> templates(@RequestParam(value = "systemCode", required = false) String systemCode,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(notifyService.listTemplates(systemCode));
    }

    @GetMapping("/notify/logs")
    public ResponseEntity<Result<?>> notifyLogs(@RequestParam(value = "systemCode", required = false) String systemCode,
                                                @RequestParam(value = "limit", required = false, defaultValue = "100") int limit,
                                                HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(notifyService.logs(systemCode, limit));
    }

    @GetMapping("/external-calls")
    public ResponseEntity<Result<?>> externalCalls(@RequestParam(value = "systemCode", required = false) String systemCode,
                                                   @RequestParam(value = "callType", required = false) String callType,
                                                   @RequestParam(value = "limit", required = false, defaultValue = "100") int limit,
                                                   HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ok(callLogger.list(systemCode, callType, limit));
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

    private static ResponseEntity<Result<?>> ok(Object data) {
        return ResponseEntity.ok(Result.success(data));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        return ResponseEntity.status(status).body(Result.fail(code, message));
    }
}