package com.cxt.api.controller;

import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.timeout.BpmTimeoutModels;
import com.cxt.api.timeout.BpmTimeoutServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * B-04 对外超时任务接口（Bearer Token + 租户隔离）。
 */
@RestController
@RequestMapping("/api/v1/timeout")
public class BpmTimeoutController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTimeoutController.class);

    private final BpmTimeoutServiceImpl timeoutService;

    public BpmTimeoutController(BpmTimeoutServiceImpl timeoutService) {
        this.timeoutService = timeoutService;
    }

    @GetMapping("/scheduler")
    public ResponseEntity<Result<?>> schedulerDescriptor() {
        if (BpmTenantContext.currentSystemCode() == null) {
            return unauthorized();
        }
        java.util.Map<String, Object> descriptor = new java.util.LinkedHashMap<String, Object>();
        descriptor.put("jobCode", "bpm-timeout-scan");
        descriptor.put("jobName", "BPM 超时任务扫描");
        descriptor.put("endpoint", "/api/v1/timeout/scan");
        descriptor.put("method", "POST");
        descriptor.put("authType", "BEARER");
        descriptor.put("suggestedCron", "0 * * * * ?");
        descriptor.put("bodySample", java.util.Collections.singletonMap("limit", 200));
        descriptor.put("description", "扫描已到期的超时任务并执行提醒、升级与到期自动跳过；需由统一定时任务管理中心调度。");
        return ResponseEntity.ok(Result.success(descriptor));
    }

    @PostMapping("/scan")
    public ResponseEntity<Result<?>> scan(@RequestBody(required = false) BpmTimeoutModels.ScanRequest req) {
        if (BpmTenantContext.currentSystemCode() == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(Result.success(timeoutService.scan(req)));
        } catch (Exception e) {
            LOGGER.error("[B-04] 超时扫描失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "超时扫描失败");
        }
    }

    @PostMapping("/tasks")
    public ResponseEntity<Result<?>> register(@RequestBody(required = false) BpmTimeoutModels.TaskRegisterRequest req) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(Result.success(timeoutService.registerTask(systemCode, req)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 注册超时任务失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "注册超时任务失败");
        }
    }

    @PostMapping("/tasks/{taskId}/complete")
    public ResponseEntity<Result<?>> complete(@PathVariable("taskId") String taskId) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(Result.success(timeoutService.completeTask(systemCode, taskId)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 完成任务超时状态失败 taskId={}", taskId, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "完成任务超时状态失败");
        }
    }

    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<Result<?>> state(@PathVariable("taskId") String taskId) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(Result.success(timeoutService.getTaskState(systemCode, taskId)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 查询超时任务状态失败 taskId={}", taskId, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "查询超时任务状态失败");
        }
    }

    @GetMapping("/tasks/{taskId}/events")
    public ResponseEntity<Result<?>> events(@PathVariable("taskId") String taskId) {
        String systemCode = BpmTenantContext.currentSystemCode();
        if (systemCode == null) {
            return unauthorized();
        }
        try {
            timeoutService.getTaskState(systemCode, taskId);
            return ResponseEntity.ok(Result.success(timeoutService.listEvents(taskId)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 查询超时事件失败 taskId={}", taskId, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "查询超时事件失败");
        }
    }

    private static ResponseEntity<Result<?>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Result.fail(ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage()));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }
}