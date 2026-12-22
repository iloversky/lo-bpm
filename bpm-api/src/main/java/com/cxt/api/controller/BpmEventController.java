package com.cxt.api.controller;

import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.event.BpmEventMaps;
import com.cxt.api.event.BpmExternalCallLogger;
import com.cxt.api.event.BpmNotifyServiceImpl;
import com.cxt.api.event.BpmOutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * B-05 对外事件与通知接口（Bearer Token + 租户隔离）。
 */
@RestController
@RequestMapping("/api/v1/events")
public class BpmEventController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmEventController.class);

    private final BpmOutboxService outboxService;
    private final BpmNotifyServiceImpl notifyService;
    private final BpmExternalCallLogger callLogger;

    public BpmEventController(BpmOutboxService outboxService, BpmNotifyServiceImpl notifyService,
                              BpmExternalCallLogger callLogger) {
        this.outboxService = outboxService;
        this.notifyService = notifyService;
        this.callLogger = callLogger;
    }

    @PostMapping("/publish")
    public ResponseEntity<Result<?>> publish(@RequestBody(required = false) Map<String, Object> body) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            Map<String, Object> e = outboxService.publish(systemCode,
                    BpmEventMaps.str(body, "eventType"), BpmEventMaps.str(body, "aggregateType"),
                    BpmEventMaps.str(body, "aggregateId"), body == null ? null : body.get("payload"),
                    BpmEventMaps.str(body, "idempotencyKey"), BpmEventMaps.intVal(body, "maxRetry", 5));
            return ResponseEntity.ok(Result.success(e));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-05] 发布事件失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "发布事件失败");
        }
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/notify/send")
    public ResponseEntity<Result<?>> notify(@RequestBody(required = false) Map<String, Object> body) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            Object vars = body == null ? null : body.get("variables");
            Map<String, ?> variables = vars instanceof Map ? (Map<String, ?>) vars : null;
            return ResponseEntity.ok(Result.success(notifyService.send(systemCode,
                    BpmEventMaps.str(body, "templateCode"), BpmEventMaps.str(body, "channel"),
                    BpmEventMaps.str(body, "target"), BpmEventMaps.str(body, "bizId"), variables)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-05] 发送通知失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "发送通知失败");
        }
    }

    @GetMapping("/notify/logs")
    public ResponseEntity<Result<?>> notifyLogs(@RequestParam(value = "limit", required = false, defaultValue = "100") int limit) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(Result.success(notifyService.logs(systemCode, limit)));
    }

    @GetMapping("/external-calls")
    public ResponseEntity<Result<?>> externalCalls(
            @RequestParam(value = "callType", required = false) String callType,
            @RequestParam(value = "limit", required = false, defaultValue = "100") int limit) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(Result.success(callLogger.list(systemCode, callType, limit)));
    }

    private static ResponseEntity<Result<?>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Result.fail(ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage()));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }
}