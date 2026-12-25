package com.cxt.api.service.impl;

import com.cxt.api.mapper.BpmResourceGrantMapper;
import com.cxt.entity.BpmResourceGrant;
import com.cxt.util.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 业务系统（凭证）与 Token 的资源级授权服务。
 *
 * <p>授权资源来自真实表：</p>
 * <ul>
 *   <li>CATEGORY：引擎系统别，即 act_system.id；</li>
 *   <li>PROCESS：已部署/已建模的流程模板，即 ACT_RE_PROCDEF.KEY_ / ACT_RE_MODEL.KEY_。</li>
 * </ul>
 *
 * <p>兼容语义：业务系统未配置任何授权记录时视为“不限制”（兼容存量凭证）；
 * Token 未配置收窄授权时继承业务系统授权。</p>
 */
@Service
public class BpmResourceGrantService {

    public static final String SUBJECT_SYSTEM = "SYSTEM";
    public static final String SUBJECT_TOKEN = "TOKEN";
    public static final String TYPE_CATEGORY = "CATEGORY";
    public static final String TYPE_PROCESS = "PROCESS";
    public static final String TYPE_ALL = "ALL";
    public static final String VALUE_ALL = "*";

    private final BpmResourceGrantMapper grantMapper;
    private final JdbcTemplate jdbcTemplate;

    public BpmResourceGrantService(BpmResourceGrantMapper grantMapper, JdbcTemplate jdbcTemplate) {
        this.grantMapper = grantMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    // ---------------------------------------------------------------------
    // 系统别（act_system）主数据
    // ---------------------------------------------------------------------

    public List<Map<String, Object>> listSystemCategories() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id, sysname, syscode, datastatus from act_system order by id asc");
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            Object id = row.get("id");
            item.put("id", id == null ? null : String.valueOf(id));
            item.put("sysName", valueIgnoreCase(row, "sysname"));
            item.put("sysCode", valueIgnoreCase(row, "syscode"));
            String status = valueIgnoreCase(row, "datastatus");
            item.put("status", "0".equals(status) ? "0" : "1");
            item.put("enabled", !"0".equals(status));
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> createSystemCategory(String sysName, String sysCode, String status) {
        String name = requireText(sysName, "系统别名称不能为空");
        if (name.length() > 64) {
            throw new BusinessException("系统别名称不能超过 64 个字符");
        }
        String code = requireText(sysCode, "系统别编码不能为空");
        if (code.length() > 32) {
            throw new BusinessException("系统别编码不能超过 32 个字符");
        }
        Integer exists = jdbcTemplate.queryForObject(
                "select count(*) from act_system where syscode = ?", Integer.class, code);
        if (exists != null && exists > 0) {
            throw new BusinessException("系统别编码已存在");
        }
        String flag = normalizeDataStatus(status);
        jdbcTemplate.update("insert into act_system (sysname, syscode, datastatus) values (?, ?, ?)",
                name, code, flag);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id, sysname, syscode, datastatus from act_system where syscode = ?", code);
        if (rows.isEmpty()) {
            throw new BusinessException("创建系统别失败");
        }
        return toCategoryMap(rows.get(0));
    }

    public Map<String, Object> updateSystemCategory(String id, String sysName, String sysCode, String status) {
        Integer numericId = parseCategoryId(id);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id, sysname, syscode, datastatus from act_system where id = ?", numericId);
        if (rows.isEmpty()) {
            throw new BusinessException("系统别不存在");
        }
        Map<String, Object> current = rows.get(0);
        String name = sysName == null ? valueIgnoreCase(current, "sysname") : requireText(sysName, "系统别名称不能为空");
        if (name.length() > 64) {
            throw new BusinessException("系统别名称不能超过 64 个字符");
        }
        String code = sysCode == null ? valueIgnoreCase(current, "syscode") : requireText(sysCode, "系统别编码不能为空");
        if (code.length() > 32) {
            throw new BusinessException("系统别编码不能超过 32 个字符");
        }
        Integer duplicate = jdbcTemplate.queryForObject(
                "select count(*) from act_system where syscode = ? and id <> ?", Integer.class, code, numericId);
        if (duplicate != null && duplicate > 0) {
            throw new BusinessException("系统别编码已存在");
        }
        String flag = status == null ? valueIgnoreCase(current, "datastatus") : normalizeDataStatus(status);
        if (flag == null) {
            flag = "1";
        }
        jdbcTemplate.update("update act_system set sysname = ?, syscode = ?, datastatus = ? where id = ?",
                name, code, flag, numericId);
        List<Map<String, Object>> updated = jdbcTemplate.queryForList(
                "select id, sysname, syscode, datastatus from act_system where id = ?", numericId);
        return toCategoryMap(updated.get(0));
    }

    public boolean deleteSystemCategory(String id) {
        Integer numericId = parseCategoryId(id);
        Integer refs = jdbcTemplate.queryForObject(
                "select count(*) from model_detail where systemid = ?", Integer.class, numericId);
        if (refs != null && refs > 0) {
            throw new BusinessException("该引擎系统别已被流程模型引用，无法删除，请改为停用");
        }
        Integer modelRefs = jdbcTemplate.queryForObject(
                "select count(*) from system_model where systemid = ?", Integer.class, numericId);
        if (modelRefs != null && modelRefs > 0) {
            throw new BusinessException("该引擎系统别已被流程模型引用，无法删除，请改为停用");
        }
        int deleted = jdbcTemplate.update("delete from act_system where id = ?", numericId);
        if (deleted <= 0) {
            throw new BusinessException("系统别不存在");
        }
        // 清理指向该 id 的授权记录
        jdbcTemplate.update("delete from bpm_resource_grant where grant_type = ? and grant_value = ?",
                TYPE_CATEGORY, String.valueOf(numericId));
        return true;
    }

    // ---------------------------------------------------------------------
    // 流程模板下拉选项（真实表）
    // ---------------------------------------------------------------------

    public List<Map<String, Object>> listProcessTemplates() {
        String sql = "select p.ID_ as DEFINITION_ID, p.KEY_ as PROCESS_KEY, p.NAME_ as PROCESS_NAME, "
                + "p.VERSION_ as VERSION, md.systemid as SYSTEM_ID, c.sysname as SYSTEM_NAME "
                + "from ACT_RE_PROCDEF p "
                + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                + "left join model_detail md on md.modelid = m.ID_ "
                + "left join act_system c on c.id = md.systemid "
                + "order by p.KEY_ asc, p.VERSION_ desc";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        Map<String, Map<String, Object>> latest = new LinkedHashMap<String, Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            String key = valueIgnoreCase(row, "PROCESS_KEY");
            if (key == null || latest.containsKey(key)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("definitionId", valueIgnoreCase(row, "DEFINITION_ID"));
            item.put("processKey", key);
            String name = valueIgnoreCase(row, "PROCESS_NAME");
            item.put("processName", name == null ? key : name);
            Object version = row.get("VERSION");
            item.put("version", version);
            Object systemId = row.get("SYSTEM_ID");
            item.put("systemId", systemId == null ? null : String.valueOf(systemId));
            item.put("systemName", valueIgnoreCase(row, "SYSTEM_NAME"));
            latest.put(key, item);
        }
        return new ArrayList<Map<String, Object>>(latest.values());
    }

    // ---------------------------------------------------------------------
    // 业务系统（凭证）授权
    // ---------------------------------------------------------------------

    public Map<String, Object> getSystemGrants(String systemCode) {
        String code = requireSystemCode(systemCode);
        requireSystemExists(code);
        return toGrantMap(listRows(SUBJECT_SYSTEM, code));
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveSystemGrants(String systemCode, List<String> categoryIds,
                                                List<String> processKeys, String operator) {
        String code = requireSystemCode(systemCode);
        requireSystemExists(code);
        if (categoryIds == null && processKeys == null) {
            return toGrantMap(listRows(SUBJECT_SYSTEM, code));
        }
        Set<String> categories = normalizeValues(categoryIds);
        Set<String> processes = normalizeValues(processKeys);
        if (categories.isEmpty()) {
            throw new BusinessException("请至少选择一个授权系统");
        }
        validateCategoryValues(categories);
        validateProcessValues(processes);
        validateProcessesInCategories(processes, categories);
        replaceGrants(SUBJECT_SYSTEM, code, categories, processes, operator);
        return toGrantMap(listRows(SUBJECT_SYSTEM, code));
    }

    // ---------------------------------------------------------------------
    // Token 收窄授权
    // ---------------------------------------------------------------------

    public Map<String, Object> getTokenGrants(String tokenId) {
        String id = requireText(tokenId, "Token id 不能为空");
        List<BpmResourceGrant> rows = listRows(SUBJECT_TOKEN, id);
        Map<String, Object> result = toGrantMap(rows);
        result.put("restricted", !rows.isEmpty());
        return result;
    }

    /**
     * 校验 Token 收窄授权：授权资源必须真实存在，且不能超出业务系统授权范围。
     * 两个列表均为 null 时表示继承业务系统授权，直接通过。
     */
    public void validateTokenGrantScope(String systemCode, List<String> categoryIds, List<String> processKeys) {
        if (categoryIds == null && processKeys == null) {
            return;
        }
        Set<String> categories = normalizeValues(categoryIds);
        Set<String> processes = normalizeValues(processKeys);
        if (categories.isEmpty()) {
            throw new BusinessException("Token 收窄授权请至少选择一个授权系统");
        }
        validateCategoryValues(categories);
        validateProcessValues(processes);
        validateProcessesInCategories(processes, categories);
        List<BpmResourceGrant> systemRows = listRows(SUBJECT_SYSTEM, systemCode);
        if (!systemRows.isEmpty() && !containsAll(systemRows)) {
            Set<String> systemCategories = categoriesOf(systemRows);
            Set<String> systemProcesses = processesOf(systemRows);
            if (systemCategories.isEmpty()) {
                throw new BusinessException("业务系统未配置授权系统范围，Token 仅支持继承凭证授权");
            }
            if (!systemCategories.containsAll(categories)) {
                throw new BusinessException("Token 授权范围超出业务系统授权系统范围");
            }
            if (!systemProcesses.isEmpty()) {
                for (String process : processes) {
                    if (!systemProcesses.contains(process)) {
                        throw new BusinessException("Token 授权流程模板超出业务系统授权模板范围：" + process);
                    }
                }
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveTokenGrants(String systemCode, String tokenId, List<String> categoryIds,
                                List<String> processKeys, String operator) {
        if (categoryIds == null && processKeys == null) {
            return;
        }
        validateTokenGrantScope(systemCode, categoryIds, processKeys);
        Set<String> categories = normalizeValues(categoryIds);
        Set<String> processes = normalizeValues(processKeys);
        replaceGrants(SUBJECT_TOKEN, tokenId, categories, processes, operator);
    }

    @Transactional(rollbackFor = Exception.class)
    public void copyTokenGrants(String fromTokenId, String toTokenId, String operator) {
        if (fromTokenId == null || toTokenId == null) {
            return;
        }
        List<BpmResourceGrant> rows = listRows(SUBJECT_TOKEN, fromTokenId);
        if (rows.isEmpty()) {
            return;
        }
        grantMapper.deleteBySubject(SUBJECT_TOKEN, toTokenId);
        Date now = new Date();
        for (BpmResourceGrant row : rows) {
            BpmResourceGrant copy = new BpmResourceGrant();
            copy.setId(UUID.randomUUID().toString());
            copy.setSubjectType(SUBJECT_TOKEN);
            copy.setSubjectId(toTokenId);
            copy.setGrantType(row.getGrantType());
            copy.setGrantValue(row.getGrantValue());
            copy.setCreatedBy(operator);
            copy.setCreatedAt(now);
            grantMapper.insertGrant(copy);
        }
    }

    // ---------------------------------------------------------------------
    // 运行时授权判定
    // ---------------------------------------------------------------------

    /**
     * 计算有效授权集合。返回集合包含 ALL 表示不限制；返回空集合表示明确无任何权限。
     */
    public Set<String> effectiveGrantKeys(String systemCode, String tokenId) {
        List<BpmResourceGrant> systemRows = systemCode == null
                ? Collections.<BpmResourceGrant>emptyList() : listRows(SUBJECT_SYSTEM, systemCode);
        List<BpmResourceGrant> tokenRows = tokenId == null
                ? Collections.<BpmResourceGrant>emptyList() : listRows(SUBJECT_TOKEN, tokenId);
        Set<String> result = new LinkedHashSet<String>();
        if (systemRows.isEmpty() || containsAll(systemRows)) {
            if (tokenRows.isEmpty()) {
                result.add(TYPE_ALL);
                return result;
            }
            if (containsAll(tokenRows)) {
                result.add(TYPE_ALL);
                return result;
            }
            return toKeys(tokenRows);
        }
        // 系统已配置明确授权
        if (tokenRows.isEmpty()) {
            return toKeys(systemRows);
        }
        if (containsAll(tokenRows)) {
            return toKeys(systemRows);
        }
        Set<String> systemKeys = toKeys(systemRows);
        for (String tokenKey : toKeys(tokenRows)) {
            if (systemKeys.contains(tokenKey)) {
                result.add(tokenKey);
            }
        }
        return result;
    }

    public boolean canAccess(String systemCode, String tokenId, String processKey, String categoryId) {
        return isAllowed(systemCode, tokenId, processKey, categoryId);
    }

    /**
     * Q-19 授权模型：授权系统为必选范围，流程模板为可选收窄条件。
     * <ul>
     *   <li>系统授权记录为空或 ALL：兼容旧配置，不限制；</li>
     *   <li>只配置系统（无流程模板）：允许该系统下全部流程；</li>
     *   <li>同时配置系统与流程模板：仅允许所选系统下的所选流程模板。</li>
     * </ul>
     * Token 收窄授权按同样规则再与业务系统授权取交集。
     */
    public boolean isAllowed(String systemCode, String tokenId, String processKey, String categoryId) {
        List<BpmResourceGrant> systemRows = listRows(SUBJECT_SYSTEM, systemCode);
        if (!rowsAllow(systemRows, processKey, categoryId)) {
            return false;
        }
        List<BpmResourceGrant> tokenRows = tokenId == null
                ? Collections.<BpmResourceGrant>emptyList() : listRows(SUBJECT_TOKEN, tokenId);
        return rowsAllow(tokenRows, processKey, categoryId);
    }

    private static boolean rowsAllow(List<BpmResourceGrant> rows, String processKey, String categoryId) {
        if (rows.isEmpty() || containsAll(rows)) {
            return true;
        }
        Set<String> categories = categoriesOf(rows);
        Set<String> processes = processesOf(rows);
        if (!processes.isEmpty()) {
            if (processKey == null || !processes.contains(processKey)) {
                return false;
            }
            return categories.isEmpty() || (categoryId != null && categories.contains(categoryId));
        }
        return categoryId != null && categories.contains(categoryId);
    }

    private static Set<String> categoriesOf(List<BpmResourceGrant> rows) {
        Set<String> categories = new LinkedHashSet<String>();
        for (BpmResourceGrant row : rows) {
            if (row != null && TYPE_CATEGORY.equals(row.getGrantType()) && row.getGrantValue() != null) {
                categories.add(row.getGrantValue());
            }
        }
        return categories;
    }

    private static Set<String> processesOf(List<BpmResourceGrant> rows) {
        Set<String> processes = new LinkedHashSet<String>();
        for (BpmResourceGrant row : rows) {
            if (row != null && TYPE_PROCESS.equals(row.getGrantType()) && row.getGrantValue() != null) {
                processes.add(row.getGrantValue());
            }
        }
        return processes;
    }

    private void validateProcessesInCategories(Set<String> processes, Set<String> categories) {
        if (processes == null || processes.isEmpty()) {
            return;
        }
        for (String processKey : processes) {
            String categoryId = resolveProcessCategoryId(processKey);
            if (categoryId == null) {
                throw new BusinessException("授权流程模板未归属任何系统：" + processKey);
            }
            if (!categories.contains(categoryId)) {
                throw new BusinessException("授权流程模板不属于所选授权系统：" + processKey);
            }
        }
    }

    private String resolveProcessCategoryId(String processKey) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select md.systemid as SYSTEM_ID from ACT_RE_PROCDEF p "
                        + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where p.KEY_ = ? order by p.VERSION_ desc limit 1", processKey);
        if (!rows.isEmpty()) {
            Object systemId = rows.get(0).get("SYSTEM_ID");
            if (systemId == null) {
                systemId = rows.get(0).get("systemid");
            }
            if (systemId != null) {
                return String.valueOf(systemId);
            }
        }
        List<Map<String, Object>> models = jdbcTemplate.queryForList(
                "select md.systemid as SYSTEM_ID from ACT_RE_MODEL m "
                        + "left join model_detail md on md.modelid = m.ID_ "
                        + "where m.KEY_ = ? limit 1", processKey);
        if (models.isEmpty()) {
            return null;
        }
        Object systemId = models.get(0).get("SYSTEM_ID");
        if (systemId == null) {
            systemId = models.get(0).get("systemid");
        }
        return systemId == null ? null : String.valueOf(systemId);
    }

    // ---------------------------------------------------------------------
    // 内部方法
    // ---------------------------------------------------------------------

    private void replaceGrants(String subjectType, String subjectId, Set<String> categories,
                               Set<String> processes, String operator) {
        grantMapper.deleteBySubject(subjectType, subjectId);
        Date now = new Date();
        for (String category : categories) {
            insertGrant(subjectType, subjectId, TYPE_CATEGORY, category, operator, now);
        }
        for (String process : processes) {
            insertGrant(subjectType, subjectId, TYPE_PROCESS, process, operator, now);
        }
    }

    private void insertGrant(String subjectType, String subjectId, String grantType,
                             String grantValue, String operator, Date now) {
        BpmResourceGrant grant = new BpmResourceGrant();
        grant.setId(UUID.randomUUID().toString());
        grant.setSubjectType(subjectType);
        grant.setSubjectId(subjectId);
        grant.setGrantType(grantType);
        grant.setGrantValue(grantValue);
        grant.setCreatedBy(trimToNull(operator));
        grant.setCreatedAt(now);
        grantMapper.insertGrant(grant);
    }

    private List<BpmResourceGrant> listRows(String subjectType, String subjectId) {
        if (subjectId == null) {
            return Collections.emptyList();
        }
        List<BpmResourceGrant> rows = grantMapper.listBySubject(subjectType, subjectId);
        return rows == null ? Collections.<BpmResourceGrant>emptyList() : rows;
    }

    private static boolean containsAll(List<BpmResourceGrant> rows) {
        for (BpmResourceGrant row : rows) {
            if (TYPE_ALL.equals(row.getGrantType())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> toKeys(List<BpmResourceGrant> rows) {
        Set<String> keys = new LinkedHashSet<String>();
        for (BpmResourceGrant row : rows) {
            if (row == null || row.getGrantType() == null || row.getGrantValue() == null) {
                continue;
            }
            if (TYPE_ALL.equals(row.getGrantType())) {
                continue;
            }
            keys.add(row.getGrantType() + ":" + row.getGrantValue());
        }
        return keys;
    }

    private static Map<String, Object> toGrantMap(List<BpmResourceGrant> rows) {
        List<String> categoryIds = new ArrayList<String>();
        List<String> processKeys = new ArrayList<String>();
        boolean unrestricted = rows.isEmpty();
        if (containsAll(rows)) {
            unrestricted = true;
        }
        for (BpmResourceGrant row : rows) {
            if (row == null) {
                continue;
            }
            if (TYPE_CATEGORY.equals(row.getGrantType())) {
                categoryIds.add(row.getGrantValue());
            } else if (TYPE_PROCESS.equals(row.getGrantType())) {
                processKeys.add(row.getGrantValue());
            } else if (TYPE_ALL.equals(row.getGrantType())) {
                unrestricted = true;
            }
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("categoryIds", categoryIds);
        result.put("processKeys", processKeys);
        result.put("unrestricted", unrestricted);
        return result;
    }

    private static Set<String> normalizeValues(List<String> values) {
        Set<String> result = new LinkedHashSet<String>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            String trimmed = trimToNull(value);
            if (trimmed != null) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private void validateCategoryValues(Set<String> categories) {
        for (String category : categories) {
            Integer numericId;
            try {
                numericId = Integer.valueOf(category);
            } catch (NumberFormatException e) {
                throw new BusinessException("授权系统别不存在：" + category);
            }
            Integer count = jdbcTemplate.queryForObject(
                    "select count(*) from act_system where id = ?", Integer.class, numericId);
            if (count == null || count <= 0) {
                throw new BusinessException("授权系统别不存在：" + category);
            }
        }
    }

    private void validateProcessValues(Set<String> processes) {
        for (String processKey : processes) {
            Integer count = jdbcTemplate.queryForObject(
                    "select count(*) from ACT_RE_PROCDEF where KEY_ = ?", Integer.class, processKey);
            if (count == null || count <= 0) {
                Integer modelCount = jdbcTemplate.queryForObject(
                        "select count(*) from ACT_RE_MODEL where KEY_ = ?", Integer.class, processKey);
                if (modelCount == null || modelCount <= 0) {
                    throw new BusinessException("授权流程模板不存在：" + processKey);
                }
            }
        }
    }

    private void requireSystemExists(String systemCode) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from bpm_system where system_code = ?", Integer.class, systemCode);
        if (count == null || count <= 0) {
            throw new BusinessException("业务系统不存在");
        }
    }

    private static String requireSystemCode(String systemCode) {
        return requireText(systemCode, "业务系统编码不能为空");
    }

    private static Integer parseCategoryId(String id) {
        try {
            return Integer.valueOf(requireText(id, "系统别 id 不能为空"));
        } catch (NumberFormatException e) {
            throw new BusinessException("系统别 id 非法");
        }
    }

    private static String normalizeDataStatus(String status) {
        String value = trimToNull(status);
        if (value == null) {
            return "1";
        }
        if ("ENABLED".equalsIgnoreCase(value) || "1".equals(value) || "true".equalsIgnoreCase(value)) {
            return "1";
        }
        if ("DISABLED".equalsIgnoreCase(value) || "0".equals(value) || "false".equalsIgnoreCase(value)) {
            return "0";
        }
        throw new BusinessException("系统别状态仅支持启用/停用");
    }

    private static Map<String, Object> toCategoryMap(Map<String, Object> row) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        String id = valueIgnoreCase(row, "id");
        item.put("id", id);
        item.put("sysName", valueIgnoreCase(row, "sysname"));
        item.put("sysCode", valueIgnoreCase(row, "syscode"));
        String status = valueIgnoreCase(row, "datastatus");
        item.put("status", "0".equals(status) ? "0" : "1");
        item.put("enabled", !"0".equals(status));
        return item;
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

    private static String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessException(message);
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}