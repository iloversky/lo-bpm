package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.BpmResourceGrantRequest;
import com.cxt.api.service.impl.BpmResourceGrantService;
import com.cxt.util.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * 业务系统资源授权与授权选项接口（管理端 Session + 管理员白名单）。
 *
 * <ul>
 *   <li>GET  /api/admin/systems/{systemCode}/grants：查询业务系统授权</li>
 *   <li>PUT  /api/admin/systems/{systemCode}/grants：保存业务系统授权（多选系统别 / 流程模板）</li>
 *   <li>GET  /api/admin/resource-options/process-templates：可选流程模板（真实已部署流程）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/admin")
public class BpmResourceGrantController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmResourceGrantController.class);

    private final BpmResourceGrantService resourceGrantService;

    public BpmResourceGrantController(BpmResourceGrantService resourceGrantService) {
        this.resourceGrantService = resourceGrantService;
    }

    @GetMapping("/systems/{systemCode}/grants")
    public ResponseEntity<Result<?>> getSystemGrants(@PathVariable("systemCode") String systemCode,
                                                     HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(resourceGrantService.getSystemGrants(systemCode));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("查询业务系统资源授权失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询业务系统授权失败");
        }
    }

    @PutMapping("/systems/{systemCode}/grants")
    public ResponseEntity<Result<?>> saveSystemGrants(@PathVariable("systemCode") String systemCode,
                                                      @RequestBody(required = false) BpmResourceGrantRequest request,
                                                      HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            BpmResourceGrantRequest actual = request == null ? new BpmResourceGrantRequest() : request;
            return ok(resourceGrantService.saveSystemGrants(systemCode,
                    actual.getCategoryIds(), actual.getProcessKeys(), operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("保存业务系统资源授权失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "保存业务系统授权失败");
        }
    }

    @GetMapping("/resource-options/process-templates")
    public ResponseEntity<Result<?>> listProcessTemplates(HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(resourceGrantService.listProcessTemplates());
        } catch (Exception e) {
            LOGGER.error("查询流程模板选项失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询流程模板失败");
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