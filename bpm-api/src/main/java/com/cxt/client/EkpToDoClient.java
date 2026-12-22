package com.cxt.client;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.annotation.Resource;

import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.service.ActCuNotifierHistoryService;
import com.cxt.util.Constant;
import com.cxt.util.ConstantUtil;
import com.cxt.vo.ActCuNotifierHistory;
import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.EkpToDoOrg;
import com.cxt.vo.EkpToDoParam;

@Component
public class EkpToDoClient {
	
	protected static final Logger LOGGER = LoggerFactory.getLogger(EkpToDoClient.class);
	
	@Value("${ekp.appName}")
    private String appName;
    
    @Value("${ekp.todo.username}")
    private String USER_NAME;
    
    @Value("${ekp.todo.password}")
    private String PASS_WORD;
    
    @Value("${ekp.todo.sendTodoUrl}")
    private String URL_SEND_TODO;
    
    @Value("${ekp.todo.todoDoneUrl}")
    private String URL_TODO_DONE;

    private RestTemplate restTemplate = getRestTemplate();
    private int connTimeout = 100000;
    private int readTimeout = 100000;
    
    @Autowired
    private ActCuNotifierHistoryService actCuNotifierHistoryService;
    
    @Resource
    private TaskService taskService;

    /**
     * 返回状态
     * 0:表示未操作
     * 1:表示操作失败
     * 2:表示操作成功
     * 不允许为空
     */
    public void send(ActCuNotifierProc notifierProc, Task task, JSONObject variables) {
    	JSONObject response = new JSONObject();
    	
    	notifierProc.setNotifyTemplate(ConstantUtil.replacePlaceholder(notifierProc.getNotifyTemplate(), variables));
    	EkpToDoParam param = JSONObject.parseObject(notifierProc.getNotifyTemplate()).toJavaObject(EkpToDoParam.class);
    	param.setAppName(appName);
    	param.setSubject(ConstantUtil.replacePlaceholder(notifierProc.getNotifyTitle(), variables));
    	
    	EkpToDoOrg ekpToDoOrg = new EkpToDoOrg();
		param.setCreateTime(Constant.YYYY_MM_DD_HH_MM_SS.format(new Date()));
		param.setType(Constant.TYPE_2);
    	ekpToDoOrg.setPersonNo(task.getAssignee());
		param.setTargets(ekpToDoOrg);
    	
		ekpToDoOrg.setPersonNo(task.getAssignee());
		param.setTargets(ekpToDoOrg);
    	JSONObject done = setTodoDone(param);
    	response.put("done", done);
    	LOGGER.info("统一待办-done {}", done);
    	
    	List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(task.getProcessInstanceId()).list();
		// 当前没有处理人，不需要发送待办通知
    	if(todoTaskList != null && !todoTaskList.isEmpty()) {
    		param.setType(Constant.TYPE_1);
    		for(Task todoTask : todoTaskList) {
    			String currUser = todoTask.getAssignee();
    			// 需要排除已经发送过的记录
    			ActCuNotifierHistory historyQuery = new ActCuNotifierHistory();
    			historyQuery.setNotifyType(Constant.NotifyType.UNITE_TODO.name());
    			historyQuery.setUsername(currUser);
    			historyQuery.setTaskId(todoTask.getId());
    			int count = actCuNotifierHistoryService.findActCuNotifierHistoryCount(historyQuery);
    			if(count >= 1) {
    				LOGGER.info("统一待办-任务{}, 用户 {}, 已经发送过，无需重复发送", todoTask.getId(), currUser);
    				continue;
    			}
    			ekpToDoOrg.setPersonNo(currUser);
    			param.setTargets(ekpToDoOrg);
    			JSONObject todo = sendTodo(param);
            	response.put("todo", todo);
            	LOGGER.info("统一待办-todo {}", JSONObject.toJSONString(param));
            	LOGGER.info("统一待办-todo response {}", todo);
            	
            	// 保存发送记录
            	ActCuNotifierHistory history = new ActCuNotifierHistory();
                history.setId(UUID.randomUUID().toString());
                history.setNodeId(task.getTaskDefinitionKey());
                history.setContent(notifierProc.getNotifyTemplate());
                history.setNodeName(ConstantUtil.replaceNull(task.getName()));
                history.setNotifyBean(ConstantUtil.replaceNull(notifierProc.getNotifyBean()));
                history.setNotifyMethod("API");
                history.setNotifyTitle(ConstantUtil.replaceNull(notifierProc.getNotifyTitle()));
                history.setNotifyType(notifierProc.getNotifyType());
                history.setUsername(currUser);
                history.setNotifyUser(currUser);
                history.setProcDefId(notifierProc.getProcDefId());
                history.setProcDefName(notifierProc.getProcDefName());
                history.setProcInstId(task.getProcessInstanceId());
                history.setNotifyExpression(ConstantUtil.replaceNull(notifierProc.getNotifyExpression()));
                history.setVariables(JSONObject.toJSONString(variables));
                history.setTaskId(task.getId());
                history.setResposne(response.toString());
                actCuNotifierHistoryService.saveActCuNotifierHistory(history);
    		}
    	}
    }
    
    /**
     * EKP系统发送代办接口
     * @param param
     * @return
     */
    private JSONObject sendTodo(EkpToDoParam param) {
    	JSONObject result = new JSONObject();
        try {
            HttpHeaders headers = httpHeaderStructure();
            //  构建EKP发送代办接口的request body
            Map<String, Object> reqParams = new HashMap<>();
            reqParams.put("appName", param.getAppName());
            reqParams.put("modelName", param.getModelName());
            reqParams.put("modelId", param.getModelId());
            reqParams.put("subject", param.getSubject());
            reqParams.put("link", param.getLink());
            reqParams.put("mobileLink", param.getMobileLink());
            reqParams.put("padLink", param.getPadLink());
            reqParams.put("type", param.getType());
            reqParams.put("targets", JSONObject.toJSONString(param.getTargets()));
            reqParams.put("createTime", param.getCreateTime());
            //将请求头部和参数合成一个请求
            HttpEntity<Map<String, Object>> requestEntity = new HttpEntity(reqParams, headers);
            LOGGER.info("接口{} 请求参数{}", URL_SEND_TODO, requestEntity);
            ResponseEntity<String> response = restTemplate.exchange(URL_SEND_TODO, HttpMethod.POST, requestEntity, String.class);
            String resBody = response.getBody();
            LOGGER.info("接口{} 响应结果{}", HttpMethod.POST, resBody);
            result = JSONObject.parseObject(resBody);
        } catch(Exception e) {
            e.printStackTrace();
            result.put("returnState", "9999");
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * EKP系统设为已办接口
     * @param param
     * @return
     */
    private JSONObject setTodoDone(EkpToDoParam param) {
    	JSONObject result = new JSONObject();
        try {
            HttpHeaders headers = httpHeaderStructure();
            //  构建EKP发送代办接口的request body
            Map<String, Object> reqParams = new HashMap<>();
            reqParams.put("appName", param.getAppName());
            reqParams.put("modelName", param.getModelName());
            reqParams.put("modelId", param.getModelId());
            reqParams.put("optType", param.getType());
            reqParams.put("targets", JSONObject.toJSONString(param.getTargets()));
            //将请求头部和参数合成一个请求
            HttpEntity<Map<String, Object>> requestEntity = new HttpEntity<>(reqParams, headers);
            LOGGER.info("接口{} 请求参数{}", URL_TODO_DONE, requestEntity);
            ResponseEntity<String> response = restTemplate.exchange(URL_TODO_DONE, HttpMethod.POST, requestEntity, String.class);
            String resBody = response.getBody();
            LOGGER.info("接口{} 响应结果{}", HttpMethod.POST, resBody);
            result = JSONObject.parseObject(resBody);
        } catch(Exception e) {
            e.printStackTrace();
            result.put("returnState", "9999");
            result.put("message", e.getMessage());
        }
        return result;
    }

    private HttpHeaders httpHeaderStructure() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
//        headers.set("authorization",
//                "Basic " + Base64.getEncoder().encodeToString((USER_NAME + ":" + PASS_WORD).getBytes(Charset.forName("UTF-8"))));
        return headers;
    }

    private RestTemplate getRestTemplate() {
        // 创建一个 httpCilent 简单工厂
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        // 设置连接超时
        factory.setConnectTimeout(connTimeout);
        // 设置读取超时
        factory.setReadTimeout(readTimeout);

        return new RestTemplate(factory);
    }
}
