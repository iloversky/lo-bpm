package com.cxt.api.mapper;

import com.cxt.vo.ApprovedVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 我的已办列表 Mapper（GET /api/my/approved）。
 *
 * <p>按会话登录人精确匹配其实际审批过的流程实例（排除发起时的 First 节点），
 * 一个流程实例只返回一行；筛选与分页由 SQL / PageHelper 完成。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiMyApprovedMapper {

    /**
     * 查询当前登录人的已办流程实例。
     *
     * @param loginUser 会话登录人（精确匹配办理人）
     * @param status    运行状态：1=运行中，0=已结束，空=全部
     * @param busKey    业务单号（模糊匹配，可空）
     * @return 已办行列表（由 PageHelper 分页）
     */
    List<ApprovedVo> listApproved(@Param("loginUser") String loginUser,
                                  @Param("status") String status,
                                  @Param("busKey") String busKey);
}
