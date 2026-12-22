package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.BpmSystemCategoryRequest;
import com.cxt.api.service.impl.BpmResourceGrantService;
import com.cxt.util.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * 引擎系统别（act_system）管理接口。管理端 Session + 管理员白名单保护。
 */
@RestController
@RequestMapping("/api/admin/system-categories")
public class BpmSystemCategoryController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmSystemCategoryController.class);

    private final BpmResourceGrantService resourceGrantService;

    public BpmSystemCategoryController(BpmResourceGrantService resourceGrantService) {
        this.resourceGrantService = resourceGrantService;
    }

    @GetMapping
    public ResponseEntity<Result<?>> list(HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(resourceGrantService.listSystemCategories());
        } catch (Exception e) {
            LOGGER.error("查询引擎系统别列表失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询系统别列表失败");
        }
    }

    @PostMapping
    public ResponseEntity<Result<?>> create(@RequestBody(required = false) BpmSystemCategoryRequest request,
                                            HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            BpmSystemCategoryRequest actual = request == null ? new BpmSystemCategoryRequest() : request;
            return ok(resourceGrantService.createSystemCategory(
                    actual.getSysName(), actual.getSysCode(), actual.getStatus()));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("新增引擎系统别失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "新增系统别失败");
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<Result<?>> update(@PathVariable("id") String id,
                                            @RequestBody(required = false) BpmSystemCategoryRequest request,
                                            HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            BpmSystemCategoryRequest actual = request == null ? new BpmSystemCategoryRequest() : request;
            return ok(resourceGrantService.updateSystemCategory(
                    id, actual.getSysName(), actual.getSysCode(), actual.getStatus()));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("更新引擎系统别失败，id={}", id, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "更新系统别失败");
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Result<?>> delete(@PathVariable("id") String id, HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(resourceGrantService.deleteSystemCategory(id));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("删除引擎系统别失败，id={}", id, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "删除系统别失败");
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