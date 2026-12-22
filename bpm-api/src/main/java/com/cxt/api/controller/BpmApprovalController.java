package com.cxt.api.controller;

import com.cxt.api.approval.BpmAdjacentPolicyService;
import com.cxt.api.approval.BpmApprovalException;
import com.cxt.api.approval.BpmApprovalModels;
import com.cxt.api.approval.BpmApprovalNodeConfig;
import com.cxt.api.approval.BpmApprovalConfigParser;
import com.cxt.api.approval.BpmMultiInstanceEvaluator;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * B-03 对外签批语义接口（Bearer Token + 租户隔离）。
 *
 * <ul>
 *   <li>POST /api/v1/approval/dedupe：单节点同人去重</li>
 *   <li>POST /api/v1/approval/adjacent/evaluate：相邻重复审批人 keep/skip/merge 求值与自动通过护栏</li>
 *   <li>POST /api/v1/approval/multi-instance/evaluate：多实例 all/any/count/ratio 与驳回条件求值</li>
 *   <li>POST /api/v1/approval/node-config/parse：解析节点扩展属性配置（设计器字段校验）</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@RestController
@RequestMapping("/api/v1/approval")
public class BpmApprovalController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmApprovalController.class);

    private final BpmAdjacentPolicyService adjacentPolicyService;
    private final BpmMultiInstanceEvaluator multiInstanceEvaluator;

    public BpmApprovalController(BpmAdjacentPolicyService adjacentPolicyService,
                                 BpmMultiInstanceEvaluator multiInstanceEvaluator) {
        this.adjacentPolicyService = adjacentPolicyService;
        this.multiInstanceEvaluator = multiInstanceEvaluator;
    }

    @PostMapping("/dedupe")
    public ResponseEntity<Result<?>> dedupe(@RequestBody(required = false) BpmApprovalModels.DedupeRequest request) {
        ResponseEntity<Result<?>> denied = requireTenant();
        if (denied != null) {
            return denied;
        }
        try {
            return ok(adjacentPolicyService.dedupe(request == null ? null : request.assignees));
        } catch (BpmApprovalException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-03] 去重失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "签批语义处理失败");
        }
    }

    @PostMapping("/adjacent/evaluate")
    public ResponseEntity<Result<?>> adjacent(@RequestBody(required = false) BpmApprovalModels.AdjacentEvaluateRequest request) {
        ResponseEntity<Result<?>> denied = requireTenant();
        if (denied != null) {
            return denied;
        }
        try {
            return ok(adjacentPolicyService.evaluateAdjacent(BpmTenantContext.currentSystemCode(), request));
        } catch (BpmApprovalException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-03] 相邻重复审批人求值失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "签批语义处理失败");
        }
    }

    @PostMapping("/multi-instance/evaluate")
    public ResponseEntity<Result<?>> multiInstance(@RequestBody(required = false) BpmApprovalModels.MultiInstanceEvaluateRequest request) {
        ResponseEntity<Result<?>> denied = requireTenant();
        if (denied != null) {
            return denied;
        }
        try {
            return ok(multiInstanceEvaluator.evaluate(request));
        } catch (BpmApprovalException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-03] 多实例完成条件求值失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "签批语义处理失败");
        }
    }

    @PostMapping("/node-config/parse")
    public ResponseEntity<Result<?>> parseNodeConfig(@RequestBody(required = false) Map<String, Object> attrs) {
        ResponseEntity<Result<?>> denied = requireTenant();
        if (denied != null) {
            return denied;
        }
        try {
            BpmApprovalNodeConfig config = BpmApprovalConfigParser.parse(attrs);
            return ok(config);
        } catch (BpmApprovalException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("[B-03] 解析节点配置失败", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "签批语义处理失败");
        }
    }

    private ResponseEntity<Result<?>> requireTenant() {
        if (BpmTenantContext.currentSystemCode() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.fail(ResultCodeEnum.UNAUTHORIZED, ResultCodeEnum.UNAUTHORIZED.getMessage()));
        }
        return null;
    }

    private static ResponseEntity<Result<?>> ok(Object data) {
        return ResponseEntity.ok(Result.success(data));
    }

    private static ResponseEntity<Result<?>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }
}