package com.cxt.api.controller;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.PageParam;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.BpmFlowRequests;
import com.cxt.api.flow.BpmFlowForbiddenException;
import com.cxt.api.flow.BpmFlowParamException;
import com.cxt.api.service.impl.BpmFlowAuthorizationService;
import com.cxt.api.flow.FlowOperationService;
import com.cxt.entity.ProcInstance;
import com.cxt.util.BusinessException;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一流程对外 REST 接口（/api/v1/flow/**）。
 *
 * <p>请求统一 JSON Body / Query 参数，响应统一 {@code Result<T>}，分页统一 {@code PageResult<T>}。
 * 外部业务系统通过 Bearer Token 调用，管理端浏览器通过 Session 调用；两者共用同一套契约。
 * username 表示当前处理人/实际操作人，与访问 Token 分离。</p>
 */
@RestController
@RequestMapping("/api/v1/flow")
public class BpmFlowController {

    @Resource
    private FlowOperationService flowOperationService;

    @Resource
    private BpmFlowAuthorizationService flowAuthorizationService;

    @Resource
    private TaskService taskService;

    /** 启动流程或再次提交流程实例。 */
    @PostMapping("/process-instances")
    public Result<ProcInstance> startProcessInstance(@RequestBody(required = false) BpmFlowRequests.StartRequest request,
                                                     HttpServletRequest httpRequest) {
        requireBody(request);
        requireNotBlank(request.getProcDefId(), "procDefId");
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(request.getProcDefId(), null, request.getInstId(), null, request.getBusKey());
        Map<String, Object> result = flowOperationService.startProc(
                request.getProcDefId(), request.getInstId(), request.getBusKey(),
                operator, request.getStartNodeId(), variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "启动流程失败"));
    }

    /** 查询流程实例详情。 */
    @GetMapping("/process-instances/{procInstId}")
    public Result<ProcInstance> getProcessInstance(@PathVariable("procInstId") String procInstId,
                                                   @RequestParam(required = false) String username,
                                                   HttpServletRequest httpRequest) {
        requireNotBlank(procInstId, "procInstId");
        authorize(null, null, procInstId, null, null);
        Map<String, Object> result = flowOperationService.procInstInfo(
                resolveOptionalOperator(username, httpRequest), procInstId, null);
        return Result.success(dataOf(result, "查询流程实例失败"));
    }

    /** 查询流程审批历史。 */
    @GetMapping("/process-instances/{procInstId}/history")
    public Result<List<Object>> getHistory(@PathVariable("procInstId") String procInstId) {
        requireNotBlank(procInstId, "procInstId");
        authorize(null, null, procInstId, null, null);
        Map<String, Object> result = flowOperationService.findHistory(procInstId);
        return Result.success(listOf(dataOf(result, "查询审批历史失败")));
    }

    /** 查询下一节点候选（复杂条件查询，使用 JSON Body 传入 variables）。 */
    @PostMapping("/process-instances/next-node-candidates")
    public Result<List<Object>> getNextNodeCandidates(@RequestBody(required = false) BpmFlowRequests.NextNodeRequest request,
                                                      HttpServletRequest httpRequest) {
        requireBody(request);
        if (isBlank(request.getProcDefId()) && isBlank(request.getProcInstId())) {
            throw new BpmFlowParamException("procDefId 与 procInstId 不能同时为空");
        }
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(request.getProcDefId(), null, request.getProcInstId(), null, null);
        Map<String, Object> variables = copyVariables(request.getVariables());
        variables.put("userName", operator);
        Map<String, Object> result = flowOperationService.getNextNodeInfo(
                request.getProcDefId(), request.getActDefId(), request.getProcInstId(),
                JSON.toJSONString(variables));
        return Result.success(listOf(dataOf(result, "查询下一节点失败")));
    }

    /** 分页查询我的待办。 */
    @GetMapping("/tasks")
    public Result<PageResult<Object>> listTasks(@RequestParam(required = false) String username,
                                                @RequestParam(required = false) String procDefId,
                                                @RequestParam(required = false) String busKey,
                                                @RequestParam(required = false) Integer pageNum,
                                                @RequestParam(required = false) Integer pageSize,
                                                HttpServletRequest httpRequest) {
        int safePageNum = normalizePageNum(pageNum);
        int safePageSize = normalizePageSize(pageSize);
        String operator = resolveOperator(username, httpRequest);
        authorize(procDefId, null, null, null, busKey);
        JSONObject variables = new JSONObject();
        variables.put("pageNo", safePageNum);
        variables.put("pageSize", safePageSize);
        if (!isBlank(busKey)) variables.put("busKey", busKey.trim());
        Map<String, Object> result = flowOperationService.todo(operator, procDefId, variables.toJSONString());
        return Result.success(pageOf(result, safePageNum, safePageSize, "查询待办失败"));
    }

    /** 分页查询我的已办。 */
    @GetMapping("/tasks/approved")
    public Result<PageResult<Object>> listApprovedTasks(@RequestParam(required = false) String username,
                                                        @RequestParam(required = false) String procDefId,
                                                        @RequestParam(required = false) String busKey,
                                                        @RequestParam(required = false) String flowStatus,
                                                        @RequestParam(required = false) Integer pageNum,
                                                        @RequestParam(required = false) Integer pageSize,
                                                        HttpServletRequest httpRequest) {
        int safePageNum = normalizePageNum(pageNum);
        int safePageSize = normalizePageSize(pageSize);
        String operator = resolveOperator(username, httpRequest);
        authorize(procDefId, null, null, null, busKey);
        JSONObject variables = new JSONObject();
        variables.put("pageNo", safePageNum);
        variables.put("pageSize", safePageSize);
        variables.put("flowStatus", flowStatus == null ? "" : flowStatus);
        if (!isBlank(busKey)) variables.put("busKey", busKey.trim());
        Map<String, Object> result = flowOperationService.approved(operator, procDefId, variables.toJSONString());
        return Result.success(pageOf(result, safePageNum, safePageSize, "查询已办失败"));
    }

    /** 查询当前处理人的全部待办（不分页，兼容旧 queryToDoTasks 能力）。 */
    @GetMapping("/tasks/pending")
    public Result<List<Object>> listPendingTasks(@RequestParam(required = false) String username,
                                                 HttpServletRequest httpRequest) {
        String operator = resolveOperator(username, httpRequest);
        Map<String, Object> result = flowOperationService.queryToDoTasks(operator);
        return Result.success(listOf(dataOf(result, "查询待办失败")));
    }

    /** 按任务 ID 查询流程实例与当前节点信息（带处理权限校验）。 */
    @GetMapping("/tasks/{taskId}")
    public Result<ProcInstance> getTaskDetail(@PathVariable("taskId") String taskId,
                                              @RequestParam(required = false) String username,
                                              HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        String operator = resolveOperator(username, httpRequest);
        authorize(null, null, null, taskId, null);
        Map<String, Object> result = flowOperationService.procInstInfo(operator, null, taskId);
        return Result.success(dataOf(result, "查询任务详情失败"));
    }

    /** 查询可退回节点。 */
    @GetMapping("/tasks/{taskId}/previous-nodes")
    public Result<List<Object>> getPreviousNodes(@PathVariable("taskId") String taskId) {
        requireNotBlank(taskId, "taskId");
        authorize(null, null, null, taskId, null);
        Map<String, Object> result = flowOperationService.getPreNodeInfo(taskId);
        return Result.success(listOf(dataOf(result, "查询可退回节点失败")));
    }

    /** 提交任务。 */
    @PostMapping("/tasks/{taskId}/submit")
    public Result<ProcInstance> submitTask(@PathVariable("taskId") String taskId,
                                           @RequestBody(required = false) BpmFlowRequests.SubmitRequest request,
                                           HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, null, taskId, null);
        Map<String, Object> result = flowOperationService.submit(
                operator, taskId, request.getActDefId(), request.getDestinationNodeId(),
                variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "提交任务失败"));
    }

    /** 回退任务到指定节点。 */
    @PostMapping("/tasks/{taskId}/back")
    public Result<ProcInstance> backTask(@PathVariable("taskId") String taskId,
                                         @RequestBody(required = false) BpmFlowRequests.BackRequest request,
                                         HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        requireNotBlank(request.getTargetNodeId(), "targetNodeId");
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, null, taskId, null);
        Map<String, Object> result = flowOperationService.back(
                taskId, operator, request.getTargetNodeId(), variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "退回任务失败"));
    }

    /** 分办：将任务分办给 variables.nextUser 指定处理人。 */
    @PostMapping("/tasks/{taskId}/assign")
    public Result<ProcInstance> assignTask(@PathVariable("taskId") String taskId,
                                           @RequestBody(required = false) BpmFlowRequests.TaskActionRequest request,
                                           HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, request.getProcInstId(), taskId, null);
        String procInstId = resolveProcInstId(request.getProcInstId(), taskId);
        Map<String, Object> result = flowOperationService.assign(
                procInstId, taskId, operator, variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "分办失败"));
    }

    /** 委派任务。 */
    @PostMapping("/tasks/{taskId}/delegate")
    public Result<ProcInstance> delegateTask(@PathVariable("taskId") String taskId,
                                             @RequestBody(required = false) BpmFlowRequests.TaskActionRequest request,
                                             HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, request.getProcInstId(), taskId, null);
        String procInstId = resolveProcInstId(request.getProcInstId(), taskId);
        Map<String, Object> result = flowOperationService.consult(
                procInstId, taskId, operator, variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "委派失败"));
    }

    /** 被委派人完成委派任务。 */
    @PostMapping("/tasks/{taskId}/delegate-complete")
    public Result<ProcInstance> completeDelegatedTask(@PathVariable("taskId") String taskId,
                                                      @RequestBody(required = false) BpmFlowRequests.TaskActionRequest request,
                                                      HttpServletRequest httpRequest) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, request.getProcInstId(), taskId, null);
        Map<String, Object> result = flowOperationService.consultResolve(
                taskId, operator, variablesJson(request.getVariables()));
        return Result.success(dataOf(result, "完成委派失败"));
    }

    /** 转办：直接更换当前处理人。 */
    @PostMapping("/tasks/{taskId}/transfer")
    public Result<Boolean> transferTask(@PathVariable("taskId") String taskId,
                                        @RequestBody(required = false) BpmFlowRequests.TransferRequest request) {
        requireNotBlank(taskId, "taskId");
        requireBody(request);
        requireNotBlank(request.getTargetUserId(), "targetUserId");
        authorize(null, null, request.getProcInstId(), taskId, null);
        String procInstId = resolveProcInstId(request.getProcInstId(), taskId);
        Map<String, Object> result = flowOperationService.taskAssign(procInstId, request.getTargetUserId(), taskId);
        dataOf(result, "转办失败");
        return Result.success(true);
    }

    /** 按流程实例转办（仅适用于当前流程只有一个待办任务的场景）。 */
    @PostMapping("/process-instances/{procInstId}/transfer")
    public Result<Boolean> transferProcessInstance(@PathVariable("procInstId") String procInstId,
                                                   @RequestBody(required = false) BpmFlowRequests.TransferRequest request) {
        requireNotBlank(procInstId, "procInstId");
        requireBody(request);
        requireNotBlank(request.getTargetUserId(), "targetUserId");
        authorize(null, null, procInstId, null, null);
        Map<String, Object> result = flowOperationService.taskAssign(procInstId, request.getTargetUserId(), null);
        dataOf(result, "转办失败");
        return Result.success(true);
    }

    /** 终止流程实例。 */
    @PostMapping("/process-instances/{procInstId}/terminate")
    public Result<ProcInstance> terminateProcessInstance(@PathVariable("procInstId") String procInstId,
                                                         @RequestBody(required = false) BpmFlowRequests.TerminateRequest request,
                                                         HttpServletRequest httpRequest) {
        requireNotBlank(procInstId, "procInstId");
        requireBody(request);
        requireNotBlank(request.getTaskId(), "taskId");
        String operator = resolveOperator(request.getUsername(), httpRequest);
        authorize(null, null, procInstId, request.getTaskId(), null);
        Map<String, Object> variables = new HashMap<String, Object>();
        variables.put("action", "Delete");
        variables.put("comment", request.getReason() == null ? "" : request.getReason());
        Map<String, Object> result = flowOperationService.delete(
                operator, request.getTaskId(), procInstId, JSON.toJSONString(variables));
        return Result.success(dataOf(result, "终止流程失败"));
    }

    /** 撤回任务（支持多个待办任务 ID）。 */
    @PostMapping("/tasks/recall")
    public Result<ProcInstance> recallTask(@RequestBody(required = false) BpmFlowRequests.RecallRequest request,
                                           HttpServletRequest httpRequest) {
        requireBody(request);
        if (request.getTaskIds() == null || request.getTaskIds().isEmpty()) {
            throw new BpmFlowParamException("taskIds 不能为空");
        }
        requireNotBlank(request.getTargetNodeId(), "targetNodeId");
        String operator = resolveOperator(request.getUsername(), httpRequest);
        List<String> taskIds = new ArrayList<String>();
        for (String raw : request.getTaskIds()) {
            String id = trimToNull(raw);
            if (id == null) continue;
            authorize(null, null, null, id, null);
            taskIds.add(id);
        }
        if (taskIds.isEmpty()) {
            throw new BpmFlowParamException("taskIds 不能为空");
        }
        Map<String, Object> variables = new HashMap<String, Object>();
        variables.put("action", "Recall");
        variables.put("comment", request.getComment() == null ? "" : request.getComment());
        if (!isBlank(request.getNextUser())) variables.put("nextUser", request.getNextUser().trim());
        Map<String, Object> result = flowOperationService.back(
                String.join(",", taskIds), operator, request.getTargetNodeId(), JSON.toJSONString(variables));
        return Result.success(dataOf(result, "撤回任务失败"));
    }

    /** 查询当前处理人的代理人列表。 */
    @GetMapping("/agents")
    public Result<List<Object>> listAgents(@RequestParam(required = false) String username,
                                           HttpServletRequest httpRequest) {
        String operator = resolveOperator(username, httpRequest);
        Map<String, Object> result = flowOperationService.oaAgent(operator);
        return Result.success(listOf(dataOf(result, "查询代理人失败")));
    }

    /* ==================== 内部辅助 ==================== */

    private String resolveOperator(String suppliedUsername, HttpServletRequest request) {
        BpmAuthPrincipal principal = BpmTenantContext.get();
        String loginUser = SessionUserHelper.loginUserName(request.getSession(false));
        if (principal == null && loginUser != null) {
            return loginUser;
        }
        String username = trimToNull(suppliedUsername);
        if (username == null) {
            throw new BpmFlowParamException("username 不能为空");
        }
        return username;
    }

    private String resolveOptionalOperator(String suppliedUsername, HttpServletRequest request) {
        BpmAuthPrincipal principal = BpmTenantContext.get();
        String loginUser = SessionUserHelper.loginUserName(request.getSession(false));
        if (principal == null && loginUser != null) {
            return loginUser;
        }
        return trimToNull(suppliedUsername);
    }

    private void authorize(String procDefId, String processKey, String procInstId, String taskId, String busKey) {
        BpmAuthPrincipal principal = BpmTenantContext.get();
        if (principal == null) {
            // 浏览器 Session 管理端调用不按业务系统 Token 授权范围限制
            return;
        }
        if (!flowAuthorizationService.isAllowed(principal, procDefId, processKey, procInstId, taskId, busKey)) {
            throw new BpmFlowForbiddenException("无权限访问该流程资源");
        }
    }

    private String resolveProcInstId(String suppliedProcInstId, String taskId) {
        String procInstId = trimToNull(suppliedProcInstId);
        if (procInstId != null) {
            return procInstId;
        }
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null || isBlank(task.getProcessInstanceId())) {
            throw new BpmFlowParamException("procInstId 不能为空");
        }
        return task.getProcessInstanceId();
    }

    @SuppressWarnings("unchecked")
    private <T> T dataOf(Map<String, Object> legacy, String fallbackMessage) {
        if (legacy == null) {
            throw new BusinessException(fallbackMessage);
        }
        Object state = legacy.get("state");
        boolean ok = "S".equals(state) || "success".equalsIgnoreCase(String.valueOf(state));
        if (!ok) {
            Object message = legacy.get("message");
            throw new BusinessException(isBlank(message == null ? null : String.valueOf(message))
                    ? fallbackMessage : String.valueOf(message));
        }
        return (T) legacy.get("data");
    }

    private PageResult<Object> pageOf(Map<String, Object> legacy, int pageNum, int pageSize, String fallbackMessage) {
        Object data = dataOf(legacy, fallbackMessage);
        List<Object> list = listOf(data);
        Object rawCount = legacy == null ? null : legacy.get("count");
        long total = rawCount instanceof Number ? ((Number) rawCount).longValue() : list.size();
        return new PageResult<Object>(list, total, pageNum, pageSize);
    }

    @SuppressWarnings("unchecked")
    private List<Object> listOf(Object data) {
        if (data == null) {
            return new ArrayList<Object>();
        }
        if (data instanceof List) {
            return (List<Object>) data;
        }
        return new ArrayList<Object>(Collections.singletonList(data));
    }

    private String variablesJson(Map<String, Object> variables) {
        return JSON.toJSONString(copyVariables(variables));
    }

    private Map<String, Object> copyVariables(Map<String, Object> variables) {
        Map<String, Object> copy = new HashMap<String, Object>();
        if (variables != null) {
            copy.putAll(variables);
        }
        return copy;
    }

    private int normalizePageNum(Integer pageNum) {
        int value = pageNum == null ? PageParam.DEFAULT_PAGE_NUM : pageNum;
        if (value < 1) {
            throw new BpmFlowParamException("pageNum 必须大于 0");
        }
        return value;
    }

    private int normalizePageSize(Integer pageSize) {
        int value = pageSize == null ? PageParam.DEFAULT_PAGE_SIZE : pageSize;
        if (value < 1 || value > PageParam.MAX_PAGE_SIZE) {
            throw new BpmFlowParamException("pageSize 必须在 1~" + PageParam.MAX_PAGE_SIZE + " 之间");
        }
        return value;
    }

    private void requireBody(Object body) {
        if (body == null) {
            throw new BpmFlowParamException("请求体不能为空");
        }
    }

    private void requireNotBlank(String value, String fieldName) {
        if (isBlank(value)) {
            throw new BpmFlowParamException(fieldName + " 不能为空");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}