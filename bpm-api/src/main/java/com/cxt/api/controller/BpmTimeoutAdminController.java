package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * B-04 工作日历管理与超时扫描运维接口（管理端 Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/timeout")
public class BpmTimeoutAdminController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTimeoutAdminController.class);

    private final BpmTimeoutServiceImpl timeoutService;

    public BpmTimeoutAdminController(BpmTimeoutServiceImpl timeoutService) {
        this.timeoutService = timeoutService;
    }

    @GetMapping("/calendars/{calendarCode}")
    public ResponseEntity<Result<?>> getCalendar(@PathVariable("calendarCode") String calendarCode,
                                                 @RequestParam(value = "scope", required = false) String scope,
                                                 HttpServletRequest httpRequest) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(httpRequest));
        if (denied != null) {
            return denied;
        }
        try {
            return ok(timeoutService.getActiveCalendar(calendarCode, scope));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 查询工作日历失败 calendarCode={}", calendarCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询工作日历失败");
        }
    }

    @PostMapping("/calendars")
    public ResponseEntity<Result<?>> saveCalendar(@RequestBody(required = false) BpmTimeoutModels.CalendarSaveRequest req,
                                                  HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(timeoutService.saveCalendar(req, operator));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-04] 保存工作日历失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "保存工作日历失败");
        }
    }

    @PostMapping("/scan")
    public ResponseEntity<Result<?>> scan(@RequestBody(required = false) BpmTimeoutModels.ScanRequest req,
                                          HttpServletRequest httpRequest) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(httpRequest));
        if (denied != null) {
            return denied;
        }
        try {
            return ok(timeoutService.scan(req));
        } catch (Exception e) {
            LOGGER.error("[B-04] 超时扫描失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "超时扫描失败");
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

    private static ResponseEntity<Result<?>> ok(Object data) {
        return ResponseEntity.ok(Result.success(data));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        return ResponseEntity.status(status).body(Result.fail(code, message));
    }
}