package com.cxt.api.mapper;

import com.cxt.entity.ProcInstance;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 新增 /api/proc-insts 接口专用的流程实例查询 Mapper。
 *
 * <p>独立于存量 {@code ProcInstMapper}，SQL 全部使用 {@code #{}} 参数化绑定，
 * 不改变任何现有接口行为。分页由 PageHelper 在调用方开启。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiProcInstMapper {

    /**
     * 按条件查询流程实例列表。
     *
     * @param systemId 系统 ID，可为空
     * @param procName 流程名称模糊查询，可为空
     * @param busKey   业务单号模糊查询，可为空
     * @param submitter 提交人模糊查询，可为空
     * @param status   运行状态：1=运行中，0=已结束，可为空
     * @return 流程实例列表
     */
    List<ProcInstance> listProcInsts(@Param("systemId") String systemId,
                                     @Param("procName") String procName,
                                     @Param("busKey") String busKey,
                                     @Param("submitter") String submitter,
                                     @Param("status") String status);
}
