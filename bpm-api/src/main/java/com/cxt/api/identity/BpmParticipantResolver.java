package com.cxt.api.identity;

import com.cxt.api.service.BpmIdentityConfigService;
import com.cxt.api.service.BpmIdentityLogService;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.entity.BpmIdentityResolveLog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * B-02 参与者解析管线。
 *
 * <p>流程：解析类型 → 参数校验 → 缓存 → 熔断判断 → 外部接口 → 去重 → 空结果策略 → 审计。
 * 外部调用不开启数据库事务，超时 / 熔断 / 失败按空审批人策略降级，不阻塞主流程事务。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
public class BpmParticipantResolver {

    public enum ResolveType {
        USER, ROLE, DEPT_LEADER, ORG_LEADER, INITIATOR_LEADER, EXPRESSION, CUSTOM
    }

    private final BpmIdentityProvider provider;
    private final BpmIdentityConfigService configService;
    private final BpmIdentityLogService logService;

    @Autowired(required = false)
    private List<BpmCustomParticipantParser> customParsers;

    private final Map<String, RuntimeHolder> runtimes = new ConcurrentHashMap<String, RuntimeHolder>();

    @Autowired
    public BpmParticipantResolver(BpmIdentityProvider provider,
                                  BpmIdentityConfigService configService,
                                  BpmIdentityLogService logService) {
        this.provider = provider;
        this.configService = configService;
        this.logService = logService;
    }

    public void setCustomParsers(List<BpmCustomParticipantParser> customParsers) {
        this.customParsers = customParsers;
    }

    /** 清理指定业务系统的本地缓存与熔断状态（配置变更 / 运维刷新时调用）。 */
    public void invalidate(String systemCode) {
        if (systemCode == null) {
            runtimes.clear();
            return;
        }
        RuntimeHolder holder = runtimes.remove(systemCode.trim());
        if (holder != null) {
            holder.cache.invalidateAll();
        }
    }

    public ParticipantResolveResult resolve(String systemCode, ParticipantResolveRequest request) {
        long start = System.currentTimeMillis();
        ParticipantResolveResult result = new ParticipantResolveResult();
        BattleLog battle = new BattleLog();
        battle.systemCode = systemCode;
        battle.expression = request == null ? null : request.expression;
        try {
            if (systemCode == null || systemCode.trim().isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "systemCode 不能为空");
            }
            if (request == null || request.expression == null || request.expression.trim().isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "expression 不能为空");
            }
            BpmIdentityConfig config = configService.resolveConfig(systemCode);
            RuntimeHolder rt = runtime(systemCode, config);
            List<Task> tasks = parseTasks(request);
            result.expression = request.expression;
            result.resolveType = tasks.isEmpty() ? ResolveType.EXPRESSION.name() : tasks.get(0).type.name();
            battle.resolveType = result.resolveType;
            battle.emptyPolicy = effectivePolicy(request, config);
            boolean allHit = !tasks.isEmpty();
            for (Task task : tasks) {
                String key = cacheKey(systemCode, task, request);
                Object cached = rt.cache.getPositive(key);
                if (cached != null) {
                    result.users.addAll(copyUsers(cached));
                    continue;
                }
                allHit = false;
                if (rt.cache.isNegative(key)) {
                    return degrade(rt, battle, result, start, request, config,
                            BpmIdentityException.CODE_CIRCUIT_OPEN, "命中失败负缓存，外部身份接口短时不可用");
                }
                if (!rt.breaker.allowRequest()) {
                    return degrade(rt, battle, result, start, request, config,
                            BpmIdentityException.CODE_CIRCUIT_OPEN, "外部身份接口熔断中");
                }
                try {
                    List<BpmIdentityModels.User> users = execute(systemCode, task, request, config);
                    users = dedupe(users);
                    rt.breaker.recordSuccess();
                    rt.cache.putPositive(key, new ArrayList<BpmIdentityModels.User>(users));
                    result.users.addAll(users);
                } catch (BpmIdentityException e) {
                    rt.breaker.recordFailure();
                    rt.cache.putNegative(key);
                    return degrade(rt, battle, result, start, request, config, e.getCode(), e.getMessage());
                } catch (RuntimeException e) {
                    rt.breaker.recordFailure();
                    rt.cache.putNegative(key);
                    return degrade(rt, battle, result, start, request, config,
                            BpmIdentityException.CODE_REMOTE_ERROR, "外部身份接口调用异常：" + e.getMessage());
                }
            }
            result.users = dedupe(result.users);
            result.cacheHit = allHit;
            battle.cacheHit = allHit;
            if (result.users.isEmpty()) {
                applyEmptyPolicy(result, battle, request, config);
            }
            result.durationMs = System.currentTimeMillis() - start;
            battle.success = true;
            battle.resultCount = result.users.size();
            battle.durationMs = result.durationMs;
            writeLog(battle);
            return result;
        } catch (BpmIdentityException e) {
            result.durationMs = System.currentTimeMillis() - start;
            battle.success = false;
            battle.errorMessage = e.getMessage();
            battle.durationMs = result.durationMs;
            battle.resultCount = result.users == null ? 0 : result.users.size();
            writeLog(battle);
            throw e;
        } catch (RuntimeException e) {
            result.durationMs = System.currentTimeMillis() - start;
            battle.success = false;
            battle.errorMessage = e.getMessage();
            battle.durationMs = result.durationMs;
            writeLog(battle);
            throw e;
        }
    }

    private ParticipantResolveResult degrade(RuntimeHolder rt, BattleLog battle, ParticipantResolveResult result,
                                             long start, ParticipantResolveRequest request, BpmIdentityConfig config,
                                             int code, String message) {
        result.degraded = Boolean.TRUE;
        result.message = message;
        battle.degraded = true;
        battle.errorMessage = message;
        String policy = effectivePolicy(request, config);
        if (BpmIdentityConstants.EMPTY_FAIL.equals(policy)) {
            throw new BpmIdentityException(code,
                    "参与者解析失败（空审批人策略 FAIL）：" + message);
        }
        result.emptyPolicy = policy;
        if (BpmIdentityConstants.EMPTY_ADMIN_FALLBACK.equals(policy)) {
            BpmIdentityModels.User admin = fallbackAdmin(request, config);
            List<BpmIdentityModels.User> list = new ArrayList<BpmIdentityModels.User>();
            list.add(admin);
            result.users = list;
            result.autoPass = Boolean.FALSE;
            result.message = message + "；已使用管理员兜底 " + admin.userId;
        } else {
            result.users = new ArrayList<BpmIdentityModels.User>();
            result.autoPass = Boolean.TRUE;
            result.message = message + "；AUTO_PASS 自动通过";
        }
        result.durationMs = System.currentTimeMillis() - start;
        battle.success = true;
        battle.resultCount = result.users.size();
        battle.durationMs = result.durationMs;
        writeLog(battle);
        return result;
    }

    private void applyEmptyPolicy(ParticipantResolveResult result, BattleLog battle,
                                  ParticipantResolveRequest request, BpmIdentityConfig config) {
        String policy = effectivePolicy(request, config);
        result.emptyPolicy = policy;
        battle.emptyPolicy = policy;
        if (BpmIdentityConstants.EMPTY_FAIL.equals(policy)) {
            throw new BpmIdentityException(BpmIdentityException.CODE_EMPTY, "未解析到任何审批人");
        }
        if (BpmIdentityConstants.EMPTY_AUTO_PASS.equals(policy)) {
            result.autoPass = Boolean.TRUE;
            result.message = "未解析到审批人，按 AUTO_PASS 自动通过";
            return;
        }
        BpmIdentityModels.User admin = fallbackAdmin(request, config);
        List<BpmIdentityModels.User> list = new ArrayList<BpmIdentityModels.User>();
        list.add(admin);
        result.users = list;
        result.message = "未解析到审批人，使用管理员兜底 " + admin.userId;
    }

    private BpmIdentityModels.User fallbackAdmin(ParticipantResolveRequest request, BpmIdentityConfig config) {
        String admin = request != null && request.fallbackAdmin != null && !request.fallbackAdmin.trim().isEmpty()
                ? request.fallbackAdmin.trim() : config.getFallbackAdmin();
        if (admin == null || admin.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_CONFIG_ERROR,
                    "空审批人策略为 ADMIN_FALLBACK 但未配置 fallbackAdmin");
        }
        admin = admin.trim();
        return new BpmIdentityModels.User(admin, admin, admin);
    }

    private String effectivePolicy(ParticipantResolveRequest request, BpmIdentityConfig config) {
        String policy = request != null && request.emptyPolicy != null && !request.emptyPolicy.trim().isEmpty()
                ? request.emptyPolicy : config.getEmptyPolicy();
        return BpmIdentityConstants.normalizeEmptyPolicy(policy);
    }

    private RuntimeHolder runtime(String systemCode, BpmIdentityConfig config) {
        RuntimeHolder holder = runtimes.get(systemCode);
        int version = config.getVersion() == null ? 0 : config.getVersion();
        String fingerprint = config.getBaseUrl() + "|" + config.getPathsJson() + "|" + config.getAuthType() + "|" + version;
        if (holder == null || !fingerprint.equals(holder.fingerprint)) {
            synchronized (this) {
                holder = runtimes.get(systemCode);
                if (holder == null || !fingerprint.equals(holder.fingerprint)) {
                    if (holder != null) {
                        holder.cache.invalidateAll();
                    }
                    holder = new RuntimeHolder(fingerprint,
                            new BpmIdentityCache(config.intValue(config.getCacheTtlSeconds(), 60),
                                    config.intValue(config.getCacheMaxSize(), 10000),
                                    config.intValue(config.getNegativeCacheSeconds(), 5)),
                            new BpmCircuitBreaker(config.intValue(config.getFailureThreshold(), 3),
                                    config.intValue(config.getOpenDurationSeconds(), 30)));
                    runtimes.put(systemCode, holder);
                }
            }
        }
        return holder;
    }

    private List<BpmIdentityModels.User> execute(String systemCode, Task task, ParticipantResolveRequest request,
                                                 BpmIdentityConfig config) {
        switch (task.type) {
            case USER:
                BpmIdentityModels.User user = provider.getUser(systemCode, task.param);
                List<BpmIdentityModels.User> single = new ArrayList<BpmIdentityModels.User>();
                if (user != null) {
                    single.add(user);
                }
                return single;
            case ROLE: {
                BpmIdentityModels.RoleUsersQuery q = new BpmIdentityModels.RoleUsersQuery();
                q.roleCode = task.param;
                q.pageSize = 1000;
                return provider.queryRoleUsers(systemCode, q).records;
            }
            case DEPT_LEADER: {
                BpmIdentityModels.UserLeadersQuery q = new BpmIdentityModels.UserLeadersQuery();
                q.userId = task.param;
                q.level = task.level;
                return provider.queryUserLeaders(systemCode, q);
            }
            case ORG_LEADER: {
                BpmIdentityModels.OrgLeadersQuery q = new BpmIdentityModels.OrgLeadersQuery();
                q.orgId = task.param;
                q.level = task.level;
                return provider.queryOrgLeaders(systemCode, q);
            }
            case INITIATOR_LEADER: {
                BpmIdentityModels.UserLeadersQuery q = new BpmIdentityModels.UserLeadersQuery();
                q.userId = request.initiator;
                q.level = task.level;
                return provider.queryUserLeaders(systemCode, q);
            }
            case CUSTOM:
                return executeCustom(systemCode, task, request);
            default:
                return new ArrayList<BpmIdentityModels.User>();
        }
    }

    private List<BpmIdentityModels.User> executeCustom(String systemCode, Task task, ParticipantResolveRequest request) {
        if (CollectionUtils.isEmpty(customParsers)) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION,
                    "未找到自定义参与者解析器：" + task.customName);
        }
        for (BpmCustomParticipantParser parser : customParsers) {
            if (parser != null && task.customName.equals(parser.name())) {
                List<BpmIdentityModels.User> users = parser.resolve(systemCode, task.param, request);
                return users == null ? new ArrayList<BpmIdentityModels.User>() : users;
            }
        }
        throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION,
                "未找到自定义参与者解析器：" + task.customName);
    }

    private List<Task> parseTasks(ParticipantResolveRequest request) {
        String expr = request.expression.trim();
        List<Task> tasks = new ArrayList<Task>();
        if (expr.startsWith("${") && expr.endsWith("}")) {
            String variable = expr.substring(2, expr.length() - 1).trim();
            if (variable.isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "表达式变量名为空");
            }
            Object value;
            if ("initiator".equals(variable)) {
                value = request.initiator;
            } else {
                value = request.variables == null ? null : request.variables.get(variable);
            }
            if (value == null) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION,
                        "表达式变量未提供：" + variable);
            }
            List<String> items = toItems(value);
            for (String item : items) {
                if (item.isEmpty()) {
                    continue;
                }
                if (looksLikeTypedExpression(item)) {
                    tasks.addAll(parseSingle(item, request));
                } else {
                    tasks.add(new Task(ResolveType.USER, item, 1, null));
                }
            }
            return tasks;
        }
        tasks.addAll(parseSingle(expr, request));
        return tasks;
    }

    private List<String> toItems(Object value) {
        List<String> items = new ArrayList<String>();
        if (value instanceof Collection) {
            for (Object item : (Collection<?>) value) {
                if (item != null) {
                    items.add(String.valueOf(item).trim());
                }
            }
        } else if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                Object item = Array.get(value, i);
                if (item != null) {
                    items.add(String.valueOf(item).trim());
                }
            }
        } else {
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                for (String part : text.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        items.add(trimmed);
                    }
                }
            }
        }
        return items;
    }

    private boolean looksLikeTypedExpression(String item) {
        int idx = item.indexOf(':');
        if (idx <= 0) {
            return false;
        }
        String prefix = item.substring(0, idx).toUpperCase();
        return "USER".equals(prefix) || "ROLE".equals(prefix) || "DEPTLEADER".equals(prefix)
                || "ORGLEADER".equals(prefix) || "INITIATORLEADER".equals(prefix)
                || "EXPRESSION".equals(prefix) || "CUSTOM".equals(prefix);
    }

    private List<Task> parseSingle(String expression, ParticipantResolveRequest request) {
        String expr = expression.trim();
        int idx = expr.indexOf(':');
        String rawType = idx < 0 ? expr : expr.substring(0, idx);
        String param = idx < 0 ? "" : expr.substring(idx + 1).trim();
        String typeKey = rawType.trim().toUpperCase();
        ResolveType type;
        if ("USER".equals(typeKey)) {
            type = ResolveType.USER;
        } else if ("ROLE".equals(typeKey)) {
            type = ResolveType.ROLE;
        } else if ("DEPTLEADER".equals(typeKey)) {
            type = ResolveType.DEPT_LEADER;
        } else if ("ORGLEADER".equals(typeKey)) {
            type = ResolveType.ORG_LEADER;
        } else if ("INITIATORLEADER".equals(typeKey)) {
            type = ResolveType.INITIATOR_LEADER;
        } else if ("CUSTOM".equals(typeKey)) {
            type = ResolveType.CUSTOM;
        } else {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION,
                    "不支持的参与者表达式：" + expression);
        }
        List<Task> tasks = new ArrayList<Task>();
        if (type == ResolveType.USER) {
            if (param.isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "user 表达式缺少人员 ID");
            }
            for (String part : param.split(",")) {
                String id = part.trim();
                if (!id.isEmpty()) {
                    tasks.add(new Task(ResolveType.USER, id, 1, null));
                }
            }
            if (tasks.isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "user 表达式缺少人员 ID");
            }
            return tasks;
        }
        if (type == ResolveType.ROLE) {
            if (param.isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "role 表达式缺少角色编码");
            }
            tasks.add(new Task(ResolveType.ROLE, param, 1, null));
            return tasks;
        }
        if (type == ResolveType.DEPT_LEADER) {
            String[] parts = splitParamAndLevel(param, "deptLeader");
            tasks.add(new Task(ResolveType.DEPT_LEADER, parts[0], parseLevel(parts[1]), null));
            return tasks;
        }
        if (type == ResolveType.ORG_LEADER) {
            String[] parts = splitParamAndLevel(param, "orgLeader");
            tasks.add(new Task(ResolveType.ORG_LEADER, parts[0], parseLevel(parts[1]), null));
            return tasks;
        }
        if (type == ResolveType.INITIATOR_LEADER) {
            if (request.initiator == null || request.initiator.trim().isEmpty()) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION,
                        "initiatorLeader 需要提供 initiator");
            }
            tasks.add(new Task(ResolveType.INITIATOR_LEADER, request.initiator.trim(),
                    parseLevel(param), null));
            return tasks;
        }
        int customIdx = param.indexOf(':');
        String name = customIdx < 0 ? param : param.substring(0, customIdx);
        String customParam = customIdx < 0 ? "" : param.substring(customIdx + 1);
        if (name.trim().isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "custom 表达式缺少解析器名称");
        }
        tasks.add(new Task(ResolveType.CUSTOM, customParam.trim(), 1, name.trim()));
        return tasks;
    }

    private String[] splitParamAndLevel(String param, String type) {
        if (param.isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, type + " 表达式缺少参数");
        }
        int idx = param.indexOf(':');
        if (idx < 0) {
            return new String[]{param.trim(), null};
        }
        String id = param.substring(0, idx).trim();
        if (id.isEmpty()) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, type + " 表达式缺少参数");
        }
        return new String[]{id, param.substring(idx + 1).trim()};
    }

    private int parseLevel(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 1;
        }
        try {
            int level = Integer.parseInt(text.trim());
            if (level <= 0) {
                throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "领导层级必须为正整数");
            }
            return level;
        } catch (NumberFormatException e) {
            throw new BpmIdentityException(BpmIdentityException.CODE_INVALID_EXPRESSION, "领导层级格式非法：" + text);
        }
    }

    private String cacheKey(String systemCode, Task task, ParticipantResolveRequest request) {
        String base = systemCode + "|" + task.type.name() + "|" + task.param + "|" + task.level;
        if (task.type == ResolveType.INITIATOR_LEADER) {
            base += "|" + request.initiator;
        }
        if (task.type == ResolveType.CUSTOM) {
            base += "|" + task.customName;
        }
        return base;
    }

    private List<BpmIdentityModels.User> dedupe(List<BpmIdentityModels.User> users) {
        Map<String, BpmIdentityModels.User> unique = new LinkedHashMap<String, BpmIdentityModels.User>();
        if (users == null) {
            return new ArrayList<BpmIdentityModels.User>();
        }
        for (BpmIdentityModels.User user : users) {
            if (user == null) {
                continue;
            }
            if (Boolean.FALSE.equals(user.active)) {
                continue;
            }
            String key = user.userId != null && !user.userId.trim().isEmpty()
                    ? user.userId.trim() : user.userName;
            if (key == null || key.trim().isEmpty()) {
                continue;
            }
            if (user.userId == null || user.userId.trim().isEmpty()) {
                user.userId = key;
            }
            if (user.userName == null || user.userName.trim().isEmpty()) {
                user.userName = key;
            }
            if (user.displayName == null || user.displayName.trim().isEmpty()) {
                user.displayName = user.userName;
            }
            if (!unique.containsKey(user.userId)) {
                unique.put(user.userId, user);
            }
        }
        return new ArrayList<BpmIdentityModels.User>(unique.values());
    }

    @SuppressWarnings("unchecked")
    private List<BpmIdentityModels.User> copyUsers(Object cached) {
        if (cached instanceof List) {
            return new ArrayList<BpmIdentityModels.User>((List<BpmIdentityModels.User>) cached);
        }
        return new ArrayList<BpmIdentityModels.User>();
    }

    private void writeLog(BattleLog battle) {
        try {
            BpmIdentityResolveLog log = new BpmIdentityResolveLog();
            log.setId(UUID.randomUUID().toString());
            log.setSystemCode(battle.systemCode);
            log.setExpression(truncate(battle.expression, 500));
            log.setResolveType(battle.resolveType == null ? ResolveType.EXPRESSION.name() : battle.resolveType);
            log.setSuccess(battle.success ? 1 : 0);
            log.setDegraded(battle.degraded ? 1 : 0);
            log.setCacheHit(battle.cacheHit ? 1 : 0);
            log.setResultCount(battle.resultCount);
            log.setDurationMs(battle.durationMs);
            log.setEmptyPolicy(battle.emptyPolicy);
            log.setErrorMessage(truncate(battle.errorMessage, 950));
            log.setCreatedAt(new java.util.Date());
            logService.record(log);
        } catch (Exception ignored) {
            // 审计日志不得影响主流程
        }
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static final class Task {
        private final ResolveType type;
        private final String param;
        private final int level;
        private final String customName;

        private Task(ResolveType type, String param, int level, String customName) {
            this.type = type;
            this.param = param;
            this.level = level;
            this.customName = customName;
        }
    }

    private static final class RuntimeHolder {
        private final String fingerprint;
        private final BpmIdentityCache cache;
        private final BpmCircuitBreaker breaker;

        private RuntimeHolder(String fingerprint, BpmIdentityCache cache, BpmCircuitBreaker breaker) {
            this.fingerprint = fingerprint;
            this.cache = cache;
            this.breaker = breaker;
        }
    }

    private static final class BattleLog {
        private String systemCode;
        private String expression;
        private String resolveType;
        private boolean success;
        private boolean degraded;
        private boolean cacheHit;
        private int resultCount;
        private long durationMs;
        private String emptyPolicy;
        private String errorMessage;
    }
}