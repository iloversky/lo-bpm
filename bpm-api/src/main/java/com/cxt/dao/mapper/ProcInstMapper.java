package com.cxt.dao.mapper;

import com.cxt.entity.HistoryMessage;
import com.cxt.entity.ProcInstComment;
import com.cxt.entity.ProcInstance;
import com.cxt.entity.SystemType;
import com.cxt.vo.ApprovedVo;
import com.cxt.vo.BpmParam;
import org.flowable.task.api.Task;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Created by 1 on 2019/6/18.
 */
public interface ProcInstMapper {
    public List<ProcInstance> findAllProcInst();

    public List<ProcInstance> queryProcInst(@Param("systemId") String systemId, @Param("procName") String procName, @Param("busKey") String busKey,
                                            @Param("submitUserName") String submitUserName, @Param("runStat") String runStat);

    public List<SystemType> findAllSystem();

    public String findModelIdByProcInstId(String procInstId);

    public List<ProcInstComment> queryCommentByProcInstId(String procInstId);

    public void addIsPass(@Param("taskId") String taskId, @Param("isPass") int isPass);

    public void deleteIsPassByInstId(String InstId);

    ProcInstance findProcInstById(@Param("piid") String piid);

    @Select("SELECT ID_ FROM ACT_RE_PROCDEF WHERE KEY_=#{key} AND VERSION_=(SELECT max(VERSION_) FROM ACT_RE_PROCDEF WHERE KEY_=#{key})")
    String findProcessDefIdByKey(@Param("key") String key);

    @Select("select distinct ispass as pass from act_hi_ispass where taskid=#{taskId}")
    String findIsPassByTaskId(@Param("taskId") String taskId);

    List<HistoryMessage> findHistory(String procInstId);

    int findApprovedCount(BpmParam bpmParam);
    List<ApprovedVo> findMyApproved(BpmParam bpmParam);

    @Select("select distinct TEXT_ from ACT_RU_VARIABLE where PROC_INST_ID_=#{procInstId} and NAME_=#{key}")
    String findProcVariables(@Param("procInstId") String procInstId, @Param("key") String key);

    /**
     * 当前读锁定待办任务行并返回所属流程实例 ID（任务已被并发处理时返回 null）。
     * 仅锁任务行不足以串行化同一实例下的并行分支，调用方还需对流程实例根执行加锁。
     */
    @Select("SELECT PROC_INST_ID_ FROM ACT_RU_TASK WHERE ID_ = #{taskId} FOR UPDATE")
    String lockProcessByTaskId(@Param("taskId") String taskId);

    @Select("SELECT ID_ FROM ACT_RU_EXECUTION WHERE ID_ = #{procInstId} FOR UPDATE")
    String lockProcessInstance(@Param("procInstId") String procInstId);

    Long findTodoWithAgentCount(List<String> agentList, String procDefId, String busKey);

    List<Task> findTodoWithAgent(List<String> agentList, String procDefId, String busKey, int start, int end);
}
