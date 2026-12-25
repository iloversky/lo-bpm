package com.cxt.service.impl;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.dao.mapper.ModelMapper;
import com.cxt.dao.mapper.ProcInstMapper;
import com.cxt.entity.*;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import com.cxt.util.Constant;
import com.cxt.util.DateComparator;
import com.cxt.util.UUIDUtil;
import com.cxt.util.XmlUtil;
import com.cxt.vo.ModelVo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.FlowNode;
import org.flowable.bpmn.model.MultiInstanceLoopCharacteristics;
import org.flowable.bpmn.model.ParallelGateway;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.UserTask;


import org.flowable.engine.*;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.task.api.history.HistoricTaskInstanceQuery;


import org.flowable.common.engine.impl.identity.Authentication;








import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.Model;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.Execution;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.task.Comment;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.flowable.image.ProcessDiagramGenerator;
import org.flowable.image.impl.DefaultProcessDiagramGenerator;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.cxt.api.concurrency.BpmClusterLockService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

//import org.flowable.engine.task.Comment;

/**
 * Created by 1 on 2019/4/30.
 */
@Service("procService")
@Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
public class ProcServiceImpl implements ProcService {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ProcServiceImpl.class);

    private final static String MODEL_NAME = "name";
    private final static String MODEL_REVISION = "revision";
    private final static String MODEL_DESCRIPTION = "description";
    private final static String STATE_S = "S"; // 成功
    private final static String STATE_F = "F"; // 失败
    /** 退回/跳转需临时改写共享的 PVM 流程定义出口：生产使用 DB 集群锁跨节点互斥，仅在未注入集群锁时使用本机兜底锁 */
    private final static java.util.concurrent.locks.ReentrantLock LOCAL_FALLBACK_LOCK = new java.util.concurrent.locks.ReentrantLock();

    @Autowired(required = false)
    private BpmClusterLockService clusterLockService;

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private RepositoryService repositoryService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private ProcInstMapper procInstMapper;

    @Autowired
    private SpringProcessEngineConfiguration processEngineConfiguration;

    /** 待办代理查询（原 OAClient 遗留调用已下线） */
    @Autowired(required = false)
    private com.cxt.api.config.BpmAgentConfigService agentConfigService;

    /** 仅用于流程终止时级联关闭超时登记（避免遗留 ACTIVE 记录被扫描器继续提醒） */
    @Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** 办理人落定后的待办补发与超时登记同步 */
    @Autowired(required = false)
    private com.cxt.api.event.BpmTaskAssignmentSync taskAssignmentSync;

    /** 办理人写入后同步待办事件、待办通知与超时登记办理人 */
    private void syncAssigned(String taskId) {
        if (taskAssignmentSync == null) {
            return;
        }
        try {
            taskAssignmentSync.afterAssigned(taskId);
        } catch (Exception e) {
            LOGGER.warn("办理人落定后同步待办失败（已忽略）：taskId={}，err={}", taskId, e.getMessage());
        }
    }

    @Override
    public void deleteProcDefByName(String procName) {
        List<ProcessDefinition> processDefinitionList = repositoryService.createProcessDefinitionQuery().
                processDefinitionName(procName).orderByProcessDefinitionVersion().desc().list();
        String deployId = processDefinitionList.get(0).getDeploymentId();
        repositoryService.deleteDeployment(deployId, true);
    }

    //根据流程定义key值及业务key值，提交人，开启流程实例并完成流程提交操作，返回流程实例id
    @Override
    public String startProc(String procDefId, String busKey, String userName, String destActDefId, Map<String, Object> variables) throws Exception {
        LOGGER.debug("进入开启流程方法");
        identityService.setAuthenticatedUserId(userName);   //设置流程开启人
//        variables.put("submitUser", userName);              //设置提交人
//        ProcessInstance processInstance = runtimeService.startProcessInstanceById(procDefId, busKey, variables);
//        ProcessInstance processInstance = runtimeService.startProcessInstanceByKey(procDefId, variables);

        // 如果 nextUserList有值，则清空 nextUser的值，避免重复
        /*if(String.valueOf(variables.get("nextUser")).contains(",")) { // 说明是多参与者，使用 nextUserList参数
            variables.put("nextUser", "");
        }*/
        ProcessInstance processInstance = runtimeService.startProcessInstanceByKey(procDefId, busKey, variables);
        Task task = taskService.createTaskQuery().processInstanceId(processInstance.getId()).singleResult();

        String taskId = task.getId();
        taskService.setAssignee(taskId, userName);
//        procInstMapper.addIsPass(taskId, 0);                             //设置是否通过
//        taskService.addComment(taskId, processInstance.getId(), (variables.get("comment") == null ? "" : String.valueOf(variables.get("comment"))));      //设置审批意见
        JSONObject vars = JSONObject.parseObject(JSONObject.toJSONString(variables));
        if (vars == null) {
            vars = new JSONObject();
        }
        if(vars.containsKey("skip") && !"".equals(vars.getString("skip"))) {
            submitTo(task.getId(), userName, destActDefId, vars);
        } else {
            Map<String, List<String>> nextAssignments = parseNextAssignments(vars);
            vars.remove("nextAssignments");
            addApprovalComment(taskId, task.getProcessInstanceId(), userName, vars);
            BpmnModel bpmnModel = repositoryService.getBpmnModel(task.getProcessDefinitionId());
            prepareNextAssignments(task.getId(), processInstance.getId(), bpmnModel, nextAssignments);
            Set<String> beforeTaskIds = activeTaskIds(processInstance.getId());
            taskService.complete(task.getId());
            applyNextAssignmentsAfterComplete(processInstance.getId(), bpmnModel, beforeTaskIds, nextAssignments, vars);

        }
        LOGGER.debug("结束开启流程方法");
        return processInstance.getId();
    }

    @Override
    public List<Task> queryToDoTasks(String userName) throws Exception {
        return taskService.createTaskQuery().taskAssignee(userName).list();
    }

    @Override
    public List<Task> todo(String userName, String procDefId, JSONObject variables, List<String> agentList) throws Exception {
        int pageSize = Integer.valueOf(String.valueOf(variables.get("pageSize")));
        int pageNo = Integer.valueOf(String.valueOf(variables.get("pageNo")));

        String busKey = null;
        if(variables.get("busKey") != null && StringUtils.isNotBlank((String) variables.get("busKey"))) {
            busKey = String.valueOf(variables.get("busKey"));
        }
        if(!CollectionUtils.isEmpty(agentList)) { // 查询包含被代理人的待办
            agentList.add(userName);
            int start = (pageNo - 1) * pageSize;
            int end = pageNo * pageSize;
            return procInstMapper.findTodoWithAgent(agentList, procDefId, busKey, start, end);
        }
        TaskQuery taskQuery = taskService.createTaskQuery().taskAssignee(userName);
        if(StringUtils.isNotBlank(procDefId)) {
//            taskQuery.processDefinitionKey(procDefId);
            taskQuery.processDefinitionKeyLike(procDefId + "%");
        }
        if(StringUtils.isNotBlank(busKey)) {
            taskQuery.processInstanceBusinessKey(busKey);
        }
        return taskQuery.orderByTaskCreateTime().desc().listPage((pageNo - 1) * pageSize, pageSize);
    }

    @Override
    public long todoCount(String userName, String procDefId, JSONObject variables, List<String> agentList) throws Exception {
        String busKey = null;
        if(variables.get("busKey") != null && StringUtils.isNotBlank((String) variables.get("busKey"))) {
            busKey = String.valueOf(variables.get("busKey"));
        }
        if(!CollectionUtils.isEmpty(agentList)) { // 查询包含被代理人的待办
            agentList.add(userName);
            return procInstMapper.findTodoWithAgentCount(agentList, procDefId, busKey);
        }
        TaskQuery taskQuery = taskService.createTaskQuery().taskAssignee(userName);
        if(StringUtils.isNotBlank(procDefId)) {
//            taskQuery.processDefinitionKey(procDefId);
            taskQuery.processDefinitionKeyLike(procDefId + "%");
        }
        if(StringUtils.isNotBlank(busKey)) {
            taskQuery.processInstanceBusinessKey(busKey);
        }
        return taskQuery.count();
    }

    @Override
    public void submit(String InstId, String userName, Map<String, Object> variables) throws Exception {
        LOGGER.debug("进入再次提交流程方法");
        lockProcessInstance(InstId);
        Task task = taskService.createTaskQuery().processInstanceId(InstId).singleResult();
        if (task == null) {
            LOGGER.debug("当前流程实例不存在");
            throw new BusinessException("当前流程实例不存在");
        }
        String taskId = task.getId();
        variables.put("submitUser", userName);              //设置提交人
        taskService.setVariables(taskId, variables);
        taskService.setAssignee(taskId, userName);           //设置审批人，获取审批历史时使用
        procInstMapper.addIsPass(taskId, 0);
        taskService.addComment(taskId, task.getProcessInstanceId(), (variables.get("comment") == null ? "" : String.valueOf(variables.get("comment"))));
        taskService.complete(taskId);
        LOGGER.debug("结束再次提交流程方法");
    }

    public String submit(String taskId, String userName, String actDefId, Map<String, Object> variables) throws Exception {
        LOGGER.info("用户 {}提交任务 {}参数 {}", userName, taskId, variables);
        JSONObject vars = JSONObject.parseObject(JSONObject.toJSONString(variables));
        if (vars == null) {
            vars = new JSONObject();
        }
        // 下一节点处理人选择：{ nodeId, users[] }，仅用于本次提交分配，不写入流程业务变量
        Map<String, List<String>> nextAssignments = parseNextAssignments(vars);
        vars.remove("nextAssignments");

        // 同一流程实例串行化：加锁后重新校验任务，避免并发提交/多实例交叉分配
        Task lockedTask = lockTask(taskId);
        Task task = validateTaskUser(lockedTask.getId(), userName, vars);
        String procInstId = task.getProcessInstanceId();
        String procDefId = task.getProcessDefinitionId();
        BpmnModel bpmnModel = repositoryService.getBpmnModel(procDefId);

        prepareNextAssignments(task.getId(), procInstId, bpmnModel, nextAssignments);
        Set<String> beforeTaskIds = activeTaskIds(procInstId);
        taskService.complete(task.getId());
        applyNextAssignmentsAfterComplete(procInstId, bpmnModel, beforeTaskIds, nextAssignments, vars);


        LOGGER.info("结束提交流程 {}", taskId);
        return procInstId;
    }

    /* ==================== 并发控制与按节点处理人分配 ==================== */

    /**
     * 先锁定流程实例根执行行，再返回加锁后的最新任务。
     * 锁语句本身是当前读，不会像普通 SELECT 那样在可重复读隔离级别下产生旧快照，
     * 后续查询/complete/分配均在同一事务内串行执行。
     */
    private Task lockTask(String taskId) throws BusinessException {
        // 第一步：锁定任务行（当前读）并取流程实例 ID；任务已被处理时直接返回 null
        String procInstId = procInstMapper.lockProcessByTaskId(taskId);
        if (procInstId == null) {
            throw new BusinessException("任务已处理或不存在，请刷新待办后重试");
        }
        // 第二步：锁定流程实例根执行行，确保同一实例下并行分支/多实例的提交严格串行
        String locked = procInstMapper.lockProcessInstance(procInstId);
        if (locked == null) {
            throw new BusinessException("流程实例不存在或已结束，请刷新待办后重试");
        }
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            throw new BusinessException("任务已处理或不存在，请刷新待办后重试");
        }
        return task;
    }

    private void lockProcessInstance(String procInstId) throws BusinessException {
        if (StringUtils.isBlank(procInstId)) {
            throw new BusinessException("流程实例ID不能为空");
        }
        String locked = procInstMapper.lockProcessInstance(procInstId);
        if (locked == null) {
            throw new BusinessException("流程实例不存在或已结束：" + procInstId);
        }
    }

    private Set<String> activeTaskIds(String procInstId) {
        Set<String> ids = new HashSet<>();
        List<Task> tasks = taskService.createTaskQuery().processInstanceId(procInstId).list();
        if (tasks != null) {
            for (Task task : tasks) {
                ids.add(task.getId());
            }
        }
        return ids;
    }

    /**
     * 解析前端提交的按节点选人参数。
     * 支持格式：[{ "nodeId": "Task_1", "users": ["LISI", "ZHANGSAN"] }]
     */
    private Map<String, List<String>> parseNextAssignments(Map<String, Object> variables) throws BusinessException {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (variables == null) {
            return result;
        }
        Object raw = variables.get("nextAssignments");
        if (raw == null) {
            return result;
        }
        Collection<?> items;
        if (raw instanceof JSONArray) {
            items = (JSONArray) raw;
        } else if (raw instanceof Collection) {
            items = (Collection<?>) raw;
        } else if (raw instanceof String) {
            String text = String.valueOf(raw).trim();
            if (StringUtils.isBlank(text)) {
                return result;
            }
            try {
                items = JSONArray.parseArray(text);
            } catch (Exception e) {
                throw new BusinessException("下一节点处理人参数格式错误");
            }
        } else {
            throw new BusinessException("下一节点处理人参数格式错误");
        }
        for (Object item : items) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<?, ?> map = (Map<?, ?>) item;
            String nodeId = map.get("nodeId") == null ? "" : String.valueOf(map.get("nodeId")).trim();
            List<String> users = normalizeUsers(map.get("users"));
            if (StringUtils.isBlank(nodeId) || users.isEmpty()) {
                throw new BusinessException("下一节点处理人参数不完整");
            }
            List<String> existing = result.get(nodeId);
            if (existing == null) {
                result.put(nodeId, users);
            } else {
                LinkedHashSet<String> merged = new LinkedHashSet<>(existing);
                merged.addAll(users);
                result.put(nodeId, new ArrayList<>(merged));
            }
        }
        return result;
    }

    private List<String> normalizeUsers(Object rawUsers) {
        List<String> values = new ArrayList<>();
        if (rawUsers == null) {
            return values;
        }
        if (rawUsers instanceof Collection) {
            for (Object user : (Collection<?>) rawUsers) {
                if (user != null) {
                    values.add(String.valueOf(user));
                }
            }
        } else if (rawUsers instanceof String) {
            values.addAll(Arrays.asList(String.valueOf(rawUsers).split("[,，]")));
        } else {
            values.add(String.valueOf(rawUsers));
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String value : values) {
            String trimmed = value == null ? "" : value.trim();
            if (StringUtils.isNotBlank(trimmed) && seen.add(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /**
     * 完成任务前准备多实例变量：
     * 1) 普通节点只能选 1 人；2) 集合型多实例把所选人员按顺序写入 collection 变量；
     * 3) 顺序多实例要求办理人表达式引用元素变量，保证后续实例也能自动派给下一人。
     */
    private void prepareNextAssignments(String taskId, String procInstId, BpmnModel bpmnModel,
                                        Map<String, List<String>> assignments) throws BusinessException {
        if (assignments == null || assignments.isEmpty()) {
            return;
        }
        for (Map.Entry<String, List<String>> entry : assignments.entrySet()) {
            String nodeId = entry.getKey();
            List<String> users = entry.getValue();
            FlowElement element = bpmnModel.getFlowElement(nodeId);
            if (!(element instanceof UserTask)) {
                throw new BusinessException("下一节点不是用户任务：" + nodeId);
            }
            UserTask userTask = (UserTask) element;
            String nodeName = StringUtils.isBlank(userTask.getName()) ? nodeId : userTask.getName();
            MultiInstanceLoopCharacteristics mi = userTask.getLoopCharacteristics();
            if (mi == null) {
                if (users.size() != 1) {
                    throw new BusinessException("节点「" + nodeName + "」不是多实例，只能选择一名处理人");
                }
                continue;
            }
            if (users.isEmpty()) {
                throw new BusinessException("多实例节点「" + nodeName + "」至少选择一名处理人");
            }
            String collectionVar = extractVariableName(mi.getInputDataItem());
            if (StringUtils.isBlank(mi.getInputDataItem()) && StringUtils.isBlank(mi.getLoopCardinality())) {
                throw new BusinessException("多实例节点「" + nodeName + "」未配置集合变量或基数，无法分配处理人");
            }
            if (mi.isSequential()) {
                String elementVar = mi.getElementVariable();
                String assignee = userTask.getAssignee();
                if (StringUtils.isBlank(collectionVar) || StringUtils.isBlank(elementVar)
                        || !referencesVariable(assignee, elementVar)) {
                    throw new BusinessException("顺序多实例节点「" + nodeName + "」需配置集合变量、元素变量，且办理人引用元素变量（如 ${"
                            + (StringUtils.isBlank(elementVar) ? "user" : elementVar) + "}）");
                }
            } else if (StringUtils.isBlank(collectionVar)) {
                Integer cardinality = parseStaticCardinality(mi.getLoopCardinality());
                if (cardinality == null) {
                    throw new BusinessException("多实例节点「" + nodeName + "」集合变量需为简单变量（如 ${users}）或固定基数");
                }
                if (cardinality != users.size()) {
                    throw new BusinessException("多实例节点「" + nodeName + "」需选择 " + cardinality + " 名处理人");
                }
            }
            if (StringUtils.isNotBlank(collectionVar)) {
                // 流程实例级变量：后续即使经过并行汇聚节点进入多实例，也能被引擎正确解析
                runtimeService.setVariable(procInstId, collectionVar, new ArrayList<>(users));
            }
        }
    }

    /**
     * 完成任务后只处理本次提交新生成的任务（提交前活动任务 ID 差集）。
     * 同一流程实例已加行锁，因此差集不会包含其他并发提交生成的任务。
     */
    private void applyNextAssignmentsAfterComplete(String procInstId, BpmnModel bpmnModel,
                                                   Set<String> beforeTaskIds,
                                                   Map<String, List<String>> assignments,
                                                   JSONObject variables) throws BusinessException {
        List<Task> activeTasks = taskService.createTaskQuery().processInstanceId(procInstId).list();
        List<Task> newTasks = new ArrayList<>();
        if (activeTasks != null) {
            for (Task active : activeTasks) {
                if (!beforeTaskIds.contains(active.getId())) {
                    newTasks.add(active);
                }
            }
        }
        Map<String, List<Task>> tasksByNode = new LinkedHashMap<>();
        for (Task newTask : newTasks) {
            tasksByNode.computeIfAbsent(newTask.getTaskDefinitionKey(), k -> new ArrayList<>()).add(newTask);
        }
        Set<String> coveredNodes = new HashSet<>();
        if (assignments != null) {
            for (Map.Entry<String, List<String>> entry : assignments.entrySet()) {
                String nodeId = entry.getKey();
                List<String> users = entry.getValue();
                List<Task> nodeTasks = tasksByNode.get(nodeId);
                if (CollectionUtils.isEmpty(nodeTasks)) {
                    // 节点被条件/自动跳过时不会生成任务，不影响本次提交
                    LOGGER.warn("提交选择处理人的节点 {} 未生成本次新任务，跳过分配 procInstId={}", nodeId, procInstId);
                    continue;
                }
                coveredNodes.add(nodeId);
                FlowElement element = bpmnModel.getFlowElement(nodeId);
                UserTask userTask = element instanceof UserTask ? (UserTask) element : null;
                String nodeName = userTask != null && StringUtils.isNotBlank(userTask.getName()) ? userTask.getName() : nodeId;
                MultiInstanceLoopCharacteristics mi = userTask == null ? null : userTask.getLoopCharacteristics();
                if (mi == null) {
                    if (nodeTasks.size() != 1) {
                        throw new BusinessException("节点「" + nodeName + "」生成了异常数量的任务：" + nodeTasks.size());
                    }
                    taskService.setAssignee(nodeTasks.get(0).getId(), users.get(0));
                    syncAssigned(nodeTasks.get(0).getId());
                } else if (mi.isSequential()) {
                    if (nodeTasks.size() != 1) {
                        throw new BusinessException("顺序多实例节点「" + nodeName + "」本次应生成 1 个任务，实际生成 " + nodeTasks.size() + " 个");
                    }
                    // 后续实例由引擎按集合顺序 + 办理人表达式派发；当前实例按所选第一人兜底
                    taskService.setAssignee(nodeTasks.get(0).getId(), users.get(0));
                    syncAssigned(nodeTasks.get(0).getId());
                } else {
                    if (nodeTasks.size() != users.size()) {
                        throw new BusinessException("多实例节点「" + nodeName + "」需选择 " + users.size()
                                + " 名处理人，但流程实际生成 " + nodeTasks.size() + " 个并行任务，请检查多实例配置或所选人数");
                    }
                    sortTasksByCreateOrder(nodeTasks);
                    for (int i = 0; i < nodeTasks.size(); i++) {
                        taskService.setAssignee(nodeTasks.get(i).getId(), users.get(i));
                        syncAssigned(nodeTasks.get(i).getId());
                    }
                }
            }
        }

        // 兼容旧调用方：仅当未传 nextAssignments 且本次新任务存在未分配任务时，才用 nextUser 兜底
        Object nextUser = variables == null ? null : variables.get("nextUser");
        if ((assignments == null || assignments.isEmpty()) && nextUser != null
                && StringUtils.isNotBlank(String.valueOf(nextUser))) {
            for (Task newTask : newTasks) {
                if (!coveredNodes.contains(newTask.getTaskDefinitionKey())
                        && StringUtils.isBlank(newTask.getAssignee())) {
                    taskService.setAssignee(newTask.getId(), String.valueOf(nextUser));
                    syncAssigned(newTask.getId());
                    break;
                }
            }
        }
    }

    private void sortTasksByCreateOrder(List<Task> tasks) {
        tasks.sort((a, b) -> {
            Date da = a.getCreateTime();
            Date db = b.getCreateTime();
            long ta = da == null ? 0L : da.getTime();
            long tb = db == null ? 0L : db.getTime();
            if (ta != tb) {
                return Long.compare(ta, tb);
            }
            return compareIds(a.getId(), b.getId());
        });
    }

    private int compareIds(String a, String b) {
        if (a == null) {
            return b == null ? 0 : -1;
        }
        if (b == null) {
            return 1;
        }
        if (a.length() != b.length()) {
            return Integer.compare(a.length(), b.length());
        }
        return a.compareTo(b);
    }

    private String extractVariableName(String expression) {
        if (StringUtils.isBlank(expression)) {
            return null;
        }
        String value = expression.trim();
        Matcher matcher = Pattern.compile("^[$#]\\{\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\}$").matcher(value);
        if (matcher.matches()) {
            return matcher.group(1);
        }
        if (value.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            return value;
        }
        return null;
    }

    private boolean referencesVariable(String expression, String variable) {
        if (StringUtils.isBlank(expression) || StringUtils.isBlank(variable)) {
            return false;
        }
        return Pattern.compile("[$#]\\{\\s*" + Pattern.quote(variable) + "\\s*\\}").matcher(expression).find();
    }

    private Integer parseStaticCardinality(String expression) {
        if (StringUtils.isBlank(expression)) {
            return null;
        }
        String value = expression.trim();
        Matcher matcher = Pattern.compile("^[$#]\\{\\s*(\\d+)\\s*\\}$").matcher(value);
        if (matcher.matches()) {
            value = matcher.group(1);
        }
        if (value.matches("\\d+")) {
            try {
                return Integer.valueOf(value);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public void findProcDefByProcKey(String procKey) {
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery().processDefinitionKey(procKey).latestVersion().singleResult();
    }

    @Override
    public List<ProcInstance> findAllProc() throws Exception {
//       List<ProcessInstance> procInstList = runtimeService.createProcessInstanceQuery().includeProcessVariables().list();
        List<ProcInstance> piList = new ArrayList<ProcInstance>();

//       if(procInstList != null && procInstList.size() > 0)
//       {
//           for(ProcessInstance processInstance : procInstList)
//           {
//               ProcInstance pi = new ProcInstance();
//               pi.setSubmitUserName(processInstance.getProcessVariables().get("submitUser").toString());
//               pi.setCurNode(runtimeService.createExecutionQuery().processInstanceId(pi.getId()).singleResult().getActivityId());
//               piList.add(pi);
//           }
//       }
        return piList;
    }


    public ProcInstance findProcInstById(String procInstId, HistoricProcessInstance pi) throws Exception {
        LOGGER.debug("进入获取流程实例信息方法");
        if (pi == null) {
            pi = historyService.createHistoricProcessInstanceQuery().processInstanceId(procInstId).singleResult();
        }
        ProcInstance procInstance = new ProcInstance();
        if (pi != null) {
            procInstance.setProcInstId(procInstId);
            ProcessDefinition procDef = repositoryService.createProcessDefinitionQuery().
                    processDefinitionId(pi.getProcessDefinitionId()).singleResult();
            procInstance.setProcName(procDef != null ? procDef.getName() : null);
//            Map<String,Object> map = pi.getProcessVariables();
            if (pi.getProcessVariables().get("submitUser") != null) {
                procInstance.setSubmitUser(pi.getProcessVariables().get("submitUser").toString());
            }
            Execution execution = runtimeService.createExecutionQuery().processInstanceId(pi.getId()).singleResult();
            if (execution == null) {
                procInstance.setCurNode("已结束");
            } else {
                procInstance.setCurNode(execution.getActivityId());
            }
            LOGGER.debug("结束获取流程实例信息方法");
            return procInstance;
        } else {
            LOGGER.debug("流程实例不存在 insId={}", procInstId);
            throw new BusinessException("该流程实例不存在！");
        }
    }

    @Override
    public String createModal(String modalName, String modalDesc, String systemId, String userId) throws Exception {
        LOGGER.debug("进入创建流程页面方法");
        ObjectMapper objectMapper = new ObjectMapper();
        ObjectNode editorNode = objectMapper.createObjectNode();
        editorNode.put("id", "canvas");
        editorNode.put("resourceId", "canvas");

        ObjectNode stencilSetNode = objectMapper.createObjectNode();
        stencilSetNode.put("namespace", "http://b3mn.org/stencilset/bpmn2.0#");
        ObjectNode propertyNode = objectMapper.createObjectNode();
        propertyNode.put("name", modalName);
        editorNode.put("stencilset", stencilSetNode);
        editorNode.put("properties", propertyNode);

        Model modelData = repositoryService.newModel();
        ObjectNode modelObjectNode = objectMapper.createObjectNode();
        modelObjectNode.put(MODEL_NAME, modalName);
        modelObjectNode.put(MODEL_REVISION, 1);
//        String description = "hello1111";
        modelObjectNode.put(MODEL_DESCRIPTION, modalDesc);
        modelData.setMetaInfo(modelObjectNode.toString());
        modelData.setName(modalName);
        //保存模型
        repositoryService.saveModel(modelData);
        repositoryService.addModelEditorSource(modelData.getId(), editorNode.toString().getBytes("utf-8"));
//        repositoryService.addModelEditorSourceExtra();
        //保存模型明细信息
        ModelDetail modelDetail = new ModelDetail();
//        modelDetail.setId(UUIDUtil.getUUID());
        modelDetail.setModelId(modelData.getId());
        modelDetail.setCreUserId(userId);
        modelDetail.setModUserId(userId);
        modelDetail.setSystemId(systemId);
        modelDetail.setDepStatus("0");
        modelDetail.setDataStatus("1");
        modelMapper.addModelDetail(modelDetail);
        LOGGER.debug("结束创建流程页面方法");
        return modelData.getId();

    }

    @Override
    public String copyModel(String oriModelId, String modelName, String systemId, String modelDesc, String userId) throws Exception {
        LOGGER.debug("进入复制流程页面方法");
        ObjectMapper objectMapper = new ObjectMapper();
        Model model = repositoryService.newModel();
        ObjectNode modelObjectNode = objectMapper.createObjectNode();
        modelObjectNode.put(MODEL_NAME, modelName);
        modelObjectNode.put(MODEL_REVISION, 1);
        modelObjectNode.put(MODEL_DESCRIPTION, modelDesc);
        model.setMetaInfo(modelObjectNode.toString());
        model.setName(modelName);
        //保存模型
        repositoryService.saveModel(model);
        ObjectNode sourceObjectNode = (ObjectNode) (objectMapper.readTree(repositoryService.getModelEditorSource(oriModelId))).deepCopy();
        ((ObjectNode) (sourceObjectNode.get("properties"))).put("name", modelName);
        repositoryService.addModelEditorSource(model.getId(), sourceObjectNode.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        repositoryService.addModelEditorSourceExtra(model.getId(), repositoryService.getModelEditorSourceExtra(oriModelId));
        //保存模型明细信息
        ModelDetail modelDetail = new ModelDetail();
//        modelDetail.setId(UUIDUtil.getUUID());
        modelDetail.setModelId(model.getId());
        modelDetail.setCreUserId(userId);
        modelDetail.setModUserId(userId);
        modelDetail.setSystemId(systemId);
        modelDetail.setDepStatus("0");
        modelDetail.setDataStatus("1");
        modelMapper.addModelDetail(modelDetail);
        LOGGER.debug("结束复制流程页面方法");
        return model.getId();
    }

    @Override
    public void saveModal(String modelId, String name, String json_xml, String svg_xml, String description) throws Exception {
        LOGGER.debug("进入保存流程方法");
        Model model = repositoryService.getModel(modelId);
        if (model == null) {
            LOGGER.debug("流程定义不存在 modelid={}", modelId);
            throw new BusinessException("该流程定义不存在！");
        }
        if (model.getDeploymentId() != null) {
            LOGGER.debug("流程已被部署不能保存 modelid={}", modelId);
            throw new BusinessException("流程已被部署不能保存修改！");
        }
        ObjectNode modelJson = (ObjectNode) objectMapper.readTree(model.getMetaInfo());
        modelJson.put(MODEL_NAME, name);
        modelJson.put(MODEL_DESCRIPTION, description);
        model.setMetaInfo(modelJson.toString());
        model.setName(name);

        repositoryService.saveModel(model);

        repositoryService.addModelEditorSource(model.getId(), json_xml.getBytes("utf-8"));

        // Q-17：经典 JSON 设计器已下线，saveModal 仅接受 BPMN XML（新版设计器走 DesignerService）
        byte[] savedSource = repositoryService.getModelEditorSource(modelId);
        String savedText = savedSource == null ? "" : new String(savedSource, java.nio.charset.StandardCharsets.UTF_8).trim();
        if (!savedText.startsWith("<")) {
            throw new BusinessException("经典版设计器已下线，请使用新版流程设计器保存 BPMN XML！");
        }
        XMLInputFactory newXif = XmlUtil.createSafeXmlInputFactory();
        XMLStreamReader newXtr = newXif.createXMLStreamReader(new InputStreamReader(new ByteArrayInputStream(savedSource), "UTF-8"));
        BpmnModel bpmnModel = new BpmnXMLConverter().convertToBpmnModel(newXtr);
        if (bpmnModel.getMainProcess() == null) {
            LOGGER.debug("流程定义不能为空！modelId={}", modelId);
            throw new BusinessException("流程定义不能为空！");
        }
        byte[] bpmnBytes = savedSource;
        ByteArrayInputStream inputStream = new ByteArrayInputStream(bpmnBytes);
        SchemaFactory factory = SchemaFactory.newInstance("http://www.w3.org/2001/XMLSchema");
        Schema schema = null;
//        String path = ResourceUtils.getURL("classpath:").getPath() + "schema/BPMN20.xsd";
//        ClassPathResource fileResource = new ClassPathResource("schema/BPMN20.xsd");
//        InputStream inputStream1 = fileResource.getInputStream();
//        StreamSource streamSource = new StreamSource(inputStream1);
//        File schemaFile = fileResource.getFile();
//        fileResource.getInputStream()
//        schema = factory.newSchema(schemaFile);
        schema = factory.newSchema(this.getClass().getClassLoader().getResource("schema/BPMN20.xsd"));
//        Enumeration<URL> enumeration = this.getClass().getClassLoader().getResources("schema/");
//        if(enumeration.hasMoreElements())
//        {
//            URL url = enumeration.nextElement();
//            System.out.println(url.getPath());
//        }
        Validator validator = schema.newValidator();
        validator.validate(new StreamSource(inputStream));

        InputStream svgStream = new ByteArrayInputStream(svg_xml.getBytes("utf-8"));
        TranscoderInput input = new TranscoderInput(svgStream);

        PNGTranscoder transcoder = new PNGTranscoder();
        // Setup output
        ByteArrayOutputStream outStream = new ByteArrayOutputStream();
        TranscoderOutput output = new TranscoderOutput(outStream);

        // Do the transformation
        transcoder.transcode(input, output);
        final byte[] result = outStream.toByteArray();
        repositoryService.addModelEditorSourceExtra(model.getId(), result);
        outStream.close();
        LOGGER.debug("结束保存流程方法");
    }

    @Override
    public ObjectNode getEditorJson(String modelId) throws Exception {
        ObjectNode modelNode = null;
        Model model = this.repositoryService.getModel(modelId);
        if (model != null) {
            if (StringUtils.isNotEmpty(model.getMetaInfo())) {
                modelNode = (ObjectNode) this.objectMapper.readTree(model.getMetaInfo());
            } else {
                modelNode = this.objectMapper.createObjectNode();
                modelNode.put("name", model.getName());
            }
            modelNode.put("modelId", model.getId());
            ObjectNode editorJsonNode = (ObjectNode) this.objectMapper.readTree(new String(this.repositoryService.getModelEditorSource(model.getId()), "utf-8"));
            modelNode.put("model", editorJsonNode);
        }
        return modelNode;
    }

    @Override
    public ObjectNode getEditorJsonAndComment(String modelIdAndInstId) throws Exception {
        LOGGER.debug("进入查询流程图及审批意见方法");
        ObjectNode modelNode = null;
        String modelId = modelIdAndInstId.split(":")[1];
        String procInstId = modelIdAndInstId.split(":")[0];

        Model model = this.repositoryService.getModel(modelId);
        if (model != null) {
            if (StringUtils.isNotEmpty(model.getMetaInfo())) {
                modelNode = (ObjectNode) this.objectMapper.readTree(model.getMetaInfo());
            } else {
                modelNode = this.objectMapper.createObjectNode();
                modelNode.put("name", model.getName());
            }
            modelNode.put("modelId", model.getId());
            ObjectNode editorJsonNode = (ObjectNode) this.objectMapper.readTree(new String(this.repositoryService.getModelEditorSource(model.getId()), "utf-8"));
            modelNode.put("model", editorJsonNode);

            //查询审批意见
            List<ProcInstComment> commentList = procInstMapper.queryCommentByProcInstId(procInstId);
            String commentJsonStr = this.objectMapper.writeValueAsString(commentList);
            JsonNode commentJsonNode = this.objectMapper.readTree(commentJsonStr);
            modelNode.put("comments", commentJsonNode);

            //查询当前活动节点坐标信息
            ProcessInstance processInstance = runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult();
            Map<String, Object> hlMap = new HashMap<String, Object>();
            String curActivityId = "";
//            String procDefId = "";
            if (processInstance == null)     //表示流程实例已结束
            {
                HistoricProcessInstance historicProcessInstance = historyService.createHistoricProcessInstanceQuery()
                        .processInstanceId(procInstId).singleResult();
                if (historicProcessInstance == null) {
                    LOGGER.debug("流程实例信息不存在，procInstId={}", procInstId);
                    throw new BusinessException("该流程实例已被删除！");
                }
//                procDefId = historicProcessInstance.getProcessDefinitionId();
                curActivityId = historicProcessInstance.getEndActivityId();
            } else                            //流程正在运行中
            {
//                procDefId = processInstance.getProcessDefinitionId();
                curActivityId = processInstance.getActivityId();
            }
//            ProcessDefinitionEntity processDefinitionEntity = (ProcessDefinitionEntity)repositoryService.getProcessDefinition(procDefId);
//            ActivityImpl activityImpl = processDefinitionEntity.findActivity(curActivityId);
//                System.out.println("**" + activityImpl.getId()+"*"+activityImpl.getProperties().get("name").toString() + "*" +activityImpl.getProperties().get("type".toString()));
            hlMap.put("activitiName", curActivityId);
            String hlJson = this.objectMapper.writeValueAsString(hlMap);
            JsonNode hlJsonNode = this.objectMapper.readTree(hlJson);
            modelNode.put("hldiv", hlJsonNode);

        } else {
            LOGGER.debug("流程定义信息不存在 modelId={}", modelId);
            throw new BusinessException("操作失败，流程实例对应的流程定义信息不存在！");
        }
        LOGGER.debug("结束查询流程图及审批意见方法");
        return modelNode;
    }

    @Override
    public Map findAllModel() throws Exception {
        LOGGER.debug("进入流程定义默认查询方法");
        Map resMap = new HashMap<String, List>();
        List<ModelVo> modelVoList = modelMapper.findAllModel();
        for (ModelVo modelVo : modelVoList) {
            if ("0".equals(modelVo.getDepStatus()))      //流程未部署则实例数为0
            {
                modelVo.setInstCount("0");
            } else {
                if (modelVo.getInstId() == null)      //流程已部署未开启实例则实例数为0
                {
                    modelVo.setInstCount("0");
                }
                //流程仅有一个实例并且该实例已结束则修改运行实例数为0
                if ("1".equals(modelVo.getInstCount()) && modelVo.getDefId() == null) {
                    modelVo.setInstCount("0");
                }
            }
        }
        resMap.put("modelVoList", modelVoList);
        List<SystemType> systemList = modelMapper.findAllSystem();
        resMap.put("systemList", systemList);
        LOGGER.debug("结束流程定义默认查询方法");
        return resMap;
    }

    @Override
    public Map findModel(String systemId, String modelName, String depStat) {
        LOGGER.debug("进入流程定义查询方法");
        Map resMap = new HashMap<String, List>();
        List<ModelVo> modelVoList = modelMapper.findModel(null, systemId, modelName, depStat);
        for (ModelVo modelVo : modelVoList) {
            if ("0".equals(modelVo.getDepStatus()))      //流程未部署则实例数为0
            {
                modelVo.setInstCount("0");
            } else {
                if (modelVo.getInstId() == null)      //流程未开启实例则实例数为0
                {
                    modelVo.setInstCount("0");
                }
            }
        }
        resMap.put("modelVoList", modelVoList);
        List<SystemType> systemList = modelMapper.findAllSystem();
        resMap.put("systemList", systemList);
        LOGGER.debug("结束流程定义查询方法");
        return resMap;
    }

    @Override
    public void depModelByIdAndName(String modelId, String modelName) throws Exception {
        LOGGER.debug("进入部署流程方法。。。");
        String depStat = modelMapper.checkDepStat(modelId);     //判断是否已部署
        if ("1".equals(depStat)) {
            LOGGER.debug("该流程已被部署不能重复部署 modelId={}", modelId);
            throw new BusinessException("该流程已被部署，不能重复部署！");
        }
        byte[] editorSource = repositoryService.getModelEditorSource(modelId);
        if (editorSource == null || editorSource.length == 0) {
            throw new BusinessException("流程定义为空，无法部署！");
        }
        byte[] bpmnBytes;
        if (isNewBpmnModel(modelId, editorSource)) {
            // 新版设计器（bpmn2）保存的 editor source 已是标准 BPMN XML，直接部署
            bpmnBytes = editorSource;
        } else {
            throw new BusinessException("经典版 JSON 流程模型已停止支持，请使用新版设计器重新保存或导入 BPMN XML！");
        }
        String processName = modelName + ".bpmn20.xml";
//        Deployment deployment = repositoryService.createDeployment().name(modelName).addString(processName, new String(bpmnBytes)).deploy();
        DeploymentBuilder deploymentBuilder = repositoryService.createDeployment();
        deploymentBuilder = deploymentBuilder.name(modelName);
        // 直接写入 UTF-8 字节，避免 new String(bytes) 使用平台默认字符集（中文 Windows 为 GBK）导致 BPMN 内节点名乱码
        deploymentBuilder = deploymentBuilder.addInputStream(processName, new ByteArrayInputStream(bpmnBytes));
        Deployment deployment = deploymentBuilder.deploy();
        modelMapper.updateDepId(deployment.getId(), modelId);
        modelMapper.updateDepStat("1", modelId);
        LOGGER.debug("结束部署流程方法。。。");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offlineModelById(String modelId) throws Exception {
        LOGGER.debug("进入下线流程方法。。。");
//        List taskList = taskService.createTaskQuery().processDefinitionId(modelId).list();
        int taskCount = modelMapper.findTaskByModelId(modelId);
        if (taskCount > 0) {
            LOGGER.debug("流程有正在运行中的实例，无法下线 modelId={}", modelId);
            throw new BusinessException("该流程有正在运行中的实例，无法下线！");
        }
        ProcModel procModel = modelMapper.findModelById(modelId);
        if (procModel == null) {
            LOGGER.debug("流程信息不存在！ modelId={}", modelId);
            throw new BusinessException("流程信息不存在！！");
        }
        String deployId = procModel.getDepId();
        if (deployId == null) {
            LOGGER.debug("流程已在下线状态 modelId={}", modelId);
            throw new BusinessException("该流程已在下线状态，请刷新浏览器！");
        }
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery().deploymentId(deployId).singleResult();
        if (processDefinition == null) {
            LOGGER.debug("流程已在下线状态 modelId={}", modelId);
            throw new BusinessException("该流程已在下线状态，请刷新浏览器！");
        }
//        modelMapper.updateDepId("",modelId);
        repositoryService.deleteDeployment(deployId);   //删除 deployment，procdef，bytearray表记录，保留流程实例历史信息
        if (processDefinition != null) {
            processEngineConfiguration.getDeploymentManager().getProcessDefinitionCache().remove(processDefinition.getId());     //清除bpmnmodel缓存
        }
        // 清空部署 ID，避免二次下线/重新部署时仍指向已删除的 deployment
        modelMapper.updateDepId(null, modelId);
        modelMapper.updateDepStat("0", modelId);
    }

    /**
     * 判断模型是否为新版设计器保存的 bpmn2 模型（category=bpmn2，或 editor source 是 XML 文本）。
     */
    private boolean isNewBpmnModel(String modelId, byte[] editorSource) {
        Model model = repositoryService.getModel(modelId);
        if (model != null && "bpmn2".equalsIgnoreCase(model.getCategory())) {
            return true;
        }
        if (editorSource != null) {
            String text = new String(editorSource, java.nio.charset.StandardCharsets.UTF_8).trim();
            return text.startsWith("<");
        }
        return false;
    }

    @Override
    public InputStream showPng(String modelId) throws IOException {

        byte[] editorSourceExtra = this.repositoryService.getModelEditorSourceExtra(modelId);
        if (editorSourceExtra != null) {
            ByteArrayInputStream inStream = null;
            if (editorSourceExtra != null) {
                inStream = new ByteArrayInputStream(editorSourceExtra);
            }
            return inStream;
        } else {
            Model modelData = repositoryService.getModel(modelId);
            byte[] xmlBytes = repositoryService.getModelEditorSource(modelData.getId());
            if (xmlBytes == null || !new String(xmlBytes, java.nio.charset.StandardCharsets.UTF_8).trim().startsWith("<")) {
                throw new IOException("经典版 JSON 流程模型已停止支持，无法生成流程图");
            }
            BpmnModel bpmnModel;
            try {
                XMLStreamReader xmlReader = XmlUtil.createSafeXmlInputFactory()
                        .createXMLStreamReader(new InputStreamReader(new ByteArrayInputStream(xmlBytes), "UTF-8"));
                bpmnModel = new BpmnXMLConverter().convertToBpmnModel(xmlReader);
            } catch (Exception e) {
                throw new IOException("解析 BPMN XML 失败：" + e.getMessage(), e);
            }
            ProcessDiagramGenerator processDiagramGenerator = new DefaultProcessDiagramGenerator();
            return processDiagramGenerator.generatePngDiagram(bpmnModel, false);
        }

    }

    @Override
    public InputStream showPng2(String modelId) throws IOException {
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteModel(String modelId) throws Exception {
        LOGGER.debug("进入删除流程定义方法。。。");
        Map<String, String> map = modelMapper.findDepStatDepIdByModelId(modelId);
        if (map == null) {
            LOGGER.debug("流程定义不存在 modelId={}", modelId);
            throw new BusinessException("流程定义不存在,请刷新浏览器！");
        }
        if ("1".equals(map.get("depstatus"))) {
            LOGGER.debug("流程已部署不能删除 modelId={}", modelId);
            throw new BusinessException("流程已被部署，不能删除！");
        }
        // 未部署（或历史下线残留 deploymentId）均允许删除：先清理可能残留的 deployment，再删模型与明细
        String deploymentId = map.get("deploymentId");
        if (deploymentId != null && !deploymentId.trim().isEmpty()) {
            try {
                repositoryService.deleteDeployment(deploymentId.trim(), true);
            } catch (Exception e) {
                LOGGER.warn("删除残留 deployment 失败或不存在，继续删除模型 modelId={}, deploymentId={}: {}", modelId, deploymentId, e.getMessage());
            }
        }
        repositoryService.deleteModel(modelId);
        modelMapper.deleteModelDetail(modelId);
        LOGGER.debug("流程未部署，删除成功。。。" );
    }
    @Override
    public byte[] exportModel(String modelId) {
        LOGGER.debug("进入流程导出方法");
        try {
            byte[] bpmnBytes = null;
            ProcModel procModel = modelMapper.findModelById(modelId);
            if (procModel == null) {
                LOGGER.debug("流程定义不存在 modelId={}", modelId);
                throw new BusinessException("该流程不存在，无法导出！");
            }
            byte[] editorSource = repositoryService.getModelEditorSource(modelId);
            if (editorSource == null || editorSource.length == 0) {
                throw new BusinessException("流程定义为空，无法导出！");
            }
            if (isNewBpmnModel(modelId, editorSource)) {
                // 新版设计器（bpmn2）：editor source 即标准 BPMN XML，原样导出
                LOGGER.debug("结束流程导出方法（bpmn2）");
                return editorSource;
            }
            throw new BusinessException("经典版 JSON 流程模型已停止支持，无法导出！");
        } catch (Exception e) {
            e.printStackTrace();
            LOGGER.error("导出xml文件失败", e);
            return null;
        }

    }

    @Override
    public void importModel(MultipartFile file, String userId, String systemId) throws Exception {
        LOGGER.debug("进入流程导入方法");
        InputStream is = file.getInputStream();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        int temp;
        //一个一个字节的读取并写入
        while ((temp = is.read()) != (-1)) {
            byteArrayOutputStream.write(temp);
        }
        XMLInputFactory xif = XmlUtil.createSafeXmlInputFactory();
        InputStreamReader in = new InputStreamReader(new ByteArrayInputStream(byteArrayOutputStream.toByteArray()), "UTF-8");
        XMLStreamReader xtr = xif.createXMLStreamReader(in);
        BpmnModel bpmnModel = (new BpmnXMLConverter()).convertToBpmnModel(xtr);

        if (bpmnModel.getMainProcess() != null && bpmnModel.getMainProcess().getId() != null) {
            if (bpmnModel.getLocationMap().isEmpty()) {
                LOGGER.debug("导入bpmn文件失败！");
                throw new BusinessException("导入bpmn文件失败！");
            } else {
                String processName = null;
                if (StringUtils.isNotEmpty(bpmnModel.getMainProcess().getName())) {
                    processName = bpmnModel.getMainProcess().getName();
                } else {
                    processName = bpmnModel.getMainProcess().getId();
                }

                int count = modelMapper.findBySysidAndName(processName, systemId);
                if (count > 0) {
                    LOGGER.debug("流程名称重复，导入失败");
                    throw new BusinessException("流程名称重复，请更换流程名称后再试！");
                }

                Model modelData = repositoryService.newModel();
                ObjectNode modelObjectNode = (new ObjectMapper()).createObjectNode();
                modelObjectNode.put("name", processName);
                modelObjectNode.put("revision", 1);
                modelData.setMetaInfo(modelObjectNode.toString());
                modelData.setName(processName);
                repositoryService.saveModel(modelData);

                //保存模型详细信息
                ModelDetail modelDetail = new ModelDetail();
//                modelDetail.setId(UUIDUtil.getUUID());
                modelDetail.setModelId(modelData.getId());
                modelDetail.setCreUserId(userId);
                modelDetail.setModUserId(userId);
                modelDetail.setSystemId(systemId);
                modelDetail.setDepStatus("0");
                modelDetail.setDataStatus("1");
                modelMapper.addModelDetail(modelDetail);

                modelData.setCategory("bpmn2");
                repositoryService.saveModel(modelData);
                repositoryService.addModelEditorSource(modelData.getId(), byteArrayOutputStream.toByteArray());
                LOGGER.debug("结束流程导入方法");
            }
        } else {
            LOGGER.debug("导入bpmn文件失败！");
            throw new BusinessException("导入bpmn文件失败！");
        }
    }

    @Override
    public void completeTaskByProcId(String userName, String procInstId, String pass, String comment) throws Exception {
        LOGGER.debug("进入完成任务方法");
        lockProcessInstance(procInstId);
        Task task = taskService.createTaskQuery().processInstanceId(procInstId).singleResult();
        if (task == null) {
            LOGGER.debug("未找到当前流程实例对应的任务，procInstId={}", procInstId);
            throw new BusinessException("未找到当前流程实例对应的任务,操作失败！");
        }
        String taskId = task.getId();
        LOGGER.debug("taskId: {}", taskId);
//        taskService.setAssignee(taskId, userName);               //设置审批人 TODO
        taskService.setVariable(taskId, "pass", pass);          //设置审批是否通过 流程变量名固定为 "pass"
        procInstMapper.addIsPass(taskId, "true".equals(pass) ? 1 : 2);
        taskService.addComment(taskId, procInstId, comment);      //设置审批意见
        taskService.complete(taskId);                           //完成审批
        LOGGER.debug("结束完成任务方法");
    }

    @Override
    public List findHistory(String procInstId) throws Exception {
        LOGGER.debug("进入查询历史信息方法");
//        List<String> taskIdList = new ArrayList<String>();
        List<HistoryMessage> hiMsgList = new ArrayList<>();
//        List<HistoricTaskInstance> htiList = historyService.createHistoricTaskInstanceQuery().processInstanceId(procInstId)
//                .orderByHistoricTaskInstanceEndTime().asc().list();
        HistoricTaskInstanceQuery historicTaskInstanceQuery = historyService.createHistoricTaskInstanceQuery();
        historicTaskInstanceQuery = historicTaskInstanceQuery.processInstanceId(procInstId);
        historicTaskInstanceQuery = historicTaskInstanceQuery.orderByHistoricTaskInstanceEndTime();
        historicTaskInstanceQuery = historicTaskInstanceQuery.asc();
        List<HistoricTaskInstance> htiList = historicTaskInstanceQuery.list();
        if (htiList != null && htiList.size() > 0) {
            List<String> bpmActionList = Constant.BPM_TYPE;
            // getTaskComments 已返回该任务的全部意见，再按类型追加会重复；同时前端重复提交会产生
            // 同一任务、同一人、同一内容的重复意见，这里统一按“任务+人+内容”去重
            java.util.Set<String> seenCommentIds = new java.util.HashSet<String>();
            for (HistoricTaskInstance historicTaskInstance : htiList) {
                List<Comment> comList = taskService.getTaskComments(historicTaskInstance.getId());
                // 查询审批意见的记录(操作类型保存在该表)
                bpmActionList.forEach(action -> {
                    List<Comment> assignComList = taskService.getTaskComments(historicTaskInstance.getId(), action);
                    if(!CollectionUtils.isEmpty(assignComList)) {
                        comList.addAll(assignComList);
                    }
                });
                for (Comment c : comList) {
                    if (c == null) {
                        continue;
                    }
                    String commentKey = c.getTaskId() + "|" + c.getUserId() + "|"
                            + (c.getFullMessage() == null ? "" : c.getFullMessage().trim());
                    if (!seenCommentIds.add(commentKey)) {
                        continue;
                    }
                    HistoryMessage historyMessage = new HistoryMessage();
                    historyMessage.setTaskId(c.getTaskId());
                    historyMessage.setNodeId(historicTaskInstance.getTaskDefinitionKey());
                    historyMessage.setNodeName(historicTaskInstance.getName());
                    historyMessage.setSubmitUser(c.getUserId());
                    historyMessage.setReceiveDate(Constant.YYYY_MM_DD_HH_MM_SS.format(historicTaskInstance.getCreateTime()));
                    historyMessage.setSubmitDate(Constant.YYYY_MM_DD_HH_MM_SS.format(c.getTime()));
                    historyMessage.setComments(c.getFullMessage());
                    historyMessage.setAction(c.getType());
                    hiMsgList.add(historyMessage);
                }
            }
        }
//        按照审批时间进行排序
        if (hiMsgList.size() > 0) {
            DateComparator dateComparator = new DateComparator();
            Collections.sort(hiMsgList, dateComparator);
        }
        LOGGER.debug("结束查询历史信息方法");
        return hiMsgList;
    }

    @Override
    public String findProcInstByBusKey(String busKey) throws Exception {
        LOGGER.debug("进入根据业务单据号查询流程实例方法");
        ProcessInstance procInstance = runtimeService.createProcessInstanceQuery().processInstanceBusinessKey(busKey).singleResult();
        if (procInstance == null) {
            LOGGER.debug("未查到该业务单据号下的流程实例信息 busKey={}", busKey);
            throw new BusinessException("未查到该业务单据号下的流程实例信息!");
        }
        LOGGER.debug("结束根据业务单据号查询流程实例方法");
        return procInstance.getId();
    }

    @Override
    public List<HistoricActivityInstance> findHiTask(String userName, String sysName) throws Exception {
        LOGGER.debug("进入查询已办任务方法");
//        List<CompTaskMessage> list = modelMapper.findCompTask(userName, sysName);

//        List<CompTaskMessage> listRtns = new ArrayList<CompTaskMessage>();
        List<HistoricActivityInstance> list = historyService.createHistoricActivityInstanceQuery().taskAssignee(userName)
                .finished().orderByHistoricActivityInstanceStartTime().asc().list();
//        if(list != null && list.size() > 0)
//        {
//            for(HistoricActivityInstance hai : list)
//            {
//                CompTaskMessage entity = new CompTaskMessage();
//                entity.setProcName(hai.getActivityName());
////                hai.get
//                listRtns.add(entity);
//            }
//        }
        LOGGER.debug("结束查询已办任务方法");
//        return listRtns;
        return list;
    }

//    @Override
//    public List<HistoricActivityInstance> findHiTask(String userName, String sysName) throws Exception {
//        LOGGER.debug("进入查询已办任务方法");
//        List<HistoricActivityInstance> list = historyService.createHistoricActivityInstanceQuery()..createHistoricActivityInstanceQuery()..taskAssignee(userName)
//                .finished().orderByHistoricActivityInstanceStartTime().asc().list();
//        LOGGER.debug("结束查询已办任务方法");
//        return list;
//    }

    //检查流程状态通用方法
    @Override
    public void checkModelStatById(String modelId, Boolean ifDelete, Boolean ifDeployed) throws Exception {
        LOGGER.debug("进入检查流程状态方法");
        ProcModel procModel = modelMapper.findModelById(modelId);
        if (procModel == null)   //流程不存在
        {
            LOGGER.debug("流程不存在！modelId={}", modelId);
            throw new BusinessException("该流程不存在，操作失败！");
        }
        if (ifDeployed) {
            if (procModel.getDepId() != null)    //流程已部署
            {
                LOGGER.debug("流程已部署！modelId={}", modelId);
                throw new BusinessException("该流程已部署，操作失败！");
            }
        }

        LOGGER.debug("结束检查流程状态方法");
    }

    //检查variables中是否都包含流程中定义中的变量，仅检查顺序流条件变量
    @Override
    public void checkVariables(String procDefId, Map variables) throws Exception {
        LOGGER.debug("进入检查流程变量方法");
        BpmnModel bpmnModel = repositoryService.getBpmnModel(procDefId);
        List<Process> processList = bpmnModel.getProcesses();
        if (processList == null || processList.size() == 0) {
            LOGGER.debug("流程定义信息不存在 procdefId={}", procDefId);
            throw new BusinessException("流程定义信息不存在，操作失败！");
        }
        Process process = processList.get(0);
        Collection<FlowElement> flowElements = process.getFlowElements();
        java.util.Set<String> keywords = new java.util.HashSet<>(java.util.Arrays.asList(
                "true", "false", "null", "and", "or", "not", "eq", "ne", "gt", "lt", "ge", "le", "empty", "div", "mod"));
        for (FlowElement flowElement : flowElements) {
            if (flowElement instanceof SequenceFlow) {
                String condition = ((SequenceFlow) flowElement).getConditionExpression();
                if (StringUtils.isBlank(condition)) {
                    continue;
                }
                // 去掉字符串字面量后提取条件表达式中的变量名（跳过属性访问后半段与 EL 关键字）
                String sanitized = condition.replaceAll("'[^']*'|\"[^\"]*\"", " ");
                Matcher matcher = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*").matcher(sanitized);
                java.util.Set<String> visited = new java.util.HashSet<>();
                while (matcher.find()) {
                    String varName = matcher.group();
                    int start = matcher.start();
                    char prev = start > 0 ? sanitized.charAt(start - 1) : ' ';
                    if (prev == '.') {
                        continue;
                    }
                    String lower = varName.toLowerCase();
                    if (keywords.contains(lower) || !visited.add(varName)) {
                        continue;
                    }
                    if (!"pass".equals(varName) && (variables == null || variables.get(varName) == null)) {
                        LOGGER.debug("流程变量'{}' 不存在！procDefId={} ", varName, procDefId);
                        throw new BusinessException("流程变量'" + varName + "'不存在，操作失败");
                    }
                }
            }
        }        LOGGER.debug("结束检查流程变量方法");

    }

    @Override
    public void checkDupName(String modelName, String systemId) throws Exception {
        LOGGER.debug("开始检查流程名称重复方法");
        int count = modelMapper.findBySysidAndName(modelName, systemId);
        if (count > 0) {
            LOGGER.debug("流程名称重复！modelName={} systemId={}", modelName, systemId);
            throw new BusinessException("流程名称重复，操作失败！");
        }
        LOGGER.debug("结束检查流程名称重复方法");
    }

    @Override
    public void taskAssign(String procInstId, String userId) throws Exception {

        LOGGER.debug("转办任务方法");
        lockProcessInstance(procInstId);
        List<Task> tasks = taskService.createTaskQuery().processInstanceId(procInstId).list();
        if (tasks == null || tasks.isEmpty()) {
            LOGGER.debug("未找到当前流程实例对应的任务，procInstId={}", procInstId);
            throw new BusinessException("未找到当前流程实例对应的任务,操作失败！");
        }
        if (tasks.size() > 1) {
            LOGGER.debug("流程实例存在多个并行任务，需按 taskId 转办，procInstId={}, count={}", procInstId, tasks.size());
            throw new BusinessException("当前流程存在多个并行待办，请指定具体任务进行转办！");
        }
        String taskId = tasks.get(0).getId();
        LOGGER.debug("taskId: {}", taskId);

        taskService.setAssignee(taskId,userId);
        syncAssigned(taskId);

        /**
         * 删除指派人重新指派
         */
//        taskService.deleteCandidateUser(taskId,"原用户ID");
//        taskService.addCandidateUser(taskId,"新用户ID");
////如果要查询转给他人处理的任务，可以同时将OWNER进行设置：
//        taskService.setOwner(taskId, userId);

    }

    @Override
    public void taskAssignByTaskId(String taskId, String userId) throws Exception {
        LOGGER.debug("按任务ID转办任务 taskId={}, userToId={}", taskId, userId);
        Task task = lockTask(taskId);
        taskService.setAssignee(taskId, userId);
        syncAssigned(taskId);
    }

    @Override
    public void assign(String taskId, String userName, JSONObject variables) throws Exception {
        lockTask(taskId);
        Task task = validateTaskUser(taskId, userName, variables);
        /*String isPass = procInstMapper.findIsPassByTaskId(taskId);
        if(StringUtils.isBlank(isPass)) {
            procInstMapper.addIsPass(taskId, 1);
        }*/
        taskService.setAssignee(taskId, String.valueOf(variables.get("nextUser")));
        syncAssigned(taskId);

    }

    @Override
    public String submitTo(String taskId, String userName, String destActDefId, JSONObject variables) throws Exception {
        Task currTask = null;
        String taskUser = userName;
        // 如果是撤回，验证是否符合撤回条件
        String recall = Constant.BPM_TYPE.get(0);
        String reject = Constant.BPM_TYPE.get(5);
        boolean isRecall = variables.containsKey("action") && recall.equalsIgnoreCase(variables.getString("action"));
        // 先锁定流程实例根执行行（当前读），再校验任务/目标节点，避免与提交/退回并发交叉
        String firstTaskId = null;
        if (StringUtils.isNotBlank(taskId)) {
            for (String tid : taskId.split(",")) {
                if (StringUtils.isNotBlank(tid)) {
                    firstTaskId = tid.trim();
                    break;
                }
            }
        }
        if (StringUtils.isBlank(firstTaskId)) {
            if (isRecall) {
                throw new Exception("Recall Failed: Task has been processed.");
            }
            throw new BusinessException("任务ID不能为空");
        }
        String lockedProcInstId = procInstMapper.lockProcessByTaskId(firstTaskId);
        if (lockedProcInstId == null) {
            if (isRecall) {
                throw new Exception("Recall Failed: Task has been processed.");
            }
            throw new BusinessException("任务已处理或不存在，请刷新待办后重试");
        }
        Map<String, List<String>> nextAssignments = parseNextAssignments(variables);
        variables.remove("nextAssignments");
        if(isRecall) {
            // 撤回时，可能存在多个待办任务，taskId以逗号隔开
            List<String> taskIds = Arrays.asList(taskId.split(","));
            for(String tid : taskIds) {
                if(currTask == null && StringUtils.isNotBlank(tid)) {
                    currTask = taskService.createTaskQuery().taskId(tid).singleResult();
                    break;
                }
            }
            if(currTask == null) {
                throw new Exception("Recall Failed: Task has been processed.");
            }
            // 获取当前流程的待办记录
            List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(currTask.getProcessInstanceId()).list();
            if(CollectionUtils.isEmpty(todoTaskList)) {
                throw new Exception("Recall Failed: Task has been processed..");
            }
            for(Task task : todoTaskList) {
                if(!taskIds.contains(task.getId())) {
                    throw new Exception("Recall Failed: Task " + task.getId() + " has been processed...");
                }
            }
            // 删除其他任务
            taskId = currTask.getId();
        } else {
            currTask = taskService.createTaskQuery().taskId(taskId).singleResult();
        }
        if(currTask != null) {
            ProcessInstance instance = runtimeService.createProcessInstanceQuery().processInstanceId(currTask.getProcessInstanceId()).singleResult();
            if (instance == null) {
                throw new BusinessException("任务 " + taskId + "无法处理:流程已结束");
            } else {
                validateTaskUser(currTask.getId(), taskUser, variables);
                // 并行节点退回时处理逻辑，结束其他任务
                List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(currTask.getProcessInstanceId()).list();
                Map<String, Object> procVar = instance.getProcessVariables();
                BpmnModel bpmnModel = repositoryService.getBpmnModel(currTask.getProcessDefinitionId());
                if (bpmnModel == null) {
                    throw new BusinessException("任务 " + taskId + "无法处理:流程定义未找到 " + currTask.getProcessDefinitionId());
                }
                if (StringUtils.isBlank(destActDefId)) {
                    throw new BusinessException("未指定目标节点，无法跳转提交");
                }
                FlowElement destElement = bpmnModel.getFlowElement(destActDefId);
                if (destElement == null) {
                    throw new BusinessException("目标节点不存在：" + destActDefId);
                }
                String clusterLockKey = "process-definition:" + currTask.getProcessDefinitionId();
                String clusterLockOwner = clusterLockService == null ? null
                        : clusterLockService.lockBlocking(clusterLockKey, 5000L);
                if (clusterLockService != null && clusterLockOwner == null) {
                    throw new BusinessException("流程定义正在被其他节点处理，请稍后重试");
                }
                if (clusterLockService == null) {
                    LOCAL_FALLBACK_LOCK.lock();
                }
                try {
                    // 完成任务前写入多实例集合变量并记录提交前活动任务
                    prepareNextAssignments(currTask.getId(), instance.getProcessInstanceId(), bpmnModel, nextAssignments);
                    Set<String> beforeTaskIds = activeTaskIds(instance.getProcessInstanceId());
                    // Flowable 7 原生任意节点跳转
                    runtimeService.createChangeActivityStateBuilder()
                            .processInstanceId(instance.getProcessInstanceId())
                            .processVariables(procVar)
                            .moveActivityIdTo(currTask.getTaskDefinitionKey(), destActDefId)
                            .changeState();
                    // 并行节点退回时，完成其他未完成的任务
                    if (variables.containsKey("action") && reject.equalsIgnoreCase(variables.getString("action"))) {
                        List<Task> newTodoTaskList = taskService.createTaskQuery().processInstanceId(currTask.getProcessInstanceId()).list();
                        if (!CollectionUtils.isEmpty(newTodoTaskList)) {
                            for (Task task : todoTaskList) {
                                Task otask = newTodoTaskList.stream().filter(ntask -> ntask.getId().equals(task.getId())).findFirst().orElse(null);
                                if (otask != null) {
                                    taskService.complete(otask.getId());
                                }
                            }
                        }
                    }
                    // 仅对本次提交新生成的任务分配处理人（含多实例/并行分支），避免跨分支交叉分配
                    applyNextAssignmentsAfterComplete(instance.getProcessInstanceId(), bpmnModel,
                            beforeTaskIds, nextAssignments, variables);
                } finally {
                    if (clusterLockService == null) {
                        LOCAL_FALLBACK_LOCK.unlock();
                    } else {
                        clusterLockService.unlock(clusterLockKey, clusterLockOwner);
                    }
                }
            }

            return instance.getProcessInstanceId();
        }
        return null;
    }

    @Override
    public void taskConsult(String procInstId, String userId) throws Exception {
        LOGGER.debug("委派任务方法");
        lockProcessInstance(procInstId);
        Task task = taskService.createTaskQuery().processInstanceId(procInstId).singleResult();
        if (task == null) {
            LOGGER.debug("未找到当前流程实例对应的任务，procInstId={}", procInstId);
            throw new BusinessException("未找到当前流程实例对应的任务,操作失败！");
        }
        String taskId = task.getId();
        LOGGER.debug("taskId: {}", taskId);
        taskService.delegateTask(taskId, userId);
    }

    @Override
    public void taskConsultResolve(String procInstId, String comment) throws Exception {
        LOGGER.debug("委派任务完成方法");
        lockProcessInstance(procInstId);
        Task task = taskService.createTaskQuery().processInstanceId(procInstId).singleResult();
        if (task == null) {
            LOGGER.debug("未找到当前流程实例对应的任务，procInstId={}", procInstId);
            throw new BusinessException("未找到当前流程实例对应的任务,操作失败！");
        }
        String taskId = task.getId();
        LOGGER.debug("taskId: {}", taskId);
//        taskService.setVariable(taskId, "pass", pass);          //设置审批是否通过 流程变量名固定为 "pass"
        taskService.addComment(taskId, procInstId, comment);      //设置审批意见
        taskService.resolveTask(taskId);
    }

    @Override
    public void consult(String taskId, String userName, JSONObject variables) throws Exception {
        LOGGER.info("委派任务方法 {}", taskId);
        lockTask(taskId);
        Task task = validateTaskUser(taskId, userName, variables);
        taskService.delegateTask(taskId, variables.getString("nextUser"));

    }

    @Override
    public void consultResolve(String taskId, String userName, JSONObject variables) throws Exception {
        LOGGER.info("完成委派任务方法 {}", taskId);
        lockTask(taskId);
        Task task = validateTaskUser(taskId, userName, variables);
        Object comment = variables == null ? null : variables.get("comment");
        if (comment != null && StringUtils.isNotBlank(String.valueOf(comment))) {
            taskService.addComment(taskId, task.getProcessInstanceId(), String.valueOf(comment));
        }
        taskService.resolveTask(taskId);

    }

    @Override
    public void stopProcess(String taskId, String userName, JSONObject variables) throws Exception {
        LOGGER.info("终止流程方法 {}", taskId);
        lockTask(taskId);
        Task task = validateTaskUser(taskId, userName, variables);
        Object comment = variables.get("comment");
        if(comment == null) {
            comment = "Action:Deleted";
        }
        runtimeService.deleteProcessInstance(task.getProcessInstanceId(), String.valueOf(comment));
        cancelTimeoutsOfInstance(task.getProcessInstanceId());
    }

    /**
     * 终止流程时级联关闭该实例下仍为 ACTIVE 的超时登记。
     *
     * <p>引擎删除实例只会派发 TASK_DELETED，超时监听只处理 TASK_COMPLETED，
     * 若不显式关闭，扫描器仍会对已终止实例的任务发送提醒或执行自动跳过。</p>
     */
    private void cancelTimeoutsOfInstance(String procInstId) {
        if (jdbcTemplate == null || procInstId == null || procInstId.trim().isEmpty()) {
            return;
        }
        try {
            int rows = jdbcTemplate.update(
                    "UPDATE bpm_task_timeout SET status = 'CANCELLED', updated_at = NOW() "
                            + "WHERE proc_inst_id = ? AND status = 'ACTIVE'", procInstId);
            if (rows > 0) {
                LOGGER.info("流程终止，级联关闭超时登记 {} 条，procInstId={}", rows, procInstId);
            }
        } catch (Exception e) {
            LOGGER.warn("流程终止时关闭超时登记失败（已忽略）：procInstId={}，err={}", procInstId, e.getMessage());
        }
    }

    /**
     * 查询某用户的代理人列表（走待办代理配置，未启用或调用失败时返回空列表）。
     */
    private List<String> lookupAgents(String userName, String taskId) {
        List<String> agents = new ArrayList<>();
        if (agentConfigService == null || userName == null || userName.trim().isEmpty()) {
            return agents;
        }
        try {
            Map<String, Object> result = agentConfigService.queryAgents(null, null, taskId, userName);
            Object raw = result == null ? null : result.get("agents");
            if (raw instanceof List) {
                for (Object item : (List<?>) raw) {
                    if (item == null) {
                        continue;
                    }
                    String value = String.valueOf(item).trim();
                    if (!value.isEmpty() && !value.equals(userName)) {
                        agents.add(value);
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("待办代理查询失败（按无代理处理）：user={}，err={}", userName, e.getMessage());
        }
        return agents;
    }

    public String findProcessDefIdByKey(String key) {
        return procInstMapper.findProcessDefIdByKey(key);
    }

    /**
     * 任务处理权限验证
     */
    private Task validateTaskUser(String taskId, String userName, JSONObject vars) throws BusinessException {
        // 获取代理人数据（原 OAClient 遗留接口已下线，改走“系统设置 → 待办代理”配置）
        List<String> agentList = lookupAgents(userName, taskId);

        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if(task == null) {
            LOGGER.error("当前流程实例任务 {}不存在", taskId);
            throw new BusinessException("Not Found Task " + taskId);
        } else if(!userName.equals(task.getAssignee())) {
            if(!agentList.contains(task.getAssignee())) {
                String recall = Constant.BPM_TYPE.get(0); // 撤回不验证当前任务权限
                if(!vars.containsKey("action") || !recall.equalsIgnoreCase(vars.getString("action"))) {
                    LOGGER.error("用户 {}没有处理任务 {}的权限 {}", userName, taskId, task.getAssignee());
                    throw new BusinessException("No permission to process task " + taskId);
                }
            }
        }
        if(agentList.contains(task.getAssignee())) {
            userName = userName + "," + task.getAssignee();
        }
        // 验证通过，添加审批意见
        addApprovalComment(taskId, task.getProcessInstanceId(), userName, vars);
        return task;
    }

    private void addApprovalComment(String taskId, String procInstId, String userName, JSONObject variables) {
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        Authentication.setAuthenticatedUserId(userName);
        Object comment = variables.get("comment");
        if(comment != null) {
            taskService.addComment(taskId, procInstId, variables.getString("action"), String.valueOf(comment));
        } else {
            taskService.addComment(taskId, procInstId, variables.getString("action"), "");
        }
        variables.put("submitUser", userName);
        // 如果 nextUserList有值，则清空 nextUser的值，避免重复
        /*if(variables.containsKey("nextUser") && variables.getString("nextUser").contains(",")) { // 说明是多参与者，使用 nextUserList参数
            variables.put("nextUser", "");
        }*/
        /*if(variables.containsKey("comment")) {
            variables.remove("comment");
        }
        if(variables.containsKey("action")) {
            variables.remove("action");
        }*/
        taskService.setVariables(taskId, variables);
        taskService.setAssignee(taskId, userName);
    }
}







