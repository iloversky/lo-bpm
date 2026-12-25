package com.cxt.api.mapper;

import com.cxt.vo.HomeChartItemVo;
import com.cxt.vo.HomeTimeoutTodoVo;
import com.cxt.vo.HomeTrendVo;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 首页工作台聚合查询 Mapper（U-18）。
 *
 * <p>SQL 遵循 C-13：MySQL 8 / PostgreSQL 通用写法；不使用 to_char/listagg/IFNULL/
 * 反引号/方言日期函数，分页不在本 Mapper 内做（Top5 在 Java 侧截取）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiHomeMapper {

    /** 我的待办数（与 /api/v1/flow/tasks/pending 口径一致：按登录人查活跃任务） */
    long countTodo(@Param("loginUser") String loginUser);

    /** 我的发起数（与 /api/my/started 一致：按发起人查历史实例） */
    long countStarted(@Param("loginUser") String loginUser);

    /** 我的已办数（与 /api/my/approved 一致：本人已办且节点非 First，按实例去重） */
    long countApproved(@Param("loginUser") String loginUser);

    /**
     * 我的待阅数（与 /api/my/read-todo 同口径：receiver = 登录人且未阅）。
     *
     * @param loginUser 会话登录人
     */
    long countReadTodo(@Param("loginUser") String loginUser);

    /**
     * 运行中实例数：我发起的、尚未结束的流程实例（U-20）。
     *
     * @param loginUser 发起人；全局范围传 null 表示不限发起人
     */
    long countRunningInstances(@Param("loginUser") String loginUser);

    /**
     * 超时待办：只取 DUE_DATE_ 非空且早于 now 的任务。
     *
     * <p>U-24：超时总量不再单独用 COUNT SQL 统计，而是由本查询返回的集合在 Java 侧
     * 派生（过滤 + 按 taskId 去重 + 排序），保证「超时总量 / 节点分布 / Top5 列表」
     * 三者同源同口径，不会出现统计量与列表对不上。</p>
     *
     * @param now       服务端当前时间（Java 计算，避免方言）
     * @param loginUser 本人范围时传入登录人；全局范围传 null
     */
    List<HomeTimeoutTodoVo> listTimeoutTodos(@Param("now") Date now,
                                             @Param("loginUser") String loginUser);

    /** 按业务系统统计待办/运行中/已结束数 */
    List<HomeChartItemVo> countBySystem();

    /** 按流程名统计实例数（由 Java 截取 Top5） */
    List<HomeChartItemVo> countByProcess();

    /** 近 7 日趋势原始数据：实例发起/结束时间（由 Java 分桶） */
    List<HomeTrendVo> listTrendTimes();
}
