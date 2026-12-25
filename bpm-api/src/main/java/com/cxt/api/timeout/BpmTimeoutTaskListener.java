package com.cxt.api.timeout;

import org.flowable.common.engine.api.delegate.event.AbstractFlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 流程任务创建/完成时自动维护超时任务记录。
 *
 * <p>任务创建：按流程定义归属解析业务系统与 processKey，调用超时服务按
 * “节点 &gt; 流程 &gt; 业务系统 &gt; 全局”策略计算到期时间并落库快照；
 * 任务完成/删除：同步关闭对应超时记录，避免扫描器继续提醒或自动跳过。</p>
 */
public class BpmTimeoutTaskListener extends AbstractFlowableEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTimeoutTaskListener.class);

    private final ObjectProvider<BpmTimeoutServiceImpl> timeoutServiceProvider;
    private final JdbcTemplate jdbcTemplate;

    public BpmTimeoutTaskListener(ObjectProvider<BpmTimeoutServiceImpl> timeoutServiceProvider,
                                  JdbcTemplate jdbcTemplate) {
        this.timeoutServiceProvider = timeoutServiceProvider;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void onEvent(FlowableEvent event) {
        if (event == null || !(event instanceof FlowableEntityEvent)) {
            return;
        }
        Object entity = ((FlowableEntityEvent) event).getEntity();
        if (!(entity instanceof TaskEntity)) {
            return;
        }
        TaskEntity task = (TaskEntity) entity;
        FlowableEngineEventType type = (FlowableEngineEventType) event.getType();
        BpmTimeoutServiceImpl service = timeoutServiceProvider == null ? null : timeoutServiceProvider.getIfAvailable();
        if (service == null || task.getId() == null) {
            return;
        }
        try {
            if (type == FlowableEngineEventType.TASK_COMPLETED) {
                service.completeTaskQuietly(task.getId());
                return;
            }
            if (type != FlowableEngineEventType.TASK_CREATED) {
                return;
            }
            String procDefId = task.getProcessDefinitionId();
            String processKey = processKeyOf(procDefId);
            String systemCode = resolveSystemCode(procDefId, processKey);
            BpmTimeoutModels.TaskRegisterRequest req = new BpmTimeoutModels.TaskRegisterRequest();
            req.systemCode = systemCode;
            req.taskId = task.getId();
            req.procInstId = task.getProcessInstanceId();
            req.processKey = processKey;
            req.nodeId = task.getTaskDefinitionKey();
            req.nodeName = task.getName();
            req.assignee = task.getAssignee();
            req.startAt = task.getCreateTime() == null ? new Date().getTime() : task.getCreateTime().getTime();
            service.registerTask(systemCode, req);
        } catch (IllegalArgumentException e) {
            // 未配置生效到期工时或策略不适用于该任务时跳过注册，不影响流程主流程。
            LOGGER.debug("任务超时自动注册跳过 taskId={} key={}: {}", task.getId(), task.getTaskDefinitionKey(), e.getMessage());
        } catch (Exception e) {
            LOGGER.warn("任务超时自动注册失败（已忽略，不影响流程）：taskId={}，taskDefKey={}，procInstId={}",
                    task.getId(), task.getTaskDefinitionKey(), task.getProcessInstanceId(), e);
        }
    }

    @Override
    public boolean isFailOnException() {
        return false;
    }

    private String processKeyOf(String procDefId) {
        if (procDefId == null) {
            return null;
        }
        int idx = procDefId.indexOf(':');
        String key = idx < 0 ? procDefId : procDefId.substring(0, idx);
        return key.trim().isEmpty() ? null : key.trim();
    }

    private String resolveSystemCode(String procDefId, String processKey) {
        try {
            if (procDefId != null) {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                        "select c.syscode as SYSTEM_CODE from ACT_RE_PROCDEF p "
                                + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                                + "left join model_detail md on md.modelid = m.ID_ "
                                + "left join act_system c on c.id = md.systemid "
                                + "where p.ID_ = ? limit 1", procDefId);
                if (!rows.isEmpty()) {
                    Object code = valueIgnoreCase(rows.get(0), "SYSTEM_CODE");
                    if (code != null && !String.valueOf(code).trim().isEmpty()) {
                        return String.valueOf(code).trim();
                    }
                }
            }
            if (processKey != null) {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                        "select c.syscode as SYSTEM_CODE from ACT_RE_PROCDEF p "
                                + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                                + "left join model_detail md on md.modelid = m.ID_ "
                                + "left join act_system c on c.id = md.systemid "
                                + "where p.KEY_ = ? order by p.VERSION_ desc limit 1", processKey);
                if (!rows.isEmpty()) {
                    Object code = valueIgnoreCase(rows.get(0), "SYSTEM_CODE");
                    if (code != null && !String.valueOf(code).trim().isEmpty()) {
                        return String.valueOf(code).trim();
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.debug("读取流程归属业务系统失败 procDefId={}: {}", procDefId, e.getMessage());
        }
        // 无归属系统时仍按全局策略兜底。
        return "GLOBAL";
    }

    private static Object valueIgnoreCase(Map<String, Object> row, String key) {
        if (row == null || key == null) {
            return null;
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }
}