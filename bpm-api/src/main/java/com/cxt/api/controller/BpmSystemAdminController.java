package com.cxt.api.controller;

import com.cxt.api.auth.BpmAdminWhitelist;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.api.service.BpmAuthService;
import com.cxt.api.service.impl.BpmSystemCredentialService;
import com.cxt.util.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * B-01 业务系统与 Token 最小管理接口（管理端 Session + 管理员白名单保护）。
 *
 * <ul>
 *   <li>POST /api/admin/systems：注册业务系统（返回一次性 appSecret）</li>
 *   <li>GET  /api/admin/systems：业务系统列表（脱敏）</li>
 *   <li>POST /api/admin/systems/{systemCode}/tokens：签发 ACCESS / STATIC Token（返回一次性明文）</li>
 *   <li>GET  /api/admin/systems/{systemCode}/tokens：Token 列表（脱敏）</li>
 *   <li>POST /api/admin/tokens/{tokenId}/rotate：轮换 Token</li>
 *   <li>POST /api/admin/tokens/{tokenId}/revoke：吊销 Token</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@RestController
@RequestMapping("/api/admin")
public class BpmSystemAdminController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmSystemAdminController.class);

    private final BpmAuthService bpmAuthService;

    @Autowired(required = false)
    private BpmSystemCredentialService credentialService;

    public BpmSystemAdminController(BpmAuthService bpmAuthService) {
        this.bpmAuthService = bpmAuthService;
    }

    @PostMapping("/systems")
    public ResponseEntity<Result<?>> registerSystem(@RequestBody(required = false) BpmSystemRegisterRequest request,
                                                    HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(bpmAuthService.registerSystem(request, operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("注册业务系统失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "注册业务系统失败");
        }
    }

    @PutMapping("/systems/{systemCode}")
    public ResponseEntity<Result<?>> updateSystem(@PathVariable("systemCode") String systemCode,
                                                  @RequestBody(required = false) BpmSystemRegisterRequest request,
                                                  HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        if (credentialService == null) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "系统凭证服务未就绪");
        }
        try {
            return ok(credentialService.updateSystem(systemCode, request, operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("更新业务系统失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "更新业务系统失败");
        }
    }

    @PostMapping("/systems/{systemCode}/app-secret/rotate")
    public ResponseEntity<Result<?>> rotateAppSecret(@PathVariable("systemCode") String systemCode,
                                                     HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        if (credentialService == null) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "系统凭证服务未就绪");
        }
        try {
            return ok(credentialService.rotateAppSecret(systemCode, operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("轮换 AppSecret 失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "轮换 AppSecret 失败");
        }
    }
    @GetMapping("/systems")
    public ResponseEntity<Result<?>> listSystems(HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(bpmAuthService.listSystems());
        } catch (Exception e) {
            LOGGER.error("查询业务系统列表失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询业务系统列表失败");
        }
    }

    @PostMapping("/systems/{systemCode}/tokens")
    public ResponseEntity<Result<?>> issueToken(@PathVariable("systemCode") String systemCode,
                                                @RequestBody(required = false) BpmTokenIssueRequest request,
                                                HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(bpmAuthService.issueToken(systemCode, request, operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("签发 Token 失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "签发 Token 失败");
        }
    }

    @GetMapping("/systems/{systemCode}/tokens")
    public ResponseEntity<Result<?>> listTokens(@PathVariable("systemCode") String systemCode,
                                                HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(bpmAuthService.listTokens(systemCode));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("查询 Token 列表失败，systemCode={}", systemCode, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "查询 Token 列表失败");
        }
    }

    @PostMapping("/tokens/{tokenId}/rotate")
    public ResponseEntity<Result<?>> rotateToken(@PathVariable("tokenId") String tokenId,
                                                 HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            return ok(bpmAuthService.rotateToken(tokenId, operator));
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("轮换 Token 失败，tokenId={}", tokenId, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "轮换 Token 失败");
        }
    }

    @PostMapping("/tokens/{tokenId}/revoke")
    public ResponseEntity<Result<?>> revokeToken(@PathVariable("tokenId") String tokenId,
                                                 HttpServletRequest httpRequest) {
        String operator = adminUser(httpRequest);
        ResponseEntity<Result<?>> denied = checkAdmin(operator);
        if (denied != null) {
            return denied;
        }
        try {
            boolean revoked = bpmAuthService.revokeToken(tokenId, operator);
            if (!revoked) {
                return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, "Token 不存在或已吊销");
            }
            return ok(Boolean.TRUE);
        } catch (BusinessException e) {
            return error(HttpStatus.BAD_REQUEST, ResultCodeEnum.BIZ_ERROR, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("吊销 Token 失败，tokenId={}", tokenId, e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ResultCodeEnum.BIZ_ERROR, "吊销 Token 失败");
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
        Result<?> body = Result.success(data);
        return ResponseEntity.ok(body);
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, ResultCodeEnum code, String message) {
        Result<?> body = Result.fail(code, message);
        return ResponseEntity.status(status).body(body);
    }
}