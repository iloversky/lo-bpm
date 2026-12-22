package com.cxt.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Iterator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.annotation.Resource;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;

import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.support.WebApplicationContextUtils;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.entity.HistoryMessage;
import com.cxt.entity.ProcInstance;
import com.cxt.service.INotifyService;
import com.cxt.service.NotifierService;
import com.cxt.service.ProcInstService;
import com.cxt.service.ProcService;
import com.cxt.util.Constant;
import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;
import com.cxt.vo.TaskVo;

@Component
public class NotifyClient {

    protected static final Logger LOGGER = LoggerFactory.getLogger(NotifyClient.class);

    final static ExecutorService THREAD_POOL = Executors.newFixedThreadPool(5);

    final static Pattern EXP_PATTERN = Pattern.compile("\\$\\{([^}]*)\\}"); // 解析条件表达式

    @Resource
    private ProcService procService;

    @Resource
    private ProcInstService procInstService;

    @Resource
    private TaskService taskService;

    @Resource
    private RuntimeService runtimeService;

    @Autowired
    private NotifierService notifierService;

    @Autowired
    private INotifyService notifyService;
    
    @Autowired
    private EkpToDoClient ekpToDoClient;

    /**
     * 判断流程是否需要发送通知
     * @param task 当前正在处理的任务
     * @param variables 流程业务参数
     */
    public void send(Task task, JSONObject variables) {
        ServletRequestAttributes requestAttributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        WebApplicationContext context = WebApplicationContextUtils.getWebApplicationContext(requestAttributes.getRequest().getServletContext());
        
        THREAD_POOL.execute(() -> {
            LOGGER.info("开始执行发送通知 {}, 参数 {}", task.getProcessInstanceId(), variables);
            try {
                String procInstId = task.getProcessInstanceId();
                List<ActCuNotifierProc> actCuNotifierProcList = notifierService.findActCuNotifierProcByProcInstId(procInstId);
                if(!CollectionUtils.isEmpty(actCuNotifierProcList)) {
                    for(ActCuNotifierProc notifierProc : actCuNotifierProcList) {
                        boolean isvalid = false;
                        List<NotifierUser> notifyUsers = null;
                        generateDefaultVariables(task, variables);
                        // 流程结束时通知
                        if(Constant.NotifyType.END.name().equalsIgnoreCase(notifierProc.getNotifyType())) {
                            isvalid = validateEnd(task, notifierProc, variables);
                            // 待办通知
                        } else if(Constant.NotifyType.TODO.name().equalsIgnoreCase(notifierProc.getNotifyType())) {
                            notifyUsers = findTodoUser(task);
                            // 条件通知
                        } else if(Constant.NotifyType.CUSTOM.name().equalsIgnoreCase(notifierProc.getNotifyType())) {
                            isvalid = validateCondition(task, notifierProc, variables);
                        } else { // 其他类型不处理，比如超时通知
                        	 // 发送统一待办
                        	if(Constant.NotifyType.UNITE_TODO.name().equalsIgnoreCase(notifierProc.getNotifyType())) {
                        		isvalid = validateCondition(task, notifierProc, variables);
                        		LOGGER.info("发送统一待办 {}", isvalid);
                        		if(isvalid) {
                        			ekpToDoClient.send(notifierProc, task, variables);
                        		}
                            } 
                            continue;
                        }
                        if(isvalid) {
                            notifyUsers = findNotifierUsers(task, notifierProc, variables);
                        }
                        LOGGER.info("通知条件结果 {}, 执行通知配置信息 {}", isvalid, JSONObject.toJSONString(notifierProc));
                        send(notifyUsers, notifierProc, task, context, variables);
                    }
                } else {
                    LOGGER.info("流程实例ID {}, 流程定义ID {}没有配置通知", procInstId, task.getProcessDefinitionId());
                }

                LOGGER.info("结束执行发送通知 {}, 参数 {}", task.getProcessInstanceId(), variables);
            } catch (Exception e) {
            	LOGGER.error("异常执行发送通知 {}, 参数 {}, 异常 {}", task.getProcessInstanceId(), variables, e.getMessage());
                e.printStackTrace();
            }
        });
    }

    /**
     * 判断超时通知
     */
    public String sendTimeout() {
        StringBuilder message = new StringBuilder();
        List<ActCuNotifierProc> actCuNotifierProcList = notifierService.findActCuNotifierProc(Constant.NotifyType.TIMEOUT.name());
        if(!CollectionUtils.isEmpty(actCuNotifierProcList)) {
            ServletRequestAttributes requestAttributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            WebApplicationContext context = WebApplicationContextUtils.getWebApplicationContext(requestAttributes.getRequest().getServletContext());

            for(ActCuNotifierProc notifierProc : actCuNotifierProcList) {
                String procDefId = notifierProc.getProcDefId();
                List<TaskVo> taskList = notifierService.findTodoForTimeout(procDefId, notifierProc.getTimeout());
                if(!CollectionUtils.isEmpty(taskList)) {
                    for(TaskVo taskVo : taskList) {
                        // 获取流程参数
                        String procInstId = taskVo.getProcessInstanceId();
                        LOGGER.info("超时提醒，流程实例ID {}", procInstId);
                        NotifierUser notifierUser = notifierService.findNotifierUser(taskVo.getAssignee());
                        List<NotifierUser> notifierUsers = new ArrayList<>();
                        notifierUsers.add(notifierUser);
                        send(notifierUsers, notifierProc, toTaskAdapter(taskVo), context, null);
                    }
                } else {
                    message.append("Process ").append(procDefId).append(" has no timeout data; ");
                }
            }
        } else {
            message.append("No Proc TODO Config Data");
        }

        return message.toString();
    }

    /**
     * 发送通知
     * @param notifierUsers 要发送通知的清单
     * @param notifierProc
     * @param task
     * @param context
     */
    /**
     * Q-17：TaskVo 仅作为存量超时通知 DTO（不再实现 Flowable Task 接口），
     * 通过动态代理适配为 Task，供复用原有通知通道。
     */
    private Task toTaskAdapter(final TaskVo vo) {
        return (Task) java.lang.reflect.Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class},
                (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) {
                        return "TaskVoAdapter(" + vo.getId() + ")";
                    }
                    try {
                        java.lang.reflect.Method target = TaskVo.class.getMethod(method.getName(), method.getParameterTypes());
                        return target.invoke(vo, args);
                    } catch (NoSuchMethodException e) {
                        Class<?> rt = method.getReturnType();
                        if (rt == boolean.class) return false;
                        if (rt == int.class) return 0;
                        if (List.class.isAssignableFrom(rt)) return new ArrayList<>();
                        if (Map.class.isAssignableFrom(rt)) return new HashMap<>();
                        return null;
                    }
                });
    }
    private void send(List<NotifierUser> notifierUsers, ActCuNotifierProc notifierProc, Task task, WebApplicationContext context, JSONObject variables) {
        if(CollectionUtils.isEmpty(notifierUsers)) {
            LOGGER.info("通知对象为空，通知类型 {}, 对象类型 {}, 流程定义ID {}, 流程实例ID {}", notifierProc.getNotifyType()
                    , notifierProc.getNotifyObject(), notifierProc.getProcDefId(), task.getProcessInstanceId());
            return;
        }
        INotifyService cfgNotifyService = null;
        if(StringUtils.isNotBlank(notifierProc.getNotifyBean())) {
            cfgNotifyService = (INotifyService) context.getBean(notifierProc.getNotifyBean());
        }
        for(NotifierUser notifierUser : notifierUsers) {
            if(cfgNotifyService != null) {
                cfgNotifyService.send(notifierUser, notifierProc, task, variables);
            } else {
                notifyService.send(notifierUser, notifierProc, task, variables);
            }
        }
    }

    /**
     * 获取待办信息
     */
    private List<NotifierUser> findTodoUser(Task task) throws Exception {
        // 获取流程待办信息
        List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(task.getProcessInstanceId()).list();
        if(!CollectionUtils.isEmpty(todoTaskList)) {
            List<String> usernames = new ArrayList<>();
            for(Task todo : todoTaskList) {
                // 需要考虑一下多个参与者的情况，如果多人会签或并行时，一人处理，其他人会多次收到待办提醒
                int count = notifierService.findActCuNotifierHistoryByTaskId(todo.getId(), todo.getAssignee());
                if(count == 0) {
                    usernames.add(todo.getAssignee());
                }
            }
            return notifierService.findNotifierUsers(usernames);
        }
        return null;
    }

    /**
     * 验证流程结束
     */
    private boolean validateEnd(Task task, ActCuNotifierProc notifierProc, JSONObject variables) throws Exception {
//        ProcessInstance instance = runtimeService.createProcessInstanceQuery().processInstanceId(task.getProcessInstanceId()).singleResult();
//        // 获取流程信息，是否已结束
//        if(instance == null) {
    	List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(task.getProcessInstanceId()).list();
        if(CollectionUtils.isEmpty(todoTaskList)) {
            // 验证配置的条件是否满足
            return validateCondition(task, notifierProc, variables);
        }
        return false;
    }

    /**
     * 判断条件是否满足
     */
    private boolean validateCondition(Task task, ActCuNotifierProc notifierProc, JSONObject variables) throws Exception {
        // 判断是否满足条件, 获取流程实例参数
        Map<String, Object> procVar = task.getProcessVariables();
        if(procVar != null) {
            Set<String> keySet = procVar.keySet();
            Iterator<String> keys = keySet.iterator();
            while(keys.hasNext()) {
                String key = keys.next();
                if(!variables.containsKey(key)) {
                    variables.put(key, procVar.get(key));
                }
            }
        }
        // 验证配置的条件是否满足
        return executeExpression(notifierProc.getNotifyExpression(), variables);
    }

    /**
     * 查找要通知的用户信息
     */
    private List<NotifierUser> findNotifierUsers(Task task, ActCuNotifierProc notifierProc, JSONObject variables) throws Exception {
        List<NotifierUser> notifyUsers = null;
        // 自定义清单
        if(Constant.NotifyObject.CUSTOM.name().equalsIgnoreCase(notifierProc.getNotifyObject())) {
        	// 业务传递哟通知对象-用户
            if(variables.containsKey(Constant.NOTIFY_USERS)) {
                String notifyUserStr = variables.getString(Constant.NOTIFY_USERS);
                if(StringUtils.isNotBlank(notifyUserStr)) {
                    notifyUsers = notifierService.findNotifierUsers(Arrays.asList(notifyUserStr.split(",")));
                }
            }
            // 所有审批人
        } else if(Constant.NotifyObject.APPROVED.name().equalsIgnoreCase(notifierProc.getNotifyObject())) {
            List<HistoryMessage> historyList = procService.findHistory(task.getProcessInstanceId());
            List<String> usernames = new ArrayList<>();
            for(HistoryMessage history : historyList) {
                if(!usernames.contains(history.getSubmitUser())) {
                    usernames.add(history.getSubmitUser());
                }
                notifyUsers = notifierService.findNotifierUsers(usernames);
            }
            // 申请人
        } else if(Constant.NotifyObject.APPLIER.name().equalsIgnoreCase(notifierProc.getNotifyObject())) {
            ProcInstance procInst = procInstService.findProcInstById(task.getProcessInstanceId());
            notifyUsers = new ArrayList<>();
            notifyUsers.add(notifierService.findNotifierUser(procInst.getStartUser()));
        }
        
        if(notifyUsers == null) {
            notifyUsers = new ArrayList<>();
        }
        
        // 自定义通知对象-用户
        String users = notifierProc.getUsers();
        if(StringUtils.isNotBlank(users)) {
        	notifyUsers.addAll(notifierService.findNotifierUsers(Arrays.asList(users.split(","))));
        }
        
        // 自定义通知对象-角色
        String roles = notifierProc.getRoles();
        if(StringUtils.isNotBlank(roles)) {
        	// 角色用户列表
        	notifyUsers.addAll(notifierService.findNotifierRoleUsers(Arrays.asList(roles.split(","))));
        }
        
        return notifyUsers;
    }

    // 执行条件表达式脚本
    private boolean executeExpression(String expression, JSONObject variables) {
        if(StringUtils.isBlank(expression)) { // 没有表达式则直接通过
            return true;
        }
        boolean result = false;

        Matcher matcher = EXP_PATTERN.matcher(expression);
        while(matcher.find()) {
            String keyFull = matcher.group();
            String key = matcher.group(1);
            if(variables.containsKey(key)) {
                expression = expression.replace(keyFull, "'" + variables.get(key) + "'");
            } else { // 没有找到变量，则设置一个不可能相等的值，使表达式结果为 false
                expression = expression.replace(keyFull, "'lo-999999'");
            }
        }
        ScriptEngine scriptEngine = new ScriptEngineManager().getEngineByName("JavaScript");
        try {
            result = (Boolean) scriptEngine.eval(expression);
        } catch(Exception e) {
            e.printStackTrace();
        }
        LOGGER.info("通知表达式 {}, 计算结果 {}", expression, result);
        return result;
    }

    private void generateDefaultVariables(Task task, JSONObject variables) {
        try {
        	if(variables == null) {
                variables = new JSONObject();
            }

            ProcessInstance instance = runtimeService.createProcessInstanceQuery().processInstanceId(task.getProcessInstanceId()).singleResult();
            if(instance != null) {
                Map<String, Object> procVar = instance.getProcessVariables();
                if(procVar != null) {
                    Set<String> keySet = procVar.keySet();
                    Iterator<String> keys = keySet.iterator();
                    while(keys.hasNext()) {
                        String key = keys.next();
                        if(!variables.containsKey(key)) {
                            variables.put(key, procVar.get(key));
                        }
                    }
                }
            }
            
            ProcInstance procInst = procInstService.findProcInstById(task.getProcessInstanceId());
            variables.put("currentNodeId", task.getTaskDefinitionKey());
            variables.put("busKey", procInst.getBusKey());
            variables.put("startUser", procInst.getStartUser());
            variables.put("startTime", procInst.getStartTime());
            variables.put("currUser", procInst.getCurrUser());
            variables.put("currNode", procInst.getCurNode());
            variables.put("currentDate", Constant.YYYY_MM_DD.format(new Date()));
        } catch (Exception e) {
            e.printStackTrace();
            LOGGER.error("获取流程实例 {}信息异常", task.getProcessInstanceId());
        }
    }
}
