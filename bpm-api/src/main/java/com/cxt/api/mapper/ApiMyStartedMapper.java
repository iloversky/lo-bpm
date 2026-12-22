package com.cxt.api.mapper;

import com.cxt.entity.ProcInstance;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 新增 /api/my/started 接口专用的流程实例查询 Mapper。
 *
 * <p>独立于存量 {@code ProcInstMapper} 与公共列表 {@code ApiProcInstMapper}，
 * 强制按 {@code START_USER_ID_ = 当前登录人} 精确过滤；SQL 全部使用 {@code #{}} 参数化绑定。
 * 分页由 PageHelper 在调用方开启。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiMyStartedMapper {

    /**
     * 查询指定发起人的流程实例列表。
     *
     * @param startUser 发起人登录名（精确匹配）
     * @param status    运行状态：1=运行中，0=已结束，空=全部
     * @param busKey    业务单号模糊查询，可为空
     * @return 流程实例列表
     */
    List<ProcInstance> listStarted(@Param("startUser") String startUser,
                                   @Param("status") String status,
                                   @Param("busKey") String busKey);
}
