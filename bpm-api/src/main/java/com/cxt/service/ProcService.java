package com.cxt.service;

import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.cxt.entity.CompTaskMessage;
import com.cxt.entity.ProcInstance;
import com.cxt.vo.ModelVo;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.apache.batik.transcoder.TranscoderException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;

/**
 * Created by 1 on 2019/4/30.
 */
public interface ProcService {
    public void deleteProcDefByName(String procName) throws Exception;

    public void submit(String InstId, String userName, Map<String, Object> variables) throws Exception;

    public String submit(String taskId, String userName, String actDefId, Map<String, Object> variables) throws Exception;

    public String startProc(String procDefId, String busKey, String userName, String destActDefId, Map<String, Object> variables) throws Exception;

    public List<Task> queryToDoTasks(String userName) throws Exception;

    public List<ProcInstance> findAllProc() throws Exception;

    public ProcInstance findProcInstById(String procInstId, HistoricProcessInstance pi) throws Exception;

    public String createModal(String modalName, String modalDesc, String systemId, String userId) throws Exception;

    public String copyModel(String oriModelId, String modelName, String systemId, String modelDesc, String userId) throws Exception;

    public void saveModal(String modelId, String name, String json_xml, String svg_xml, String description) throws Exception;

    public ObjectNode getEditorJson(String modalId) throws Exception;

    public ObjectNode getEditorJsonAndComment(String modalId) throws Exception;

    public Map findAllModel() throws Exception;

    public Map findModel(String systemId, String modelName, String depStat) throws Exception;

    public void depModelByIdAndName(String modelId, String modelName) throws Exception;

    public void offlineModelById(String modelId) throws Exception;

    public InputStream showPng(String modelId) throws Exception;

    public InputStream showPng2(String modelId) throws Exception;


    public void deleteModel(String modelId) throws Exception;

    public byte[] exportModel(String modelId) throws Exception;

    public void importModel(MultipartFile file, String userId, String systemId) throws Exception;

    public void completeTaskByProcId(String userName, String procInstId, String pass, String comment) throws Exception;

    public List findHistory(String procInstId) throws Exception;

    public String findProcInstByBusKey(String busKey) throws Exception;

    public List<HistoricActivityInstance> findHiTask(String userName, String sysName) throws Exception;
//    public List<CompTaskMessage> findHiTask(String userName, String sysName) throws Exception;

    public void checkModelStatById(String modelId, Boolean ifDelete, Boolean ifDeployed) throws Exception;

    public void checkVariables(String procDefId, Map variables) throws Exception;

    public void checkDupName(String modelName, String systemId) throws Exception;

    public void taskAssign(String procInstId, String userId) throws Exception;

    /** 按任务 ID 精确转办（支持并行多待办场景） */
    public void taskAssignByTaskId(String taskId, String userId) throws Exception;

    public void taskConsult(String procInstId, String userId) throws Exception;

    public void taskConsultResolve(String procInstId, String comment) throws Exception;

    // 根据流程模板定义的唯一标识查找 process definition id
    String findProcessDefIdByKey(String key);

    void assign(String taskId, String userName, JSONObject variables) throws Exception;

    String submitTo(String taskId, String userName, String destActDefId, JSONObject variables) throws Exception;

    List<Task> todo(String userName, String procDefId, JSONObject variables, List<String> agentList) throws Exception;

    long todoCount(String userName, String procDefId, JSONObject variables, List<String> agentList) throws Exception;

    void consult(String taskId, String userName, JSONObject variables) throws Exception;

    void consultResolve(String taskId, String userName, JSONObject variables) throws Exception;

    void stopProcess(String taskId, String userName, JSONObject variables) throws Exception;
}
