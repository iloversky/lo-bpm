package com.cxt.api.support;

import com.cxt.dao.mapper.ProcInstMapper;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;

/**
 * {@link StartedInstanceGateway} 的 Flowable 实现。
 *
 * <p>只读历史实例判断发起人/是否结束，终止走 RuntimeService.deleteProcessInstance，
 * 不复用 /api/v1/flow/process-instances/{id}/terminate 的权限校验逻辑。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Component
public class FlowableStartedInstanceGateway implements StartedInstanceGateway {

    /** Flowable 历史服务 */
    @Resource
    private HistoryService historyService;

    /** Flowable 运行时服务 */
    @Resource
    private RuntimeService runtimeService;

    /** 流程实例行锁 Mapper */
    @Resource
    private ProcInstMapper procInstMapper;

    @Override
    public StartedInstanceInfo findInstance(String procInstId) {
        HistoricProcessInstance instance = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(procInstId)
                .singleResult();
        if (instance == null) {
            return null;
        }
        StartedInstanceInfo info = new StartedInstanceInfo();
        info.setProcInstId(instance.getId());
        info.setStartUser(instance.getStartUserId());
        info.setEnded(instance.getEndTime() != null);
        return info;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void deleteInstance(String procInstId, String reason) {
        // 与提交/转办等任务变更使用同一流程实例行锁，避免终止与并行任务提交交叉
        procInstMapper.lockProcessInstance(procInstId);
        runtimeService.deleteProcessInstance(procInstId, reason);
    }
}
