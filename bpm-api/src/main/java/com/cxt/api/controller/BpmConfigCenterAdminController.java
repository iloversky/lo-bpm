package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.config.BpmConfigCenterService;
import com.cxt.api.config.BpmConfigKeyRegistry;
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
 * 四期 Q-20：系统配置中心管理接口（Session + 管理员白名单）。
 */
@RestController
@RequestMapping("/api/admin/config-center")
public class BpmConfigCenterAdminController {

    private final BpmConfigCenterService configCenterService;

    public BpmConfigCenterAdminController(BpmConfigCenterService configCenterService) {
        this.configCenterService = configCenterService;
    }

    @GetMapping("/keys")
    public ResponseEntity<Result<?>> keys(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(BpmConfigKeyRegistry.describeAll()));
    }

    @GetMapping("/items")
    public ResponseEntity<Result<?>> listItems(@RequestParam(required = false) String scopeType,
                                               @RequestParam(required = false) String scopeKey,
                                               @RequestParam(required = false) String configKey,
                                               HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> configCenterService.listItems(scopeType, scopeKey, configKey));
    }

    @PostMapping("/items")
    public ResponseEntity<Result<?>> upsert(@RequestBody(required = false) Map<String, Object> body,
                                            HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> configCenterService.upsert(BpmConfigKeyRegistry.normalizeEditableBody(body), operator));
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<Result<?>> delete(@PathVariable String id, HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> {
            requireEditableItem(id);
            return configCenterService.delete(id, operator);
        });
    }

    @PostMapping("/items/{id}/rollback")
    public ResponseEntity<Result<?>> rollback(@PathVariable String id,
                                              @RequestBody(required = false) Map<String, Object> body,
                                              HttpServletRequest request) {
        String operator = adminUser(request);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return execute(() -> {
            requireEditableItem(id);
            return configCenterService.rollback(id, str(body, "auditId"), operator);
        });
    }

    @GetMapping("/resolve")
    public ResponseEntity<Result<?>> resolve(@RequestParam String key,
                                             @RequestParam(required = false) String systemCode,
                                             @RequestParam(required = false) String processKey,
                                             @RequestParam(required = false) String nodeId,
                                             HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> {
            BpmConfigKeyRegistry.requireSupported(key);
            return configCenterService.resolveMasked(key, systemCode, processKey, nodeId);
        });
    }

    private void requireEditableItem(String id) {
        Map<String, Object> item = configCenterService.getItem(id);
        BpmConfigKeyRegistry.requireEditableInConfigCenter(str(item, "configKey"));
    }

    @PostMapping("/cache/refresh")
    public ResponseEntity<Result<?>> refreshCache(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        configCenterService.invalidateCache();
        return ResponseEntity.ok(Result.success(configCenterService.cacheStats()));
    }

    @GetMapping("/cache/stats")
    public ResponseEntity<Result<?>> cacheStats(HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(Result.success(configCenterService.cacheStats()));
    }

    @GetMapping("/audit")
    public ResponseEntity<Result<?>> audit(@RequestParam(required = false) String configKey,
                                           @RequestParam(required = false) String scopeType,
                                           @RequestParam(required = false) String scopeKey,
                                           @RequestParam(defaultValue = "100") int limit,
                                           HttpServletRequest request) {
        ResponseEntity<Result<?>> denied = checkAdmin(adminUser(request));
        if (denied != null) {
            return denied;
        }
        return execute(() -> configCenterService.listAudit(configKey, scopeType, scopeKey, limit));
    }

    private ResponseEntity<Result<?>> execute(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(Result.success(action.get()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "配置中心操作失败: " + e.getMessage());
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