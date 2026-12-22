package com.cxt.service.impl;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.dao.mapper.ProcInstMapper;
import com.cxt.entity.HistoryMessage;
import com.cxt.entity.ProcInstance;
import com.cxt.entity.SystemType;
import com.cxt.service.ProcInstService;
import com.cxt.vo.ApprovedVo;
import com.cxt.vo.BpmParam;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Created by 1 on 2019/6/19.
 */
@Service("procInstService")
@Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
public class ProcInstServiceImpl implements ProcInstService {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ProcInstServiceImpl.class);

    @Autowired
    private ProcInstMapper procInstMapper;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private RuntimeService runtimeService;

    @Override
    public List<ProcInstance> findProcInstDefault() throws Exception {
        LOGGER.debug("进入默认流程实例查询方法");
        List<ProcInstance> instanceList = procInstMapper.findAllProcInst();
        LOGGER.debug("进入默认流程实例查询方法");
        return instanceList;
    }

    @Override
    public List<SystemType> findAllSystem() throws Exception {
        List<SystemType> systemList = procInstMapper.findAllSystem();
        return systemList;
    }

    @Override
    public List<ProcInstance> queryProcInst(String systemId, String procName, String busKey,
                                            String submitUserName, String runStat) throws Exception {
        LOGGER.debug("进入流程实例条件查询方法");
        List<ProcInstance> procInstanceList = procInstMapper.queryProcInst(systemId, procName, busKey, submitUserName, runStat);
        LOGGER.debug("结束流程实例条件查询方法");
        return procInstanceList;
    }

    @Override
    public void deleteProcInst(String procInstId) throws Exception {
        LOGGER.debug("进入删除流程实例方法");
        // 与提交/转办等任务变更使用同一流程实例行锁，避免终止过程中并行任务继续流转
        procInstMapper.lockProcessInstance(procInstId);
        ProcessInstance pi = runtimeService.createProcessInstanceQuery().processInstanceId(procInstId).singleResult();
        if (pi == null)       //该流程实例已执行完成
        {
            procInstMapper.deleteIsPassByInstId(procInstId);
            historyService.deleteHistoricProcessInstance(procInstId);
        } else                //该流程未执行结束
        {
            procInstMapper.deleteIsPassByInstId(procInstId);
            runtimeService.deleteProcessInstance(procInstId, "");
            historyService.deleteHistoricProcessInstance(procInstId);
        }
        LOGGER.debug("结束删除流程实例方法");
    }

    @Override
    public String findModelIdByInstId(String procInstId) {

        return null;
    }

    @Override
    public ProcInstance findProcInstById(String piid) throws Exception {
        ProcInstance procInstance = procInstMapper.findProcInstById(piid);
        return procInstance;
    }

    @Override
    public List<HistoryMessage> findHistory(String procInstId) {
        return procInstMapper.findHistory(procInstId);
    }

    @Override
    public int findApprovedCount(String userName, String procDefId, JSONObject variables) {
        String flowStatus = variables.getString("flowStatus");
        String busKey = variables.getString("busKey");

        BpmParam bpmParam = new BpmParam();
        bpmParam.setBusKey(busKey);
        bpmParam.setFlowStatus(flowStatus);
        bpmParam.setProcDefId(procDefId);
        bpmParam.setUserName(userName);

        return procInstMapper.findApprovedCount(bpmParam);
    }

    @Override
    public List<ApprovedVo> findApproved(String userName, String procDefId, JSONObject variables) {
        int pageNo = variables.getInteger("pageNo");
        int pageSize = variables.getInteger("pageSize");
        String flowStatus = variables.getString("flowStatus");
        String busKey = variables.getString("busKey");

        BpmParam bpmParam = new BpmParam();
        bpmParam.setBusKey(busKey);
        bpmParam.setFlowStatus(flowStatus);
        bpmParam.setStart((pageNo - 1) * pageSize);
        bpmParam.setEnd(pageNo * pageSize);
        bpmParam.setProcDefId(procDefId);
        bpmParam.setUserName(userName);

        return procInstMapper.findMyApproved(bpmParam);
    }

    public String findProcVariables(String procInstId, String key) {
        return procInstMapper.findProcVariables(procInstId, key);
    }
}
