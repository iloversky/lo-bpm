package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiHomeMapper;
import com.cxt.api.service.ApiHomeService;
import com.cxt.util.BusinessException;
import com.cxt.vo.HomeChartItemVo;
import com.cxt.vo.HomeCountsVo;
import com.cxt.vo.HomeSummaryVo;
import com.cxt.vo.HomeTimeoutTodoVo;
import com.cxt.vo.HomeTrendVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 首页工作台聚合服务实现（U-18）。
 *
 * <p>超时判定完全基于设计器节点「到期日期」写入的 DUE_DATE_：只有 DUE_DATE_ 非空且
 * 早于服务端当前时间才算超时；未配置到期日期的任务不进入超时列表。不建配置表、
 * 不设默认阈值（C-16 修订）。时间分桶与超时时长计算均在 Java 侧完成，
 * SQL 仅做简单比较与分组，满足 C-13 多库兼容。</p>
 *
 * <p>U-24 口径统一：超时总量、节点分布、Top5 列表改为由**同一次查询的同一份集合**
 * 派生，不再另跑一条独立 COUNT SQL。原先「COUNT 全量」与「JOIN 后列表」两条 SQL
 * 各算各的，一旦 JOIN 扇出或范围切换时序错位，就会出现「统计量与列表对不上」。
 * 现在三者恒等：counts.timeoutTotal == 节点分布加总 == 列表未截断前的条数，
 * 列表仍按 Top5 截断展示。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Service
public class ApiHomeServiceImpl implements ApiHomeService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiHomeServiceImpl.class);

    /** 仅本人范围 */
    static final String SCOPE_MINE = "mine";

    /** 全局范围（仅管理员白名单） */
    static final String SCOPE_ALL = "all";

    /** 管理员白名单环境变量 */
    static final String ADMIN_USERS_ENV = "HOME_ADMIN_USERS";

    /** 未配置白名单时本地开发默认管理员 */
    static final String DEFAULT_ADMIN_USER = "ADMIN";

    /** 列表截断条数 */
    static final int TOP_N = 5;

    /** 趋势图天数 */
    static final int TREND_DAYS = 7;

    /** 首页查询 Mapper */
    @Resource
    private ApiHomeMapper apiHomeMapper;

    @Override
    public HomeSummaryVo summary(String loginUser, String scope) {
        String user = loginUser == null ? "" : loginUser.trim();
        String actualScope = scope == null || scope.trim().isEmpty()
                ? SCOPE_MINE : scope.trim().toLowerCase();
        boolean all = SCOPE_ALL.equals(actualScope);
        if (!SCOPE_MINE.equals(actualScope) && !all) {
            throw new BusinessException("查询范围参数错误，仅支持 mine 或 all");
        }
        boolean canViewAll = isAdmin(user);
        if (all && !canViewAll) {
            throw new BusinessException("无权查看全局超时待办");
        }
        LOGGER.debug("首页聚合查询，loginUser={}，scope={}", user, actualScope);

        Date now = new Date();
        // U-24：超时总量 / 节点分布 / Top5 列表统一来自这一次查询的同一份集合，
        // 三者恒等，杜绝「统计量与列表对不上」。
        List<HomeTimeoutTodoVo> safeTimeouts = filterTimeouts(
                nonNull(apiHomeMapper.listTimeoutTodos(now, all ? null : user)), now);
        sortByOverdueHoursDesc(safeTimeouts);

        HomeCountsVo counts = new HomeCountsVo();
        counts.setTodo(apiHomeMapper.countTodo(user));
        counts.setStarted(apiHomeMapper.countStarted(user));
        counts.setApproved(apiHomeMapper.countApproved(user));
        // U-15b：待阅数接真实未阅记录（此前固定 0，首页显示「待开通」）
        counts.setReadTodo(apiHomeMapper.countReadTodo(user));
        // U-20：运行中实例数按「我发起的且未结束」统计，与我的发起口径一致，不随 scope 变化
        counts.setRunningInstances(apiHomeMapper.countRunningInstances(user));
        // U-24：超时总数 = 全量超时集合大小（与节点分布加总、列表未截断条数一致）
        counts.setTimeoutTotal(safeTimeouts.size());

        HomeSummaryVo.Charts charts = new HomeSummaryVo.Charts();
        charts.setBySystem(nonNull(apiHomeMapper.countBySystem()));
        charts.setByProcess(topByProcess(nonNull(apiHomeMapper.countByProcess())));
        charts.setTrend7d(trend7d(nonNull(apiHomeMapper.listTrendTimes())));
        // U-24：节点分布基于全量集合聚合（不再是截断后的 Top5），加总恒等于超时总数
        charts.setTimeoutByNode(groupByNode(safeTimeouts));

        HomeSummaryVo vo = new HomeSummaryVo();
        vo.setCounts(counts);
        vo.setTimeoutTodos(topTimeouts(safeTimeouts));
        vo.setCharts(charts);
        vo.setCanViewAll(canViewAll);
        vo.setScope(actualScope);
        return vo;
    }

    /** 管理员白名单判定（大小写不敏感，逗号分隔；未配置时本地默认 ADMIN） */
    static boolean isAdmin(String loginUser) {
        if (loginUser == null || loginUser.trim().isEmpty()) {
            return false;
        }
        String configured = System.getenv(ADMIN_USERS_ENV);
        if (configured == null || configured.trim().isEmpty()) {
            configured = DEFAULT_ADMIN_USER;
        }
        for (String item : configured.split(",")) {
            if (item.trim().equalsIgnoreCase(loginUser)) {
                return true;
            }
        }
        return false;
    }

    /** Mapper 返回 null 归一为空列表 */
    private static <T> List<T> nonNull(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    /**
     * 超时行过滤：只保留有到期日期且已逾期的行，并按 taskId 去重。
     *
     * <p>去重是为了防 JOIN 扇出：列表 SQL 关联了流程定义、模型、系统等表，一旦
     * ACT_RE_MODEL / model_detail 出现一对多，同一个任务会被查出多行，进而把
     * 超时总量与节点分布一起虚高。</p>
     */
    private static List<HomeTimeoutTodoVo> filterTimeouts(List<HomeTimeoutTodoVo> rows, Date now) {
        List<HomeTimeoutTodoVo> result = new ArrayList<HomeTimeoutTodoVo>();
        Set<String> seen = new HashSet<String>();
        for (HomeTimeoutTodoVo row : rows) {
            if (row == null || row.getDueDate() == null || !row.getDueDate().before(now)) {
                continue;
            }
            String taskId = row.getTaskId();
            if (taskId != null && taskId.trim().length() > 0 && !seen.add(taskId)) {
                continue;
            }
            long hours = Duration.between(row.getDueDate().toInstant(), now.toInstant()).toHours();
            row.setOverdueHours(Math.max(hours, 0L));
            result.add(row);
        }
        return result;
    }

    /** 超时行按超时时长倒序（时长越长越靠前） */
    private static void sortByOverdueHoursDesc(List<HomeTimeoutTodoVo> timeouts) {
        Collections.sort(timeouts, new Comparator<HomeTimeoutTodoVo>() {
            @Override
            public int compare(HomeTimeoutTodoVo a, HomeTimeoutTodoVo b) {
                return Long.compare(b.getOverdueHours(), a.getOverdueHours());
            }
        });
    }

    /** Top5 截断：只影响列表展示，不影响超时总量与节点分布 */
    private static List<HomeTimeoutTodoVo> topTimeouts(List<HomeTimeoutTodoVo> timeouts) {
        if (timeouts.size() <= TOP_N) {
            return new ArrayList<HomeTimeoutTodoVo>(timeouts);
        }
        return new ArrayList<HomeTimeoutTodoVo>(timeouts.subList(0, TOP_N));
    }

    /** 流程 Top5：按数量倒序取前 5 */
    private static List<HomeChartItemVo> topByProcess(List<HomeChartItemVo> rows) {
        List<HomeChartItemVo> sorted = new ArrayList<HomeChartItemVo>(rows);
        Collections.sort(sorted, new Comparator<HomeChartItemVo>() {
            @Override
            public int compare(HomeChartItemVo a, HomeChartItemVo b) {
                return Long.compare(b.getCount(), a.getCount());
            }
        });
        if (sorted.size() > TOP_N) {
            return new ArrayList<HomeChartItemVo>(sorted.subList(0, TOP_N));
        }
        return sorted;
    }

    /** 近 7 天发起/办结趋势：Java 按 LocalDate 分桶，避免方言日期函数 */
    private static List<HomeTrendVo> trend7d(List<HomeTrendVo> rawRows) {
        Map<String, HomeTrendVo> buckets = new LinkedHashMap<String, HomeTrendVo>();
        LocalDate today = LocalDate.now();
        for (int i = TREND_DAYS - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            HomeTrendVo bucket = new HomeTrendVo();
            bucket.setDate(day.toString());
            buckets.put(day.toString(), bucket);
        }
        for (HomeTrendVo row : rawRows) {
            if (row == null) {
                continue;
            }
            addToBucket(buckets, row.getStartTime(), true);
            addToBucket(buckets, row.getEndTime(), false);
        }
        return new ArrayList<HomeTrendVo>(buckets.values());
    }

    /** 把一条实例时间计入对应日期桶 */
    private static void addToBucket(Map<String, HomeTrendVo> buckets, Date time, boolean started) {
        if (time == null) {
            return;
        }
        LocalDate day = time.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        HomeTrendVo bucket = buckets.get(day.toString());
        if (bucket == null) {
            return;
        }
        if (started) {
            bucket.setStarted(bucket.getStarted() + 1);
        } else {
            bucket.setFinished(bucket.getFinished() + 1);
        }
    }

    /**
     * 超时节点分布：用**全量**超时集合按节点 + 系统聚合（U-24）。
     *
     * <p>入参必须是未截断的全量集合，这样各节点计数之和恒等于 counts.timeoutTotal，
     * 与 Top5 列表展示的条数对得上（列表被截断时，列表上方会标注「共 N 条」）。</p>
     */
    private static List<HomeChartItemVo> groupByNode(List<HomeTimeoutTodoVo> timeouts) {
        Map<String, HomeChartItemVo> groups = new LinkedHashMap<String, HomeChartItemVo>();
        for (HomeTimeoutTodoVo row : timeouts) {
            String node = row.getNodeName() == null ? "" : row.getNodeName();
            String system = row.getSystemName() == null ? "" : row.getSystemName();
            String key = node + "|" + system;
            HomeChartItemVo item = groups.get(key);
            if (item == null) {
                item = new HomeChartItemVo();
                item.setName(node);
                item.setSystemName(system);
                groups.put(key, item);
            }
            item.setCount(item.getCount() + 1);
        }
        // 按数量倒序：数量多的节点排在前面，便于快速定位高发节点
        List<HomeChartItemVo> sorted = new ArrayList<HomeChartItemVo>(groups.values());
        Collections.sort(sorted, new Comparator<HomeChartItemVo>() {
            @Override
            public int compare(HomeChartItemVo a, HomeChartItemVo b) {
                int byCount = Long.compare(b.getCount(), a.getCount());
                if (byCount != 0) {
                    return byCount;
                }
                return a.getName().compareTo(b.getName());
            }
        });
        return sorted;
    }
}
