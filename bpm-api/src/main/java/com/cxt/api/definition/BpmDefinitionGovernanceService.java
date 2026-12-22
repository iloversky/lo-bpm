package com.cxt.api.definition;

import com.cxt.api.event.BpmEventMaps;
import com.cxt.api.mapper.BpmDefinitionGovernanceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * B-06 流程定义治理：多业务系统归属（流程模板分类）、版本发布/下线/删除契约、无运行实例迁移策略。
 */
@Service
public class BpmDefinitionGovernanceService {
    public static class RunningInstancesException extends RuntimeException {
        public final long count;

        public RunningInstancesException(long count) {
            super("该流程定义存在 " + count + " 个运行中实例，禁止删除（本服务不提供运行实例迁移，请先办结或终止实例）");
            this.count = count;
        }
    }

    public final BpmDefinitionGovernanceMapper mapper;
    public final BpmDefinitionEngine engine;

    public BpmDefinitionGovernanceService(BpmDefinitionGovernanceMapper mapper, BpmDefinitionEngine engine) {
        this.mapper = mapper;
        this.engine = engine;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deploy(String systemCode, Map<String, Object> req, String operator) {
        String processKey = BpmEventMaps.str(req, "processKey");
        String name = BpmEventMaps.str(req, "name");
        String bpmnXml = BpmEventMaps.str(req, "bpmnXml");
        if (processKey == null || name == null || bpmnXml == null || bpmnXml.trim().isEmpty()) {
            throw new IllegalArgumentException("processKey、name、bpmnXml 不能为空");
        }
        Map<String, Object> deployed = engine.deploy(systemCode, processKey.trim(), name.trim(), bpmnXml);
        String definitionId = String.valueOf(deployed.get("definitionId"));
        Date now = new Date();

        // 同系统同 KEY 的历史 ACTIVE 版本自动标记 SUPERSEDED 并下线（在途实例不受影响）
        List<Map<String, Object>> olds = mapper.selectMetaList(systemCode, processKey.trim(), "ACTIVE", 100);
        for (Map<String, Object> old : olds) {
            String oldDefId = BpmEventMaps.str(old, "definition_id");
            engine.offline(oldDefId);
            mapper.updateStatus(oldDefId, "SUPERSEDED", now);
        }

        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", UUID.randomUUID().toString());
        m.put("system_code", systemCode);
        m.put("process_key", processKey.trim());
        m.put("process_name", name.trim());
        m.put("definition_id", definitionId);
        m.put("deployment_id", deployed.get("deploymentId"));
        m.put("version", deployed.get("version"));
        m.put("status", "ACTIVE");
        m.put("bpmn_xml_hash", sha256(bpmnXml));
        m.put("change_log", BpmEventMaps.str(req, "changeLog"));
        m.put("created_by", operator);
        m.put("created_at", now);
        m.put("updated_at", now);
        mapper.insertMeta(m);
        return m;
    }

    public List<Map<String, Object>> list(String systemCode, String processKey, String status, int limit) {
        int safe = limit <= 0 ? 100 : Math.min(limit, 500);
        return mapper.selectMetaList(systemCode, processKey, status, safe);
    }

    public Map<String, Object> get(String systemCode, String definitionId) {
        return requireOwned(systemCode, definitionId);
    }

    public Map<String, Object> offline(String systemCode, String definitionId) {
        Map<String, Object> m = requireOwned(systemCode, definitionId);
        String status = BpmEventMaps.str(m, "status");
        if ("DELETED".equals(status)) {
            throw new IllegalArgumentException("流程定义已删除，不能下线");
        }
        engine.offline(definitionId);
        mapper.updateStatus(definitionId, "OFFLINE", new Date());
        m.put("status", "OFFLINE");
        return m;
    }

    public Map<String, Object> delete(String systemCode, String definitionId) {
        Map<String, Object> m = requireOwned(systemCode, definitionId);
        long running = engine.countRunningInstances(definitionId);
        if (running > 0) {
            throw new RunningInstancesException(running);
        }
        engine.delete(definitionId);
        mapper.updateStatus(definitionId, "DELETED", new Date());
        m.put("status", "DELETED");
        return m;
    }

    public long countRunningInstances(String systemCode, String definitionId) {
        requireOwned(systemCode, definitionId);
        return engine.countRunningInstances(definitionId);
    }

    public Map<String, Object> migrationPolicy() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("supported", Boolean.FALSE);
        out.put("strategy", "NO_MIGRATION");
        out.put("description", "流程定义新版本只影响新发起的实例；在途实例继续按旧版本运行至结束。BPM 不提供运行实例迁移能力，删除存在运行实例的定义会被拒绝。");
        return out;
    }

    public Map<String, Object> supportedElements() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("bpmnVersion", "2.0");
        List<String> required = Arrays.asList("startEvent", "endEvent", "userTask", "exclusiveGateway",
                "parallelGateway", "inclusiveGateway", "sequenceFlow");
        List<String> extensions = Arrays.asList("multiInstanceLoopCharacteristics（人员多选/并行多实例）",
                "activiti:assignee / candidateUsers（参与者表达式）", "activiti:dueDate（超时工作时间配置）",
                "activiti:approvalDedupe / approvalAdjacentPolicy（签批去重与自动通过）",
                "activiti:approvalCompletionCondition / approvalRejectPolicy（多实例票数与驳回策略）",
                "activiti:approvalAutoPassEnabled（超时自动通过）", "ccNotice（知会/待阅扩展）");
        List<String> unsupported = Arrays.asList("callActivity（跨流程调用）", "subProcess（内嵌子流程）",
                "eventSubProcess（事件子流程）", "compensation（补偿边界事件）", "signalEvent（信号事件）");
        out.put("required", required);
        out.put("extensions", extensions);
        out.put("unsupported", unsupported);
        return out;
    }

    private Map<String, Object> requireOwned(String systemCode, String definitionId) {
        if (definitionId == null || definitionId.trim().isEmpty()) {
            throw new IllegalArgumentException("definitionId 不能为空");
        }
        Map<String, Object> m = mapper.selectByDefinitionId(definitionId);
        if (m == null) {
            throw new IllegalArgumentException("流程定义不存在: " + definitionId);
        }
        if (systemCode == null || !systemCode.equals(BpmEventMaps.str(m, "system_code"))) {
            throw new SecurityException("无权访问其他业务系统的流程定义");
        }
        return new LinkedHashMap<String, Object>(m);
    }

    private static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public List<Map<String, Object>> emptyList() {
        return new ArrayList<Map<String, Object>>();
    }
}