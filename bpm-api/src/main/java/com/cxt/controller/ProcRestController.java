package com.cxt.controller;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.annotation.Resource;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;

import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.ExclusiveGateway;
import org.flowable.bpmn.model.FlowNode;
import org.flowable.bpmn.model.FormProperty;
import org.flowable.bpmn.model.InclusiveGateway;
import org.flowable.bpmn.model.MultiInstanceLoopCharacteristics;
import org.flowable.bpmn.model.ParallelGateway;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.common.engine.api.variable.VariableContainer;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.task.api.Task;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.client.NotifyClient;
import com.cxt.client.OAClient;
import com.cxt.identity.IdentityRouter;
import com.cxt.identity.ParticipantResolver;
import com.cxt.entity.HistoryMessage;
import com.cxt.entity.ProcInstance;
import com.cxt.service.ProcInstService;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import com.cxt.util.Constant;
import com.cxt.vo.ApprovedVo;
import com.cxt.vo.OAApiVo;
import com.cxt.vo.ParticipantVo;

/**
 * Created by 1 on 2019/10/10. 流程服务接口控制器类
 */

@Controller
@RequestMapping("/restOperate")
public class ProcRestController {
	protected static final Logger LOGGER = LoggerFactory.getLogger(ProcRestController.class);

	private final static String STATE_S = "S"; // 成功
	private final static String STATE_F = "F"; // 失败
	private final static String ACT_START = "Start"; // 开始节点
	private final static String ACT_END = "End"; // 结束节点

	private final static int MAX_RECURSION = 3; // 递归最大次数，即流程中节点后的网关连接的配置个数

	@Resource
	private ProcService procService;

	@Resource
	private ProcInstService procInstService;

	@Autowired
	private RepositoryService repositoryService;

	@Autowired
	private TaskService taskService;

	@Autowired
	private RuntimeService runtimeService;

	@Autowired
	private HistoryService historyService;

	@Autowired
	private SpringProcessEngineConfiguration processEngineConfiguration;

	@Autowired
	private IdentityRouter identityRouter;

	@Autowired
	private ParticipantResolver participantResolver;

	@Autowired
	private OAClient oaClient;

	@Autowired
	private NotifyClient notifyClient;

	// 开启流程并提交返回流程实例id

	/**
	 * 流程启动或提交(第一步环节)
	 * 
	 * @param procDefId 流程定义 ID
	 * @param instId    流程实例 ID
	 * @param busKey    业务单据号
	 * @param userName  启动人
	 * @param variables 业务参数
	 * @return
	 */
	@RequestMapping(value = "/startProc", method = RequestMethod.GET)
	@ResponseBody
	public Map<String, Object> startProc(String procDefId, String instId, String busKey, String userName,
			String destActDefId, String variables) {
		LOGGER.debug("开启流程，流程定义id：{}，发起人：{}", procDefId, userName);
		Map<String, Object> resMap = new HashMap<String, Object>();
		Map<String, Object> var = new HashMap<>();
		if (variables != null) {
			var = JSONObject.parseObject(variables);
		}

		JSONObject data = new JSONObject();
		try {
			Task task = null;
//            procService.checkVariables(procDefId, variables);        //检查流程所需变量是否都存在,仅检查顺序流条件变量
			if (instId != null) // 实例id不为空则再次提交已有实例
			{
				LOGGER.debug("再次提交流程开始，流程实例id：{}", instId);
				if (var.get("skip") != null && !"".equals(String.valueOf(var.get("skip"))) && StringUtils.isNotBlank(destActDefId)) {
					task = taskService.createTaskQuery().processInstanceId(instId).singleResult();
					procService.submitTo(task.getId(), userName, destActDefId, JSONObject.parseObject(variables));
				} else {
					procService.submit(instId, userName, var);
				}
				LOGGER.debug("再次提交流程成功，流程实例id：{}", instId);
			} else // 否则开启新实例
			{
				instId = procService.startProc(procDefId, busKey, userName, destActDefId, var);
				LOGGER.debug("开启流程成功，流程实例id：{}", instId);
			}
			resMap.put("state", STATE_S); // 开启成功
			ProcInstance procInst = procInstService.findProcInstById(instId);
			resMap.put("data", procInst);
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("开启流程失败：{}", e.getMessage());
			resMap.put("state", STATE_F); // 流程开启失败
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * @param userName  提交人
	 * @param taskId    任务 ID
	 * @param actDefId  活动节点定义 ID
	 * @param variables 业务参数JSON字符串：comment=审批建议, nextUser=目标处理人等
	 * @return
	 */
	@RequestMapping(value = "/submit")
	@ResponseBody
	public Map<String, Object> submit(String userName, String taskId, String actDefId, String destActDefId,
			String variables) {
		LOGGER.info("提交流程，任务id {}，活动节点 {}, 处理人 {}, 业务参数 {}", taskId, actDefId, userName, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			Map<String, Object> var = JSONObject.parseObject(variables);
			String procInstId = null;
			// skip 为显式跳转标记（"1"/true），且必须给出目标节点才走 submitTo；
			// 原判断误用 String.valueOf(skip != null) 恒为 "true"，导致 skip 为空串时也进 submitTo，
			// destActDefId 为空时触发 findActivity(null) 返回 null，进而 setDestination 报 destination is null。
			String skipFlag = var == null || var.get("skip") == null ? "" : String.valueOf(var.get("skip")).trim();
			boolean skipToDest = ("1".equals(skipFlag) || "true".equalsIgnoreCase(skipFlag))
					&& StringUtils.isNotBlank(destActDefId);
			if (skipToDest) {
				procInstId = procService.submitTo(taskId, userName, destActDefId, JSONObject.parseObject(variables));
			} else {
				procInstId = procService.submit(taskId, userName, actDefId, var);
			}
			resMap.put("state", STATE_S);
			ProcInstance procInst = procInstService.findProcInstById(procInstId);
			resMap.put("data", procInst);
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("提交流程失败：{}", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 查询待办
	@RequestMapping(value = "/queryToDoTasks", method = RequestMethod.GET)
	@ResponseBody
	public Map<String, Object> queryToDoTasks(String userName) {
		LOGGER.debug("待办查询，待办人：{}", userName);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			List<Task> tasks = procService.queryToDoTasks(userName);
			if (tasks == null) {
				LOGGER.debug("待办查询成功，无待办。");
				resMap.put("data", new ArrayList<Task>());
				resMap.put("state", STATE_S);
			} else {
				List<Map<String, Object>> pdResult = new ArrayList<>();
				for (Task entity : tasks) {
					Map<String, Object> pdMap = new HashMap<>();
					pdMap.put("id", entity.getId());
					pdMap.put("assignee", entity.getAssignee());
					pdMap.put("owner", entity.getOwner());
					pdMap.put("delegationState", entity.getDelegationState() == null ? null : entity.getDelegationState().name());
					pdMap.put("nodeName", entity.getName());
					pdMap.put("nodeId", entity.getTaskDefinitionKey());
					pdMap.put("createTime", entity.getCreateTime());
					pdMap.put("executionId", entity.getExecutionId());
					pdMap.put("procInstId", entity.getProcessInstanceId());

					ProcInstance pi = procInstService.findProcInstById(entity.getProcessInstanceId());
					pdMap.put("busKey", pi.getBusKey());
					pdMap.put("procName", pi.getProcName());
					pdMap.put("procInstName", entity.getProcessVariables().get("procInstName"));
					pdMap.put("submitTime", pi.getStartTime());
					pdMap.put("startUser", pi.getStartUser());
					pdMap.put("submitUser", pi.getSubmitUser());
					pdMap.put("procDefId", entity.getProcessDefinitionId());
					pdResult.add(pdMap);
				}

				resMap.put("data", pdResult);
				resMap.put("state", STATE_S); // 开启成功
				LOGGER.debug("待办查询成功，待办数量：{}", tasks.size());
			}
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("待办查询失败：{}", e.getMessage());
			resMap.put("state", STATE_F); // 流程开启失败
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 查询当前流程实例信息，如果 taskId不为空，则以 taskId为准查询，并验证是否有权限查询
	 * 
	 * @param userName   当前用户工号
	 * @param procInstId 流程实例 ID
	 * @param taskId     任务 ID
	 * @return
	 */
	@GetMapping(value = "/procInstInfo")
	@ResponseBody
	public Map<String, Object> procInstInfo(String userName, String procInstId, String taskId) {
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			ProcInstance procInst = null;
			if (StringUtils.isNotBlank(taskId)) {
				Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
				if (task == null) {
					throw new BusinessException("Task " + taskId + "Not Exist");
				} else { // 判断下 taskId的权限
					OAApiVo apiVo = new OAApiVo(userName);
					List<String> agentList = oaClient.getAuthorizeData(apiVo);
					agentList.add(userName);
					if (!agentList.contains(task.getAssignee())) {
						throw new BusinessException("No permission to process task " + taskId);
					}
				}
				procInst = procInstService.findProcInstById(task.getProcessInstanceId());
				procInst.setCurNodeId(task.getTaskDefinitionKey());
				procInst.setCurNode(task.getName());
				procInstId = procInst.getProcInstId();
			} else if (StringUtils.isNotBlank(procInstId)) {
				procInst = procInstService.findProcInstById(procInstId);
			}
			if (procInst == null) {
				throw new BusinessException("Process Instance " + procInstId + "Not Exist");
			}

			resMap.put("data", procInst);
			resMap.put("state", STATE_S);
		} catch (Exception e) {
			resMap.put("message", e.getMessage());
			resMap.put("state", STATE_F);
		}

		return resMap;
	}

	/**
	 * 查询待办
	 * 
	 * @param userName  当前用户
	 * @param procDefId 流程定义 ID
	 * @param variables 其他查询条件 pageSize 每页记录数 pageNo 当前页
	 * @return
	 */
	@GetMapping(value = "/todo")
	@ResponseBody
	public Map<String, Object> todo(String userName, String procDefId, String variables) {
		LOGGER.debug("待办查询，待办人 {}, 流程定义ID {}, 参数 {}", userName, procDefId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			OAApiVo apiVo = new OAApiVo(userName);
			List<String> agentList = oaClient.getAuthorizeData(apiVo);

			JSONObject var = JSONObject.parseObject(variables);
			if(var == null) {
				var = new JSONObject();
				var.put("pageSize", 10);
				var.put("pageNo", 1);
			}
			long count = procService.todoCount(userName, procDefId, var, agentList);
			resMap.put("count", count);
			if (count == 0) {
				LOGGER.debug("待办查询成功，无待办。");
				resMap.put("data", new ArrayList<Task>());
				resMap.put("state", STATE_S);
			} else {
				List<Task> tasks = procService.todo(userName, procDefId, var, agentList);
				List<Map<String, Object>> pdResult = new ArrayList<>();
				for (Task entity : tasks) {
					Map<String, Object> pdMap = new HashMap<>();
					pdMap.put("id", entity.getId());
					pdMap.put("taskId", entity.getId()); // 避免与业务数据冲突
					pdMap.put("assignee", entity.getAssignee());
					pdMap.put("owner", entity.getOwner());
					pdMap.put("delegationState", entity.getDelegationState() == null ? null : entity.getDelegationState().name()); // 当前处理人
					if (!userName.equals(entity.getAssignee())) { // 代理
						pdMap.put("assignee", userName + "," + entity.getAssignee()); // 当前处理人
					}
					pdMap.put("owner", entity.getOwner()); // 任务源拥有着
					pdMap.put("nodeName", entity.getName());
					pdMap.put("nodeId", entity.getTaskDefinitionKey());
					pdMap.put("submitTime", Constant.YYYY_MM_DD_HH_MM_SS.format(entity.getCreateTime()));
					// 任务开始时间
					pdMap.put("startTime", Constant.YYYY_MM_DD_HH_MM_SS.format(entity.getCreateTime()));
					pdMap.put("executionId", entity.getExecutionId());
					pdMap.put("procInstId", entity.getProcessInstanceId());

					ProcInstance pi = procInstService.findProcInstById(entity.getProcessInstanceId());
					pdMap.put("busKey", pi.getBusKey());
					// ACT_RE_PROCDEF
					pdMap.put("procName", pi.getProcName());
//                    pdMap.put("procInstName", entity.getProcessVariables().get("procInstName"));
					pdMap.put("createTime", pi.getStartTime());
					pdMap.put("startUser", pi.getStartUser());
					pdMap.put("submitUser", pi.getSubmitUser());
					pdMap.put("procDefId", entity.getProcessDefinitionId());
					pdResult.add(pdMap);
				}
				resMap.put("data", pdResult);
				resMap.put("state", STATE_S); // 开启成功
				LOGGER.debug("待办查询成功，待办总数 {}, 待办数量 {}", count, tasks.size());
			}
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("待办查询失败：{}", e.getMessage());
			resMap.put("state", STATE_F); // 流程开启失败
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 根据流程实例id删除流程实例
	@RequestMapping(value = "/deleteProcInst", method = RequestMethod.GET)
	@ResponseBody
	public Map<String, Object> deleteProcInst(String procInstId) {
		LOGGER.debug("开始删除流程实例，流程实例id：{}", procInstId);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			procInstService.deleteProcInst(procInstId);
			resMap.put("state", "success"); // 删除成功
			resMap.put("data", null);
			LOGGER.debug("结束删除流程实例。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("删除流程实例出错：", e.getMessage());
			resMap.put("state", "error"); // 删除失败
			resMap.put("message", e.getMessage());
			return resMap;
		}
		return resMap;
	}

	// 根据流程实例id获取对应的流程信息
	@RequestMapping(value = "/findProcInstById", method = RequestMethod.GET)
	@ResponseBody
	public Map<String, Object> findProcInstById(String procInstId) {
		LOGGER.debug("开始获取流程实例信息，流程实例id：{}", procInstId);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			ProcInstance pi = procService.findProcInstById(procInstId, null);
			resMap.put("data", pi);
			resMap.put("state", "success"); // 获取成功
			LOGGER.debug("结束获取流程实例信息。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取流程实例信息出错：{}", e.getMessage());
			resMap.put("state", "error");
			resMap.put("message", e.getMessage());
			return resMap;
		}
		return resMap;
	}

	// 根据流程实例id，审批人，审批是否通过及审批意见完成当前任务,若审批通过则pass统一赋值为true 若审批拒绝则pass为false
	@RequestMapping(value = "/completeTask")
	@ResponseBody
	public Map<String, Object> completeTask(String procInstId, String userName, String pass, String comment) {
		LOGGER.debug("开始完成任务，流程实例id：{}，审批人：{}", procInstId, userName);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			procService.completeTaskByProcId(userName, procInstId, pass, comment);
			LOGGER.debug("任务执行成功，procInstId={}", procInstId);
			resMap.put("state", STATE_S); // 任务执行成功
			resMap.put("data", null);
			LOGGER.debug("结束完成任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("完成当前任务调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 根据流程实例id 返回流程历史审批信息
	@RequestMapping(value = "/findHistory")
	@ResponseBody
	public Map<String, Object> findHistory(String procInstId) {
		LOGGER.debug("开始返回历史审批信息 流程实例id：{}", procInstId);
		Map<String, Object> resMap = new HashMap<String, Object>();
		List<HistoryMessage> historyMessageList = null;
		try {
//            historyMessageList = procInstService.findHistory(procInstId);
			historyMessageList = procService.findHistory(procInstId);
			// 获取待办信息
			List<Task> todoTaskList = taskService.createTaskQuery().processInstanceId(procInstId).list();
			if (!CollectionUtils.isEmpty(todoTaskList)) {
				for (Task task : todoTaskList) {
					HistoryMessage history = new HistoryMessage();
					history.setTaskId(task.getId());
					history.setNodeId(task.getTaskDefinitionKey());
					history.setNodeName(task.getName());
					history.setSubmitUser(task.getAssignee());
					history.setReceiveDate(Constant.YYYY_MM_DD_HH_MM_SS.format(task.getCreateTime()));
					historyMessageList.add(history);
				}
			}

			resMap.put("state", STATE_S);
			resMap.put("data", historyMessageList);
			LOGGER.debug("结束返回历史审批信息。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取流程实例历史审批信息调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
			return resMap;
		}
		return resMap;
	}

	// 根据业务单据标识id 查询所在流程历史审批信息
	@RequestMapping(value = "/findHistoryByBusKey")
	@ResponseBody
	public Map<String, Object> findHistoryByBusKey(String busKey) {
		LOGGER.debug("开始查询业务单据历史审批信息，busKey：{}", busKey);
		Map<String, Object> resMap = new HashMap<String, Object>();
		List<HistoryMessage> historyMessageList = new ArrayList<HistoryMessage>();
		try {
			String procInstId = procService.findProcInstByBusKey(busKey);
			LOGGER.debug("流程实例id：{}", procInstId);
			historyMessageList = procService.findHistory(procInstId);
			resMap.put("state", STATE_S);
			resMap.put("data", historyMessageList);
			LOGGER.debug("结束查询业务单据历史审批信息。。。");
			return resMap;
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取业务单据历史审批信息调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
			return resMap;
		}
	}

	// 根据人员编码，系统名称 返回该人员已办任务信息
	@RequestMapping(value = "/findHiTask")
	@ResponseBody
	public Map<String, Object> findHiTask(String userName, String sysName) {
		LOGGER.debug("开始查询人员已办任务 人员编码：{}，系统名称：{}", userName, sysName);
		Map<String, Object> resMap = new HashMap<String, Object>();
		List<HistoricActivityInstance> compTaskMessageList = new ArrayList<HistoricActivityInstance>();
		try {
			compTaskMessageList = procService.findHiTask(userName, sysName);
			resMap.put("state", STATE_S);
			resMap.put("data", compTaskMessageList);
			LOGGER.debug("结束查询人员已办任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取人员已办任务信息调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 转办：直接将办理人换成别人
	@RequestMapping(value = "/taskAssign")
	@ResponseBody
	public Map<String, Object> taskAssign(String procInstId, String userToId, String taskId) {
		LOGGER.debug("开始转办任务 流程Id：{}，任务Id：{}，转办人：{}", procInstId, taskId, userToId);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			if (StringUtils.isNotBlank(taskId)) {
				procService.taskAssignByTaskId(taskId, userToId);
			} else {
				procService.taskAssign(procInstId, userToId);
			}
			resMap.put("state", STATE_S);
			LOGGER.debug("结束转办任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("转办任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 委派：任务委派只是委派人将当前的任务交给被委派人进行审批，解决 任务后又重新回到委派人身上
	@RequestMapping(value = "/taskConsult")
	@ResponseBody
	public Map<String, Object> taskConsult(String procInstId, String userToId) {
		LOGGER.debug("开始委派任务 流程Id：{}，转办人：{}", procInstId, userToId);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			procService.taskConsult(procInstId, userToId);
			resMap.put("state", STATE_S);
			LOGGER.debug("结束委派任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("委派任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	// 委派：任务委派只是委派人将当前的任务交给被委派人进行审批，解决 任务后又重新回到委派人身上
	@RequestMapping(value = "/taskConsultResolve")
	@ResponseBody
	public Map<String, Object> taskConsultResolve(String procInstId, String comment) {
		LOGGER.debug("开始完成委派任务 流程Id：{}，审批意见：{}", procInstId, comment);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			procService.taskConsultResolve(procInstId, comment);
			resMap.put("state", STATE_S);
			LOGGER.debug("结束完成委派任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("完成委派任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

//    @RequestMapping(value = "/findMyRecordList")
//    @ResponseBody
//    public Map<String, Object> findMyRecordList(String userName, String sysName) {
//        LOGGER.debug("开始查询人员已办任务 人员编码：{}，系统名称：{}", userName, sysName);
//        Map<String, Object> resMap = new HashMap<String, Object>();
//        List<HistoricActivityInstance> compTaskMessageList = new ArrayList<HistoricActivityInstance>();
//        try {
//            compTaskMessageList = procService.findHiTask(userName, sysName);
//            resMap.put("state", "success");
//            resMap.put("data", compTaskMessageList);
//            LOGGER.debug("结束查询人员已办任务。。。");
//        } catch (Exception e) {
//            e.printStackTrace();
//            LOGGER.error("获取人员已办任务信息调用出错：", e.getMessage());
//            resMap.put("state", "error");
//            resMap.put("data", e.getMessage());
//        }
//        return resMap;
//    }

	/**
	 * 任务分办，将任务分办给其他人办理
	 * 
	 * @param procInstId
	 * @param taskId
	 * @return
	 */
	@RequestMapping(value = "/assign")
	@ResponseBody
	public Map<String, Object> assign(String procInstId, String taskId, String userName, String variables) {
		LOGGER.debug("{} 开始转办任务 {}, 流程Id {}, 参数 {}", userName, taskId, procInstId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			JSONObject var = JSONObject.parseObject(variables);
			procService.assign(taskId, userName, var);
			resMap.put("state", STATE_S);

			ProcInstance procInst = procInstService.findProcInstById(procInstId);
			resMap.put("data", procInst);
			LOGGER.debug("结束转办任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("转办任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * Consult，将任务委派
	 * 
	 * @param procInstId
	 * @param taskId
	 * @return
	 */
	@RequestMapping(value = "/consult")
	@ResponseBody
	public Map<String, Object> consult(String procInstId, String taskId, String userName, String variables) {
		LOGGER.debug("{} 开始任务委派 {}, 流程Id {}, 参数 {}", userName, taskId, procInstId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			JSONObject var = JSONObject.parseObject(variables);
			procService.consult(taskId, userName, var);
			resMap.put("state", STATE_S);

			ProcInstance procInst = procInstService.findProcInstById(procInstId);
			resMap.put("data", procInst);
			LOGGER.debug("结束任务委派。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("任务委派出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 任务委派处理后，回到任务原来拥有者
	 */
	@RequestMapping(value = "/consultResolve")
	@ResponseBody
	public Map<String, Object> consultResolve(String taskId, String userName, String variables) {
		LOGGER.debug("开始完成委派任务 流程Id：{}，参数：{}", taskId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			Task task = taskService.createTaskQuery().taskId(taskId).singleResult();

			JSONObject var = JSONObject.parseObject(variables);
			procService.consultResolve(taskId, userName, var);
			ProcInstance procInst = procInstService.findProcInstById(task.getProcessInstanceId());
			resMap.put("data", procInst);
			resMap.put("state", STATE_S);
			LOGGER.debug("结束完成委派任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("完成委派任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 终止流程
	 */
	@RequestMapping(value = "/delete")
	@ResponseBody
	public Map<String, Object> delete(String userName, String taskId, String procInstId, String variables) {
		LOGGER.debug("{} 开始终止流程任务{}，流程实例ID {}, 参数 {}", userName, taskId, procInstId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			ProcInstance procInst = procInstService.findProcInstById(procInstId);
			JSONObject var = JSONObject.parseObject(variables);
			procService.stopProcess(taskId, userName, var);
			resMap.put("state", STATE_S);
			resMap.put("data", procInst);
			LOGGER.debug("结束终止流程。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("终止流程调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 暂不支持并行情况 任务提交到指定节点
	 * 
	 * @param taskId
	 * @param userName   当前处理人
	 * @param nextNodeId 要退回的目标节点ID
	 * @variables 其他业务参数:JSON字符串，nextUser
	 * @return
	 */
	@RequestMapping(value = "/back")
	@ResponseBody
	public Map<String, Object> back(String taskId, String userName, String nextNodeId, String variables) {
		LOGGER.debug("{} 开始退回任务 {}, 目标节点Id {}, 参数 {}", userName, taskId, nextNodeId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		try {
			String procInstId = procService.submitTo(taskId, userName, nextNodeId, JSONObject.parseObject(variables));
			ProcInstance procInst = procInstService.findProcInstById(procInstId);
			resMap.put("data", procInst);
			resMap.put("state", STATE_S);
			LOGGER.debug("结束退回任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("退回任务出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 查询我审批过的
	 * 
	 * @param userName  用户
	 * @param procDefId 流程定义 ID
	 * @param variables 其他业务参数 JSON字符串: pageNo, pageSize, flowStatus
	 * @return
	 */
	@RequestMapping(value = "/approved")
	@ResponseBody
	public Map<String, Object> approved(String userName, String procDefId, String variables) {
		LOGGER.debug("开始查询人员已办任务 人员编码 {}，流程模板ID {}, 参数 {}", userName, procDefId, variables);
		Map<String, Object> resMap = new HashMap<String, Object>();
		List<ApprovedVo> procInstList = new LinkedList<>();
		try {
			JSONObject var = JSONObject.parseObject(variables);
			int count = procInstService.findApprovedCount(userName, procDefId, var);
			resMap.put("state", STATE_S);
			resMap.put("count", count);
			if (count >= 1) {
				procInstList = procInstService.findApproved(userName, procDefId, var);
			}
			resMap.put("data", procInstList);
			LOGGER.debug("结束查询人员已办任务。。。");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取人员已办任务信息调用出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 获取可退回的节点信息（从审批记录中）, 不适应并行情况，待优化
	 * 
	 * @param taskId 当前任务实例 ID
	 * @return
	 */
	@RequestMapping(value = "/getPreNodeInfo")
	@ResponseBody
	public Map<String, Object> getPreNodeInfo(String taskId) {
		LOGGER.info("开始获取任务可退回节点 {}", taskId);
		Map<String, Object> resMap = new HashMap<>();
		try {
			Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
			String actDefId = task.getTaskDefinitionKey();
			// 根据流程定义id获取bpmnModel对象
			BpmnModel bpmnModel = repositoryService.getBpmnModel(task.getProcessDefinitionId());
			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(actDefId);
			// 获取当前节点的所有前置节点（userTask），带环路保护
			List<String> preNodes = new LinkedList<>();
			recursionPreFlowNode(bpmnModel, flowNode.getIncomingFlows(), preNodes, new HashSet<String>());

			LinkedHashMap<String, HistoryMessage> nodeInfo = new LinkedHashMap<>();
			// 获取流程实例审批记录
			List<HistoryMessage> historyMessageList = procService.findHistory(task.getProcessInstanceId());
			for (HistoryMessage history : historyMessageList) {
				// 委派/委派完成会在当前节点产生多条历史记录，跳过当前节点记录继续向前收集，不能 break
				if (actDefId.equalsIgnoreCase(history.getNodeId())) {
					continue;
				}
				if (preNodes.contains(history.getNodeId())) {
					nodeInfo.put(history.getNodeId(), history);
				}
			}
			JSONArray nodeInfoArr = new JSONArray();
			Iterator<String> it = nodeInfo.keySet().iterator();
			while (it.hasNext()) {
				nodeInfoArr.add(nodeInfo.get(it.next()));
			}
			resMap.put("state", STATE_S);
			resMap.put("data", nodeInfoArr);
			LOGGER.info("结束获取目标节点: {}", nodeInfoArr);
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取目标节点出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	@RequestMapping(value = "/getProcessModel")
	@ResponseBody
	public Map<String, Object> getProcessModel(String procDefId, String procInstId, String variables) {
		LOGGER.debug("开始获取流程定义模板，流程定义ID {}, 流程实例ID {}, 参数 {}", procDefId, procInstId, variables);
		Map<String, Object> resMap = new HashMap<>();
		try {
			JSONObject vars = new JSONObject();
			if (StringUtils.isNotBlank(variables)) {
				vars = JSONObject.parseObject(variables);
			}
			String procId = procDefId;
			ProcInstance procInst = null;
			// 如果还没有启动流程，则需要获取流程模板定义 ID
			if (StringUtils.isBlank(procInstId)) {
				procDefId = procService.findProcessDefIdByKey(procDefId);
			} else {
				procInst = procInstService.findProcInstById(procInstId);
				procDefId = procInst.getProcDefId();
			}
			if (StringUtils.isBlank(procDefId)) {
				throw new Exception("没有找到已部署的流程模板 " + procId + "，请确认是否已部署");
			}

			// 目标节点信息
			JSONArray nodeInfoArr = new JSONArray();
			// 根据流程定义id获取bpmnModel对象
			BpmnModel bpmnModel = repositoryService.getBpmnModel(procDefId);

			/*
			 * DefaultProcessDiagramGenerator diagramGenerator = new
			 * DefaultProcessDiagramGenerator(); List<String> highlight = new ArrayList<>();
			 * highlight.add("First"); InputStream is =
			 * diagramGenerator.generateDiagram(bpmnModel, "png", highlight, new
			 * ArrayList<>() , "宋体", "宋体", "宋体", null,1.0D); IOUtils.copy(is, new
			 * FileOutputStream(new File("C:\\personal\\Chuxing\\更新代码\\test2.png")));
			 */

			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(ACT_START); // 从 start节点开始
			// 添加开始和结束事件节点
			JSONObject startNode = new JSONObject();
			startNode.put("nodeId", flowNode.getId());
			startNode.put("nodeName",
					(StringUtils.isNotBlank(flowNode.getName()) ? flowNode.getName() : flowNode.getId()));
			nodeInfoArr.add(startNode);
			// 获取当前节点输出连线
			List<SequenceFlow> outgoingFlows = flowNode.getOutgoingFlows();
			// 遍历输出连线并返回当前节点，用于下次遍历
			recursionFlowNodeAll(bpmnModel, outgoingFlows, nodeInfoArr, vars);

			// 获取当前节点信息
			if (procInst != null) {
				String currNodeId = procInst.getCurNodeId();
				for (int i = 0; i < nodeInfoArr.size(); i++) {
					JSONObject nodeInfo = nodeInfoArr.getJSONObject(i);
					if (currNodeId.equals(nodeInfo.getString("nodeId"))
							|| currNodeId.contains(nodeInfo.getString("nodeId") + ",")
							|| currNodeId.contains("," + nodeInfo.getString("nodeId"))) {
						nodeInfo.put("isCurrent", true);
						break;
					}
				}
			} else {
				nodeInfoArr.getJSONObject(0).put("isCurrent", true);
			}

			resMap.put("state", STATE_S);
			resMap.put("data", nodeInfoArr);
			LOGGER.info("结束获取流程定义模板 {}", nodeInfoArr);
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取流程定义模板出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	@RequestMapping(value = "/getNextNodeInfo")
	@ResponseBody
	public Map<String, Object> getNextNodeInfo(String procDefId, String actDefId, String procInstId, String variables) {
		LOGGER.info("开始获取目标节点 流程定义ID {}，当前节点ID {}, 流程实例ID {}, 参数 {}", procDefId, actDefId, procInstId, variables);
		Map<String, Object> resMap = new HashMap<>();
		try {
			// 先取流程实例运行时变量作为基础，再用入参 variables 覆盖（入参优先，支持预览假设值）
			JSONObject vars = new JSONObject();
			if (StringUtils.isNotBlank(procInstId)) {
				try {
					Map<String, Object> instVars = runtimeService.getVariables(procInstId);
					if (instVars != null) {
						vars.putAll(instVars);
					}
				} catch (Exception e) {
					LOGGER.info("读取流程实例变量失败（实例可能已结束），procInstId={}, msg={}", procInstId, e.getMessage());
				}
			}
			if (StringUtils.isNotBlank(variables)) {
				JSONObject explicit = JSONObject.parseObject(variables);
				if (explicit != null) {
					vars.putAll(explicit);
				}
			}
			String procId = procDefId;
			String startUser = null;
			// 如果还没有启动流程，则需要获取流程模板定义 ID
			if (StringUtils.isBlank(procInstId)) {
				procDefId = procService.findProcessDefIdByKey(procDefId);
			} else {
				ProcInstance procInst = procInstService.findProcInstById(procInstId);
				if (procInst == null) {
					throw new Exception("流程实例不存在 " + procInstId);
				}
				resMap.put("startUser", procInst.getStartUser());
				startUser = procInst.getStartUser();
				// 以实例实际使用的流程定义为准，避免前端传入 key 或旧版本定义导致条件求值异常
				if (StringUtils.isNotBlank(procInst.getProcDefId())) {
					procDefId = procInst.getProcDefId();
				}
			}
			if (StringUtils.isBlank(procDefId)) {
				throw new Exception("没有找到已部署的流程模板 " + procId + "，请确认是否已部署");
			}

			// 目标节点信息
			JSONArray nodeInfoArr = new JSONArray();
			// 根据流程定义id获取bpmnModel对象
			BpmnModel bpmnModel = repositoryService.getBpmnModel(procDefId);
			// 获取当前节点信息
			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(actDefId);
			// 获取流程模板第一个节点后面的节点，第一个节点是：提出申请,由当前用户默认提交
			if (ACT_START.equalsIgnoreCase(actDefId)) {
				actDefId = flowNode.getOutgoingFlows().get(0).getTargetRef();
				flowNode = (FlowNode) bpmnModel.getFlowElement(actDefId);
			}
			// 获取当前节点输出连线
			List<SequenceFlow> outgoingFlows = flowNode.getOutgoingFlows();

			// 遍历输出连线
			recursionFlowNode(bpmnModel, outgoingFlows, nodeInfoArr, vars, procInstId, false, 0);
			// 按照 order排序, 越小排在越后
			nodeInfoArr = sortByOrder(nodeInfoArr);

			// 获取节点参与者
			ParticipantVo submitUser = null;
			if (startUser == null && vars.containsKey("userName")) {
				startUser = vars.getString("userName"); // 当前处理人
			}
			if (vars.containsKey("userName") && StringUtils.isNotBlank(vars.getString("userName"))) {
				// 这里需要判断是否代理，查找领导时应该根据被代理人的组织查找
				if (vars.containsKey("agentUser") && StringUtils.isNotBlank(vars.getString("agentUser"))) {
					submitUser = identityRouter.lookupUser(vars.getString("agentUser"));
				} else {
					submitUser = identityRouter.lookupUser(vars.getString("userName"));
				}
				ParticipantVo starter = identityRouter.lookupUser(startUser);
				for (int i = 0; i < nodeInfoArr.size(); i++) {
					JSONObject nodeInfo = nodeInfoArr.getJSONObject(i);
					findParticipants(vars, nodeInfo, submitUser, starter, procInstId);
					// 环节表单属性配置处理
					handleNodeFormProperties(vars, nodeInfoArr, nodeInfo, submitUser, procId, procInstId);
				}
			} else {
				LOGGER.info("参数中未配置 userName属性，无法在Process服务端获取节点参与者，通过执行各业务系统方法获取");
			}

			resMap.put("state", STATE_S);
			resMap.put("data", nodeInfoArr);
			LOGGER.info("结束获取目标节点 {}", nodeInfoArr);
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取目标节点出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	/**
	 * 执行超时提醒任务
	 */
	@RequestMapping(value = "/timeout")
	@ResponseBody
	public Map<String, Object> executeTimeout(String variables) {
		LOGGER.debug("开始执行超时提醒，参数 {}", variables);
		Map<String, Object> resMap = new HashMap<>();
		try {
			String message = notifyClient.sendTimeout();
			resMap.put("state", STATE_S);
			resMap.put("message", message);
			LOGGER.info("结束超时提醒");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("执行超时提醒出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}
	
	
	@RequestMapping(value="/oa/agent", method=RequestMethod.GET)
	@ResponseBody
	public Map<String, Object> oaAgent(String userName) {
		LOGGER.debug("开始获取代理，参数 {}", userName);
		Map<String, Object> resMap = new HashMap<>();
		try {
			// 获取代理人数据
	        OAApiVo apiVo = new OAApiVo(userName);
	        List<String> agentList = oaClient.getAuthorizeData(apiVo);
	        resMap.put("state", STATE_S);
	        resMap.put("data", agentList);
			LOGGER.info("获取代理结束");
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error("获取代理出错：", e.getMessage());
			resMap.put("state", STATE_F);
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	private void recursionPreFlowNode(BpmnModel bpmnModel, List<SequenceFlow> incomingFlows, List<String> preNodes, Set<String> visited) {
		if (CollectionUtils.isEmpty(incomingFlows)) {
			return;
		}
		for (SequenceFlow incomingFlow : incomingFlows) {
			String nodeId = incomingFlow.getSourceRef();
			if (StringUtils.isBlank(nodeId) || !visited.add(nodeId)) {
				continue;
			}
			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(nodeId);
			if (flowNode == null) {
				continue;
			}
			if (flowNode instanceof UserTask && !preNodes.contains(flowNode.getId())) {
				preNodes.add(flowNode.getId());
			}
			recursionPreFlowNode(bpmnModel, flowNode.getIncomingFlows(), preNodes, visited);
		}
	}

	/**
	 * 填充用户任务的多实例属性：multi + 多实例类型/集合变量/元素变量/基数/默认办理人表达式。
	 * collectionVariable 仅从简单变量表达式（如 ${users} 或 users）提取，供提交时回写集合变量。
	 */
	private void putMultiInstanceInfo(JSONObject nodeInfo, UserTask userTask) {
		MultiInstanceLoopCharacteristics mi = userTask.getLoopCharacteristics();
		nodeInfo.put("multi", mi != null);
		nodeInfo.put("assignee", userTask.getAssignee());
		if (mi != null) {
			nodeInfo.put("multiInstanceType", mi.isSequential() ? "sequential" : "parallel");
			nodeInfo.put("collectionExpression", mi.getInputDataItem());
			nodeInfo.put("collectionVariable", extractVariableName(mi.getInputDataItem()));
			nodeInfo.put("elementVariable", mi.getElementVariable());
			nodeInfo.put("cardinality", mi.getLoopCardinality());
		} else {
			nodeInfo.put("multiInstanceType", null);
			nodeInfo.put("collectionExpression", null);
			nodeInfo.put("collectionVariable", null);
			nodeInfo.put("elementVariable", null);
			nodeInfo.put("cardinality", null);
		}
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

	// 递归遍历目标节点，网关、事件等目前不显示
	private void recursionFlowNode(BpmnModel bpmnModel, List<SequenceFlow> outgoingFlows, JSONArray nodeInfoArr,
			JSONObject variables, String procInstId, boolean isParallel, int count) {
		recursionFlowNode(bpmnModel, outgoingFlows, nodeInfoArr, variables, procInstId, isParallel, count,
				new HashSet<String>());
	}

	private void recursionFlowNode(BpmnModel bpmnModel, List<SequenceFlow> outgoingFlows, JSONArray nodeInfoArr,
			JSONObject variables, String procInstId, boolean isParallel, int count, Set<String> visitedGateways) {
		if (CollectionUtils.isEmpty(outgoingFlows)) {
			return;
		}
		for (SequenceFlow outgoingFlow : outgoingFlows) {
			String expression = outgoingFlow.getConditionExpression();
			LOGGER.info("{} -> {} 表达式 {}", outgoingFlow.getSourceRef(), outgoingFlow.getTargetRef(), expression);
			if (!executeExpression(expression, variables, false)) { // 验证分支条件
				continue;
			}
			String nodeId = outgoingFlow.getTargetRef();
			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(nodeId);
			if (flowNode == null) {
				continue;
			}
			if ((flowNode instanceof UserTask || flowNode instanceof EndEvent) || count >= MAX_RECURSION) {
				JSONObject nodeInfo = new JSONObject();
				nodeInfo.put("parallel", isParallel); // 并行节点
				nodeInfo.put("nodeId", flowNode.getId());
				if (StringUtils.isBlank(flowNode.getName())) {
					nodeInfo.put("nodeName", "节点未命名(" + flowNode.getId() + ")");
				} else {
					nodeInfo.put("nodeName", flowNode.getName());
				}
				nodeInfo.put("order", 1);
				if (flowNode instanceof UserTask) {
					UserTask userTask = (UserTask) flowNode;
					// 节点是否多任务实例及多实例元数据（供提交弹窗按节点配置选择单人/多人）
					putMultiInstanceInfo(nodeInfo, userTask);

					String formKey = userTask.getFormKey();
					nodeInfo.put("formKey", formKey);
					if (StringUtils.isNotBlank(formKey) && formKey.startsWith("BPM")) {
						String varKey = formKey.split(":")[1];
						Object userName = procInstService.findProcVariables(procInstId, varKey);
						nodeInfo.put(varKey, userName);
					}
					List<FormProperty> formProperties = userTask.getFormProperties();
					JSONObject formProps = new JSONObject();
					if (!CollectionUtils.isEmpty(formProperties)) {
						for (FormProperty fp : formProperties) {
							formProps.put(fp.getId(), fp.getName());
						}
					}
					nodeInfo.put("formProps", formProps);
				} else {
					nodeInfo.put("order", -1);
				}
				nodeInfoArr.add(nodeInfo);
			} else {
				// 网关处理：排他网关只取第一条命中的分支（无条件时取默认流）；并行/包含网关遍历多条分支
				if (visitedGateways.contains(nodeId)) {
					continue;
				}
				Set<String> nextVisited = new HashSet<>(visitedGateways);
				nextVisited.add(nodeId);
				List<SequenceFlow> nextFlows;
				boolean nextParallel = isParallel;
				if (flowNode instanceof ExclusiveGateway) {
					nextFlows = selectExclusiveOutgoing(flowNode, variables);
				} else if (flowNode instanceof ParallelGateway) {
					nextParallel = true;
					nextFlows = flowNode.getOutgoingFlows();
				} else if (flowNode instanceof InclusiveGateway) {
					nextParallel = true;
					nextFlows = selectInclusiveOutgoing(flowNode, variables);
				} else {
					nextFlows = flowNode.getOutgoingFlows();
				}
				recursionFlowNode(bpmnModel, nextFlows, nodeInfoArr, variables, procInstId, nextParallel, count + 1,
						nextVisited);
			}
		}
	}

	/**
	 * 排他网关（ExclusiveGateway）按出线顺序取第一条条件为 true 的分支；全部不满足时取默认流。
	 */
	private List<SequenceFlow> selectExclusiveOutgoing(FlowNode gateway, JSONObject variables) {
		SequenceFlow defaultFlow = null;
		String defaultFlowId = gateway instanceof ExclusiveGateway ? ((ExclusiveGateway) gateway).getDefaultFlow() : null;
		for (SequenceFlow flow : gateway.getOutgoingFlows()) {
			if (StringUtils.isNotBlank(defaultFlowId) && defaultFlowId.equals(flow.getId())) {
				defaultFlow = flow;
				continue;
			}
			String condition = flow.getConditionExpression();
			if (StringUtils.isBlank(condition) || executeExpression(condition, variables, false)) {
				return Collections.singletonList(flow);
			}
		}
		if (defaultFlow != null) {
			return Collections.singletonList(defaultFlow);
		}
		for (SequenceFlow flow : gateway.getOutgoingFlows()) {
			if (StringUtils.isBlank(flow.getConditionExpression())) {
				return Collections.singletonList(flow);
			}
		}
		return Collections.emptyList();
	}

	/**
	 * 包含网关（InclusiveGateway）收集所有条件为 true 的分支；无命中时取默认流。
	 */
	private List<SequenceFlow> selectInclusiveOutgoing(FlowNode gateway, JSONObject variables) {
		List<SequenceFlow> selected = new ArrayList<>();
		SequenceFlow defaultFlow = null;
		String defaultFlowId = gateway instanceof InclusiveGateway ? ((InclusiveGateway) gateway).getDefaultFlow() : null;
		for (SequenceFlow flow : gateway.getOutgoingFlows()) {
			if (StringUtils.isNotBlank(defaultFlowId) && defaultFlowId.equals(flow.getId())) {
				defaultFlow = flow;
				continue;
			}
			String condition = flow.getConditionExpression();
			if (StringUtils.isBlank(condition) || executeExpression(condition, variables, false)) {
				selected.add(flow);
			}
		}
		if (selected.isEmpty() && defaultFlow != null) {
			selected.add(defaultFlow);
		}
		return selected;
	}

	// 遍历流程图所有节点
	private void recursionFlowNodeAll(BpmnModel bpmnModel, List<SequenceFlow> outgoingFlows, JSONArray nodeInfoArr,
			JSONObject variables) {
		if (CollectionUtils.isEmpty(outgoingFlows)) {
			return;
		}
		List<FlowNode> flowNodes = new ArrayList<>();
		List<JSONObject> nodeInfoList = new ArrayList<>();
		for (SequenceFlow outgoingFlow : outgoingFlows) {
			String nodeId = outgoingFlow.getTargetRef();
			FlowNode flowNode = (FlowNode) bpmnModel.getFlowElement(nodeId);
			String expression = outgoingFlow.getConditionExpression();
			LOGGER.info("{} -> {}({}) 表达式 {}", outgoingFlow.getSourceRef(), flowNode.getName(), flowNode.getId(),
					expression);
			if (executeExpression(expression, variables, true)) { // 验证分支条件
				if ((flowNode instanceof UserTask) || (flowNode instanceof EndEvent)) {
					// 判断节点是否已经在数组中(当存在分支时，会遍历重复的路径)
					boolean isExist = nodeIfExist(nodeInfoArr, flowNode);
					if (isExist) {
						continue;
					}
					JSONObject nodeInfo = new JSONObject();
					nodeInfo.put("nodeId", flowNode.getId());
					String expName = outgoingFlow.getName();
					if (StringUtils.isNotBlank(expName)) {
						if (expName.contains("${")) { // 包含占位符，从 variables中替换
							Set<String> keySet = variables.keySet();
							Iterator<String> keys = keySet.iterator();
							while (keys.hasNext()) {
								String key = keys.next();
								expName = expName.replaceAll("\\$\\{" + key + "\\}", variables.getString(key));
							}
						}
						nodeInfo.put("expressionName", expName);
					}
					if (StringUtils.isBlank(flowNode.getName())) {
						nodeInfo.put("nodeName", "节点未命名(" + flowNode.getId() + ")");
					} else {
						nodeInfo.put("nodeName", flowNode.getName());
					}
					if (flowNode instanceof UserTask) {
						UserTask userTask = (UserTask) flowNode;
						// 节点是否多任务实例及多实例元数据（供提交弹窗按节点配置选择单人/多人）
						putMultiInstanceInfo(nodeInfo, userTask);

						String formKey = userTask.getFormKey();
						nodeInfo.put("formKey", formKey);
						List<FormProperty> formProperties = userTask.getFormProperties();
						JSONObject formProps = new JSONObject();
						if (!CollectionUtils.isEmpty(formProperties)) {
							for (FormProperty fp : formProperties) {
								formProps.put(fp.getId(), fp.getName());
							}
						}
						nodeInfo.put("formProps", formProps);
					}
					nodeInfoList.add(nodeInfo);
				} else {
					// 网关处理：单一网关，并行网关，包含网关，事件网关
					if (flowNode instanceof ExclusiveGateway) { // 单一网关，只需要找到符合一个条件的分支即可

					} else if (flowNode instanceof ParallelGateway) { // 并行网关

					}
				}
				flowNodes.add(flowNode);
			}
		}
		if (!CollectionUtils.isEmpty(nodeInfoList)) {
			JSONObject nodeInfo = null;
			for (JSONObject node : nodeInfoList) {
				if (nodeInfo == null) {
					nodeInfo = node;
				} else {
					if (!nodeInfo.containsKey("branchNode")) {
						nodeInfo.put("branchNode", new JSONArray());
					}
					nodeInfo.getJSONArray("branchNode").add(node);
				}
			}
			nodeInfoArr.add(nodeInfo);
		}

		for (FlowNode flowNode : flowNodes) {
			LOGGER.info("recursionFlowNodeAll {} {}", flowNode.getName(), nodeInfoArr);
			recursionFlowNodeAll(bpmnModel, flowNode.getOutgoingFlows(), nodeInfoArr, variables);
		}
	}

	private boolean nodeIfExist(JSONArray nodeInfoArr, FlowNode flowNode) {
		boolean isExist = false;
		int size = nodeInfoArr.size() - 1;
		for (int i = size; i >= 0; i--) {
			JSONObject existNodeInfo = nodeInfoArr.getJSONObject(i);
			if (flowNode.getId().equals(existNodeInfo.getString("nodeId"))) {
				isExist = true;
				break;
			}
			if (existNodeInfo.containsKey("branchNode")) {
				JSONArray branchNode = existNodeInfo.getJSONArray("branchNode");
				for (int j = 0; j < branchNode.size(); j++) {
					if (flowNode.getId().equals(branchNode.getJSONObject(j).getString("nodeId"))) {
						isExist = true;
						break;
					}
				}
			}
		}
		return isExist;
	}

	// 执行分支规则表达式, isAll=表达式异常时是否返回true（如模板遍历）
	private boolean executeExpression(String expression, JSONObject variables, boolean isAll) {
		if (StringUtils.isBlank(expression)) { // 没有表达式则直接通过
			return true;
		}
		String expr = expression.trim();
		if (!expr.startsWith("${") && !expr.startsWith("#{")) {
			expr = "${" + expr + "}";
		}
		try {
			VariableContainer scope = createVariableScope(variables);
			// Flowable 7 统一 ExpressionManager 求值，不依赖 ThreadLocal 引擎上下文
			org.flowable.common.engine.api.delegate.Expression compiled =
					processEngineConfiguration.getExpressionManager().createExpression(expr);
			Object value = compiled.getValue(scope);
			boolean result = value instanceof Boolean ? (Boolean) value
					: (value != null && Boolean.parseBoolean(String.valueOf(value)));
			LOGGER.info("节点表达式 {}, 计算结果 {}", expr, result);
			return result;
		} catch (Exception e) {
			LOGGER.warn("节点表达式 {} 求值失败: {}", expr, e.getMessage());
			return isAll;
		}
	}

	/**
	 * 基于变量 Map 构造 Flowable VariableContainer（供 ExpressionManager 求值，不写回流程实例）。
	 */
	private VariableContainer createVariableScope(Map<String, Object> variables) {
		final Map<String, Object> vars = variables == null ? new HashMap<String, Object>() : variables;
		return (VariableContainer) Proxy.newProxyInstance(VariableContainer.class.getClassLoader(),
				new Class<?>[] { VariableContainer.class }, (proxy, method, args) -> {
					String name = method.getName();
					if ("getVariable".equals(name) && args != null && args.length >= 1) {
						Object value = vars.get(String.valueOf(args[0]));
						if (args.length == 2 && args[1] instanceof Class) {
							if (value == null) {
								return null;
							}
							Class<?> type = (Class<?>) args[1];
							return type.isInstance(value) ? value : null;
						}
						return value;
					}
					if ("hasVariable".equals(name) && args != null && args.length >= 1) {
						return vars.containsKey(String.valueOf(args[0]));
					}
					if ("getVariableNames".equals(name)) {
						return vars.keySet();
					}
					if ("setVariable".equals(name) || "setTransientVariable".equals(name)) {
						if (args != null && args.length >= 2) {
							vars.put(String.valueOf(args[0]), args[1]);
						}
						return null;
					}
					if ("getTenantId".equals(name)) {
						return null;
					}
					if (method.getReturnType() == boolean.class) {
						return false;
					}
					if (Map.class.isAssignableFrom(method.getReturnType())) {
						return Collections.emptyMap();
					}
					if (Set.class.isAssignableFrom(method.getReturnType())) {
						return Collections.emptySet();
					}
					return null;
				});
	}
	// 重排序，根据节点表单属性 order排序，值越小越靠后
	private JSONArray sortByOrder(JSONArray nodeInfoArr) {
		JSONArray result = new JSONArray();
		for (Object obj : nodeInfoArr) {
			JSONObject json = (JSONObject) obj;
			if (result.size() == 0) {
				result.add(json);
			} else {
				for (int j = 0; j < result.size(); j++) {
					JSONObject nJson = result.getJSONObject(j);
					if (nJson.getInteger("order") <= json.getInteger("order")) {
						result.add(j, json);
						break;
					}
				}
			}
		}
		return result;
	}

	/*
	 * 解析节点配置的 formKey，查询参与者 formKey: Dept:Start:Casecade:30=查询启动人 组织权重30的领导
	 * Dept:Submit:30=查询提交人领导 Dept:Bpm:参数名称:30=查询提交人领导 Role:R001=查询角色 R001配置的用户
	 * Role:Start:R001=查询启动人组织对应的角色 R001配置的用户 Role:Submit:R001=查询提交人组织对应的角色
	 * R001配置的用户 RoleGrp:RG001=查询角色组 RG001中所有角色 RoleGrp:Start:RG001=查询角色组
	 * RG001中启动人组织对应的所有角色
	 */
	private void findParticipants(JSONObject bpmParam, JSONObject nodeInfo, ParticipantVo submitUser,
			ParticipantVo starter, String procInstId) throws Exception {
		LOGGER.info("获取节点参与者 {}", nodeInfo);
		// DSL 解析已抽离到 ParticipantResolver：只做 DSL->语义参数翻译，
		// 数据源(local/remote)由 IdentityRouter 按配置决定，业务系统无需解析前缀。
		participantResolver.resolve(bpmParam, nodeInfo, submitUser, starter, procInstId);
	}

	/**
	 * 节点表单属性配置处理
	 */
	private void handleNodeFormProperties(JSONObject bpmParam, JSONArray nodeInfoArr, JSONObject nodeInfo,
			ParticipantVo submitUser, String procDefId, String procInstId) {
		LOGGER.info("节点表单属性处理 {}", nodeInfo);
		if (nodeInfo.containsKey("formProps")) {
			JSONObject formProps = nodeInfo.getJSONObject("formProps");
			nodeInfo.remove("formProps"); // 删除该属性，避免在业务端 BpmClient中再次处理
			if (formProps.containsKey("skip")) {
				autoSkipNode(bpmParam, nodeInfoArr, nodeInfo, submitUser, formProps, procDefId, procInstId);
			}
		}
	}

	/**
	 * 节点表单属性配置 auto empty: 参与者为空时自动跳过 same: 参与者相同时自动跳过
	 */
	private void autoSkipNode(JSONObject bpmParam, JSONArray nodeInfoArr, JSONObject nodeInfo, ParticipantVo submitUser,
			JSONObject formProp, String procDefId, String procInstId) {
		LOGGER.info("节点跳过处理 {}", nodeInfo);
		boolean isSkip = false;
		String skip = formProp.getString("skip");
		String skipType = "";
		if (skip.contains(Constant.ParticipantType.EMPTY.name())) {
			if (!nodeInfo.containsKey("nextUserInfo") || nodeInfo.getJSONArray("nextUserInfo").size() == 0) {
				isSkip = true;
				skipType = Constant.ParticipantType.EMPTY.name();
			}
		}
		if (!isSkip && skip.contains(Constant.ParticipantType.SAME.name())) {
			if (nodeInfo.containsKey("nextUserInfo") && nodeInfo.getJSONArray("nextUserInfo").size() == 1) {
				JSONObject userInfo = nodeInfo.getJSONArray("nextUserInfo").getJSONObject(0);
				if (submitUser.getUsername().equals(userInfo.getString("username"))) {
					isSkip = true;
					skipType = Constant.ParticipantType.SAME.name();
				}
			}
		}
		if (isSkip) {
			// 更改节点定义 ID, 重新获取目标节点
			bpmParam.put("currNodeId", nodeInfo.getString("nodeId"));
			// 查找目标节点信息
			Map<String, Object> result = this.getNextNodeInfo(procDefId, nodeInfo.getString("nodeId"), procInstId,
					JSONObject.toJSONString(bpmParam));
			if (STATE_S.equals(String.valueOf(result.get("state")))) {
				// 当前节点的跳过类型
				String sourceNodeId = nodeInfo.getString("nodeId");
				if (nodeInfo.containsKey("skip")) { // 记录所有跳过节点的类型和ID
					skipType = nodeInfo.getString("skip") + ":" + skipType;
					sourceNodeId = nodeInfo.getString("sourceNodeId") + ":" + sourceNodeId;
				}
				// 删除跳过的目标节点
				for (int j = 0; j < nodeInfoArr.size(); j++) {
					if (nodeInfo.getString("nodeId").equals(nodeInfoArr.getJSONObject(j).getString("nodeId"))) {
						nodeInfoArr.remove(j);
						break;
					}
				}
				JSONArray newNodeInfoArr = (JSONArray) result.get("data");
				for (int i = 0; i < newNodeInfoArr.size(); i++) {
					JSONObject newNodeInfo = newNodeInfoArr.getJSONObject(i);
					newNodeInfo.put("skip", skipType); // 自动完成类型
					newNodeInfo.put("sourceNodeId", sourceNodeId); // 自动完成源节点
					nodeInfoArr.add(newNodeInfo);
				}

				LOGGER.info("目标节点 {}", nodeInfoArr);
			}
		}
	}
}

