package com.cxt.identity;

import com.cxt.dao.mapper.UserMapper;
import com.cxt.entity.User;
import com.cxt.vo.ParticipantVo;
import org.flowable.engine.HistoryService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 本地身份实现：用户取自 sa_user（与登录同源），历史审批人取自 Activiti 历史表。
 *
 * <p>组织层级(findLeader)与角色组由远程实现负责；本地对这些能力返回空列表，
 * 保证独立部署时流程不因缺少业务表而中断。
 */
@Component
public class LocalIdentityProvider implements IdentityProvider {

    protected static final Logger LOGGER = LoggerFactory.getLogger(LocalIdentityProvider.class);

    @Autowired
    private UserMapper userMapper;

    @Autowired(required = false)
    private HistoryService historyService;

    @Override
    public ParticipantVo lookupUser(String username) {
        if (username == null || username.trim().isEmpty()) {
            return null;
        }
        User user = userMapper.selectByUsername(username);
        if (user == null) {
            LOGGER.warn("[identity-local] 未找到用户 {}", username);
            return null;
        }
        ParticipantVo vo = new ParticipantVo();
        vo.setUsername(user.getUserName());
        // sa_user 无真实姓名字段，userNum 作为展示名兜底
        vo.setRealname(user.getUserNum() == null ? user.getUserName() : user.getUserNum());
        return vo;
    }

    @Override
    public List<ParticipantVo> findRoleUsers(String roleCode, String procRoleSuffix) {
        // 本地不维护角色表，返回空；需要角色的流程请配置该能力走 remote
        LOGGER.info("[identity-local] findRoleUsers 未启用(role={},suffix={})，返回空", roleCode, procRoleSuffix);
        return new ArrayList<>();
    }

    @Override
    public List<ParticipantVo> findLeader(String username, String level, boolean cascade) {
        // 组织归业务系统，本地不支持
        LOGGER.info("[identity-local] findLeader 由远程实现负责，本地返回空");
        return new ArrayList<>();
    }

    @Override
    public List<ParticipantVo> findRoleGroupUsers(String groupCode) {
        LOGGER.info("[identity-local] findRoleGroupUsers 未启用(group={})，返回空", groupCode);
        return new ArrayList<>();
    }

    @Override
    public List<ParticipantVo> findNodeApprover(String procInstId, String nodeId) {
        List<ParticipantVo> result = new ArrayList<>();
        if (historyService == null || procInstId == null || nodeId == null) {
            return result;
        }
        try {
            List<HistoricActivityInstance> histList = historyService.createHistoricActivityInstanceQuery()
                    .processInstanceId(procInstId).activityId(nodeId).list();
            if (!CollectionUtils.isEmpty(histList)) {
                for (HistoricActivityInstance hist : histList) {
                    String assignee = hist.getAssignee();
                    if (assignee != null && !assignee.trim().isEmpty()) {
                        ParticipantVo vo = lookupUser(assignee);
                        if (vo != null) {
                            result.add(vo);
                        }
                        break;
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("[identity-local] findNodeApprover 查询历史失败: {}", e.getMessage());
        }
        return result;
    }
}
