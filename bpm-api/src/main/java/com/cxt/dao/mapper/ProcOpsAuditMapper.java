package com.cxt.dao.mapper;

import com.cxt.entity.BpmProcOpsAudit;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 四期 Q-27：管理员流程运维审计 Mapper。
 */
public interface ProcOpsAuditMapper {

    @Insert("INSERT INTO bpm_proc_ops_audit "
            + "(id, operator, proc_inst_id, proc_def_id, task_id, action, target, reason, result, error_message, client_ip, created_at) "
            + "VALUES (#{id}, #{operator}, #{procInstId}, #{procDefId}, #{taskId}, #{action}, #{target}, #{reason}, #{result}, "
            + "#{errorMessage}, #{clientIp}, #{createdAt})")
    int insert(BpmProcOpsAudit audit);

    @Select("<script>"
            + "SELECT id, operator, proc_inst_id, proc_def_id, task_id, action, target, reason, result, error_message, client_ip, created_at "
            + "FROM bpm_proc_ops_audit "
            + "<where>"
            + "<if test='procInstId != null and procInstId != \"\"'>AND proc_inst_id = #{procInstId}</if>"
            + "<if test='action != null and action != \"\"'>AND action = #{action}</if>"
            + "</where>"
            + "ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<BpmProcOpsAudit> query(@Param("procInstId") String procInstId,
                                @Param("action") String action,
                                @Param("limit") int limit,
                                @Param("offset") int offset);
}