package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.api.identity.BpmIdentityException;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.service.BpmIdentityConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
 * B-02 外部身份接口配置管理（管理端 Session + 管理员白名单）。
 *
 * <ul>
 *   <li>GET  /api/admin/identity/configs/{systemCode}：查询脱敏配置</li>
 *   <li>PUT  /api/admin/identity/configs/{systemCode}：新增 / 更新配置（凭据加密存储）</li>
 *   <li>POST /api/admin/identity/configs/{systemCode}/cache/refresh：刷新本地缓存 / 熔断状态</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@RestController
@RequestMapping("/api/admin/identity")
public class BpmIdentityAdminController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmIdentityAdminController.class);

    private final BpmIdentityConfigService configService;
    private final BpmParticipantResolver resolver;

    public BpmIdentityAdminController(BpmIdentityConfigService configService, BpmParticipantResolver resolver) {
        this.configService = configService;
        this.resolver = resolver;
    }

    @GetMapping("/configs/{systemCode}")
    public ResponseEntity<Result<?>> getConfig(@PathVariable("systemCode") String systemCode,
                                               HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        return ok(configService.getMaskedConfig(systemCode));
    }

    @PutMapping("/configs/{systemCode}")
    public ResponseEntity<Result<?>> saveConfig(@PathVariable("systemCode") String systemCode,
                                                @RequestBody(required = false) BpmIdentityConfigRequest request,
                                                HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            Object vo = configService.saveConfig(systemCode, request, operator);
            resolver.invalidate(systemCode);
            return ok(vo);
        } catch (BpmIdentityException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-02] 保存身份接口配置失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "保存身份接口配置失败");
        }
    }

    @PostMapping("/configs/{systemCode}/cache/refresh")
    public ResponseEntity<Result<?>> refreshCache(@PathVariable("systemCode") String systemCode,
                                                  HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        resolver.invalidate(systemCode);
        return ok(Boolean.TRUE);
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