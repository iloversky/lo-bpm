package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.identity.BpmIdentityInterfaceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * 四期 Q-24：外部人员五类接口配置管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/identity/interfaces")
public class BpmIdentityInterfaceAdminController {

    private final BpmIdentityInterfaceService interfaceService;

    public BpmIdentityInterfaceAdminController(BpmIdentityInterfaceService interfaceService) {
        this.interfaceService = interfaceService;
    }

    @GetMapping("/catalog")
    public ResponseEntity<Result<?>> catalog(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(interfaceService.catalog()));
    }

    @GetMapping
    public ResponseEntity<Result<?>> list(@RequestParam(required = false) String systemCode,
                                          @RequestParam(required = false) String interfaceCode,
                                          HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> interfaceService.list(systemCode, interfaceCode));
    }

    @PostMapping
    public ResponseEntity<Result<?>> save(@RequestBody(required = false) Map<String, Object> body,
                                          HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> interfaceService.save(body, operator));
    }

    @PostMapping("/test")
    public ResponseEntity<Result<?>> test(@RequestBody(required = false) Map<String, Object> body,
                                          HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> interfaceService.testConnection(body));
    }

    @GetMapping("/effective")
    public ResponseEntity<Result<?>> effective(@RequestParam(required = false) String systemCode,
                                               @RequestParam String interfaceCode,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> {
            Map<String, Object> cfg = interfaceService.effective(systemCode, interfaceCode);
            if (cfg == null) {
                throw new IllegalArgumentException("未找到生效配置：" + interfaceCode);
            }
            return cfg;
        });
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Result<?>> delete(@PathVariable String id, HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> interfaceService.delete(id));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "身份接口配置操作失败: " + e.getMessage());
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