package com.cxt.api.service.impl;

import com.cxt.api.auth.BpmAuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 外部流程调用（/restOperate/**）的资源级授权校验。
 *
 * <p>当业务系统/Tokens 配置了资源授权时，根据请求中的 procDefId / procInstId / taskId / busKey
 * 解析目标流程的 processKey 与所属引擎系统别（act_system.id），再与有效授权比对。</p>
 */
@Service
public class BpmFlowAuthorizationService {

    private final BpmResourceGrantService grantService;
    private final JdbcTemplate jdbcTemplate;

    public BpmFlowAuthorizationService(BpmResourceGrantService grantService, JdbcTemplate jdbcTemplate) {
        this.grantService = grantService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isRequestAllowed(BpmAuthPrincipal principal, String path, HttpServletRequest request) {
        if (principal == null || path == null || !path.startsWith("/restOperate")) {
            return true;
        }
        String systemCode = principal.getSystemCode();
        String tokenId = principal.getTokenId();
        if (systemCode == null) {
            return true;
        }
        Set<String> effective = grantService.effectiveGrantKeys(systemCode, tokenId);
        if (effective.contains(BpmResourceGrantService.TYPE_ALL)) {
            return true;
        }

        String procDefId = trimToNull(request.getParameter("procDefId"));
        String processKey = trimToNull(request.getParameter("processKey"));
        String procInstId = trimToNull(request.getParameter("procInstId"));
        String taskId = trimToNull(request.getParameter("taskId"));
        String busKey = trimToNull(request.getParameter("busKey"));

        List<ProcessTarget> targets = new ArrayList<ProcessTarget>();
        List<String> unresolvedProcessKeys = new ArrayList<String>();
        if (processKey != null) {
            ProcessTarget target = resolveByProcessKey(processKey);
            if (target != null) {
                targets.add(target);
            } else {
                unresolvedProcessKeys.add(processKey);
            }
        }
        if (procDefId != null) {
            ProcessTarget target = resolveByDefinitionIdOrKey(procDefId);
            if (target != null) {
                targets.add(target);
            } else {
                unresolvedProcessKeys.add(procDefId);
            }
        }
        if (procInstId != null) {
            ProcessTarget target = resolveByProcInstId(procInstId);
            if (target != null) {
                targets.add(target);
            } else {
                return false;
            }
        }
        if (taskId != null) {
            ProcessTarget target = resolveByTaskId(taskId);
            if (target != null) {
                targets.add(target);
            } else {
                return false;
            }
        }
        if (busKey != null) {
            List<ProcessTarget> busTargets = resolveByBusKey(busKey);
            if (!busTargets.isEmpty()) {
                targets.addAll(busTargets);
            }
        }

        // 未携带任何流程定位参数（列表/能力查询等）暂放行，由业务查询自行过滤
        if (targets.isEmpty() && unresolvedProcessKeys.isEmpty()) {
            return true;
        }
        for (ProcessTarget target : targets) {
            if (!matches(effective, target.processKey, target.categoryId)) {
                return false;
            }
        }
        for (String raw : unresolvedProcessKeys) {
            // 无法解析到系统别/定义时，仅允许按 processKey 精确授权的调用
            if (!effective.contains(BpmResourceGrantService.TYPE_PROCESS + ":" + raw)) {
                return false;
            }
        }
        return true;
    }

    private boolean matches(Set<String> effective, String processKey, String categoryId) {
        if (processKey != null
                && effective.contains(BpmResourceGrantService.TYPE_PROCESS + ":" + processKey)) {
            return true;
        }
        return categoryId != null
                && effective.contains(BpmResourceGrantService.TYPE_CATEGORY + ":" + categoryId);
    }

    private ProcessTarget resolveByProcessKey(String processKey) {
        List<Map<String, Object>> rows = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_RE_PROCDEF p "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where p.KEY_ = ? order by p.VERSION_ desc limit 1", processKey);
        if (!rows.isEmpty()) {
            return toTarget(rows.get(0), processKey);
        }
        List<Map<String, Object>> models = query(
                "select m.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_RE_MODEL m left join model_detail md on md.modelid = m.ID_ "
                        + "where m.KEY_ = ? limit 1", processKey);
        if (!models.isEmpty()) {
            return toTarget(models.get(0), processKey);
        }
        return null;
    }

    private ProcessTarget resolveByDefinitionIdOrKey(String value) {
        List<Map<String, Object>> rows = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_RE_PROCDEF p "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where p.ID_ = ? limit 1", value);
        if (!rows.isEmpty()) {
            return toTarget(rows.get(0), null);
        }
        return resolveByProcessKey(value);
    }

    private ProcessTarget resolveByProcInstId(String procInstId) {
        List<Map<String, Object>> runtime = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_RU_EXECUTION e "
                        + "join ACT_RE_PROCDEF p on p.ID_ = e.PROC_DEF_ID_ "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where e.ID_ = ? or e.PROC_INST_ID_ = ? limit 1", procInstId, procInstId);
        if (!runtime.isEmpty()) {
            return toTarget(runtime.get(0), null);
        }
        List<Map<String, Object>> history = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_HI_PROCINST h "
                        + "join ACT_RE_PROCDEF p on p.ID_ = h.PROC_DEF_ID_ "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where h.ID_ = ? limit 1", procInstId);
        return history.isEmpty() ? null : toTarget(history.get(0), null);
    }

    private ProcessTarget resolveByTaskId(String taskId) {
        List<Map<String, Object>> runtime = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_RU_TASK t "
                        + "join ACT_RE_PROCDEF p on p.ID_ = t.PROC_DEF_ID_ "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where t.ID_ = ? limit 1", taskId);
        if (!runtime.isEmpty()) {
            return toTarget(runtime.get(0), null);
        }
        List<Map<String, Object>> history = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_HI_TASKINST t "
                        + "join ACT_RE_PROCDEF p on p.ID_ = t.PROC_DEF_ID_ "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where t.ID_ = ? limit 1", taskId);
        return history.isEmpty() ? null : toTarget(history.get(0), null);
    }

    private List<ProcessTarget> resolveByBusKey(String busKey) {
        List<Map<String, Object>> rows = query(
                "select p.KEY_ as PROCESS_KEY, md.systemid as SYSTEM_ID "
                        + "from ACT_HI_PROCINST h "
                        + "join ACT_RE_PROCDEF p on p.ID_ = h.PROC_DEF_ID_ "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where h.BUSINESS_KEY_ = ? limit 20", busKey);
        List<ProcessTarget> result = new ArrayList<ProcessTarget>();
        for (Map<String, Object> row : rows) {
            ProcessTarget target = toTarget(row, null);
            if (target != null) {
                result.add(target);
            }
        }
        return result;
    }

    private List<Map<String, Object>> query(String sql, Object... args) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, args);
            return rows == null ? new ArrayList<Map<String, Object>>() : rows;
        } catch (Exception e) {
            // 引擎表尚未初始化或查询失败时按未解析处理
            return new ArrayList<Map<String, Object>>();
        }
    }

    private static ProcessTarget toTarget(Map<String, Object> row, String fallbackKey) {
        String processKey = valueIgnoreCase(row, "PROCESS_KEY");
        if (processKey == null) {
            processKey = fallbackKey;
        }
        String categoryId = valueIgnoreCase(row, "SYSTEM_ID");
        if (processKey == null && categoryId == null) {
            return null;
        }
        return new ProcessTarget(processKey, categoryId);
    }

    private static String valueIgnoreCase(Map<String, Object> row, String key) {
        if (row == null) {
            return null;
        }
        if (row.containsKey(key)) {
            Object v = row.get(key);
            return v == null ? null : String.valueOf(v);
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() == null ? null : String.valueOf(entry.getValue());
            }
        }
        return null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static class ProcessTarget {
        private final String processKey;
        private final String categoryId;

        private ProcessTarget(String processKey, String categoryId) {
            this.processKey = processKey;
            this.categoryId = categoryId;
        }
    }
}