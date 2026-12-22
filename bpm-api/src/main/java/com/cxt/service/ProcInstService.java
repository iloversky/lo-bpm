package com.cxt.service;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.entity.HistoryMessage;
import com.cxt.entity.ProcInstance;
import com.cxt.entity.SystemType;
import com.cxt.vo.ApprovedVo;
import org.flowable.engine.history.HistoricProcessInstance;

import java.util.List;

/**
 * Created by 1 on 2019/6/19.
 */
public interface ProcInstService {
    public List<ProcInstance> findProcInstDefault() throws Exception;

    public List<SystemType> findAllSystem() throws Exception;

    public List<ProcInstance> queryProcInst(String systemId, String procName, String busKey,
                                            String submitUserName, String runStat) throws Exception;

    public void deleteProcInst(String procInstId) throws Exception;

    public String findModelIdByInstId(String procInstId) throws Exception;

    ProcInstance findProcInstById(String piid) throws Exception;

    List<HistoryMessage> findHistory(String procInstId);

    int findApprovedCount(String userName, String procDefId, JSONObject variables);
    List<ApprovedVo> findApproved(String userName, String procDefId, JSONObject variables);

    String findProcVariables(String procInstId, String key);
}
