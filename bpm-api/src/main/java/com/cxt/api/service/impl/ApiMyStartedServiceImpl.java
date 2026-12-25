package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyStartedQuery;
import com.cxt.api.mapper.ApiMyStartedMapper;
import com.cxt.api.service.ApiMyStartedService;
import com.cxt.api.support.StartedInstanceGateway;
import com.cxt.api.support.StartedInstanceInfo;
import com.cxt.entity.ProcInstance;
import com.cxt.util.BusinessException;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 我的发起查询与操作服务实现（U-11 列表、U-13 发起人终止）。
 *
 * <p>发起人固定取会话登录名；分页使用 PageHelper，Mapper 返回 null 归一为空列表。
 * 终止只允许发起人操作本人发起的运行中实例，与通用终止接口 /api/v1/flow/process-instances/{id}/terminate（要求当前处理人）
 * 解耦，不修改存量实现。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Service
public class ApiMyStartedServiceImpl implements ApiMyStartedService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiMyStartedServiceImpl.class);

    /** 终止原因为空时的默认记录文案 */
    private static final String DEFAULT_TERMINATE_REASON = "发起人终止流程";

    /** 我的发起查询 Mapper */
    @Resource
    private ApiMyStartedMapper apiMyStartedMapper;

    /** Activiti 实例查询/终止网关 */
    @Resource
    private StartedInstanceGateway startedInstanceGateway;

    @Override
    public PageResult<ProcInstance> listStarted(String loginUser, MyStartedQuery query) {
        String startUser = loginUser == null ? "" : loginUser.trim();
        MyStartedQuery actual = query == null ? new MyStartedQuery() : query;
        String busKey = actual.getBusKey() == null ? null : actual.getBusKey().trim();
        LOGGER.debug("进入我的发起列表查询，startUser={}，query={}", startUser, actual);

        PageHelper.startPage(actual.getPageNum(), actual.getPageSize());
        List<ProcInstance> instList = apiMyStartedMapper.listStarted(startUser, actual.getStatus(), busKey);
        if (instList == null) {
            instList = new ArrayList<ProcInstance>();
        }
        PageInfo<ProcInstance> pageInfo = new PageInfo<ProcInstance>(instList);
        PageResult<ProcInstance> result = new PageResult<ProcInstance>(pageInfo.getList(), pageInfo.getTotal(),
                pageInfo.getPageNum(), pageInfo.getPageSize());
        LOGGER.debug("结束我的发起列表查询，total={}", pageInfo.getTotal());
        return result;
    }

    @Override
    public void terminate(String loginUser, String procInstId, String comment) throws BusinessException {
        String user = loginUser == null ? "" : loginUser.trim();
        String instId = procInstId == null ? "" : procInstId.trim();
        if (user.isEmpty()) {
            throw new BusinessException("未登录，无法终止流程");
        }
        if (instId.isEmpty()) {
            throw new BusinessException("流程实例号不能为空");
        }
        StartedInstanceInfo info = startedInstanceGateway.findInstance(instId);
        if (info == null) {
            throw new BusinessException("流程实例不存在");
        }
        if (info.isEnded()) {
            throw new BusinessException("流程已结束，无法终止");
        }
        String startUser = info.getStartUser() == null ? "" : info.getStartUser().trim();
        if (!user.equals(startUser)) {
            throw new BusinessException("仅发起人可以终止该流程");
        }
        String reason = comment == null ? "" : comment.trim();
        if (reason.isEmpty()) {
            reason = DEFAULT_TERMINATE_REASON;
        }
        try {
            startedInstanceGateway.deleteInstance(instId, reason);
        } catch (Exception e) {
            LOGGER.error("终止流程失败，procInstId={}，operator={}", instId, user, e);
            String detail = e.getMessage() == null || e.getMessage().trim().isEmpty()
                    ? "引擎异常" : e.getMessage().trim();
            throw new BusinessException("终止流程失败：" + detail);
        }
        LOGGER.debug("发起人终止流程成功，procInstId={}，operator={}", instId, user);
    }
}
