package com.cxt.api.controller;

import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.definition.BpmDefinitionGovernanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

/**
 * B-06 流程定义治理接口（Bearer Token + 租户隔离）。
 */
@RestController
@RequestMapping("/api/v1/definitions")
public class BpmDefinitionGovernanceController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmDefinitionGovernanceController.class);

    private final BpmDefinitionGovernanceService service;

    public BpmDefinitionGovernanceController(BpmDefinitionGovernanceService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<Result<?>> list(@RequestParam(value = "processKey", required = false) String processKey,
                                          @RequestParam(value = "status", required = false) String status,
                                          @RequestParam(value = "limit", required = false, defaultValue = "100") int limit) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(Result.success(service.list(tenant, processKey, status, limit)));
    }

    @PostMapping("/deploy")
    public ResponseEntity<Result<?>> deploy(@RequestBody(required = false) Map<String, Object> body) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(Result.success(service.deploy(tenant, body, "system:" + tenant)));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-06] 流程定义发布失败", e);
            return error(HttpStatus.BAD_REQUEST, "流程定义发布失败: " + e.getMessage());
        }
    }

    @GetMapping("/supported-elements")
    public ResponseEntity<Result<?>> supportedElements() {
        if (BpmTenantContext.currentSystemCode() == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(Result.success(service.supportedElements()));
    }

    @GetMapping("/migration-policy")
    public ResponseEntity<Result<?>> migrationPolicy() {
        if (BpmTenantContext.currentSystemCode() == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(Result.success(service.migrationPolicy()));
    }

    @GetMapping("/{definitionId}")
    public ResponseEntity<Result<?>> get(@PathVariable("definitionId") String definitionId) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        return handle(new Action() {
            @Override
            public Object run() {
                return service.get(tenant, definitionId);
            }
        });
    }

    @GetMapping("/{definitionId}/instances/count")
    public ResponseEntity<Result<?>> runningCount(@PathVariable("definitionId") String definitionId) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        return handle(new Action() {
            @Override
            public Object run() {
                return service.countRunningInstances(tenant, definitionId);
            }
        });
    }

    @PostMapping("/{definitionId}/offline")
    public ResponseEntity<Result<?>> offline(@PathVariable("definitionId") String definitionId) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        return handle(new Action() {
            @Override
            public Object run() {
                return service.offline(tenant, definitionId);
            }
        });
    }

    @DeleteMapping("/{definitionId}")
    public ResponseEntity<Result<?>> delete(@PathVariable("definitionId") String definitionId) {
        String tenant = BpmTenantContext.currentSystemCode();
        if (tenant == null) {
            return unauthorized();
        }
        return handle(new Action() {
            @Override
            public Object run() {
                return service.delete(tenant, definitionId);
            }
        });
    }

    private interface Action {
        Object run();
    }

    private ResponseEntity<Result<?>> handle(Action action) {
        try {
            return ResponseEntity.ok(Result.success(action.run()));
        } catch (BpmDefinitionGovernanceService.RunningInstancesException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Result.fail(ResultCodeEnum.BIZ_ERROR, e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Result.fail(ResultCodeEnum.FORBIDDEN, e.getMessage()));
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-06] 流程定义治理操作失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "流程定义治理操作失败");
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