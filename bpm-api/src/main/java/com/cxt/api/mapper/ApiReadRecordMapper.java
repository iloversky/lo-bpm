package com.cxt.api.mapper;

import com.cxt.entity.ReadRecord;
import com.cxt.vo.ReadRecordVo;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 知会阅读记录 Mapper（U-15b）。
 *
 * <p>待阅 / 已阅查询、标记已阅（幂等更新）、钩子写入与幂等判重都在这里。
 * SQL 走通用写法：不用 to_char / date_format / IFNULL / 反引号，
 * 时间格式化交前端，分页交 PageHelper(DB_DIALECT)。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public interface ApiReadRecordMapper {

    /**
     * 查询待阅列表（read_flag = N）。
     *
     * @param loginUser 会话登录人（精确匹配 receiver，忽略大小写）
     * @param busKey    业务单号（模糊匹配，可空）
     * @param ccType    知会来源类型（可空）
     * @return 待阅行列表（由 PageHelper 分页）
     */
    List<ReadRecordVo> listTodo(@Param("loginUser") String loginUser,
                               @Param("busKey") String busKey,
                               @Param("ccType") String ccType);

    /**
     * 查询已阅列表（read_flag = Y），按已阅时间倒序。
     *
     * @param loginUser 会话登录人
     * @param busKey    业务单号（模糊匹配，可空）
     * @param ccType    知会来源类型（可空）
     * @return 已阅行列表（由 PageHelper 分页）
     */
    List<ReadRecordVo> listDone(@Param("loginUser") String loginUser,
                               @Param("busKey") String busKey,
                               @Param("ccType") String ccType);

    /**
     * 统计未阅条数（首页「我的待阅」KPI 用）。
     *
     * @param loginUser 会话登录人
     * @return 未阅条数
     */
    long countTodo(@Param("loginUser") String loginUser);

    /**
     * 判重：同一实例同一节点对同一人是否已有记录（钩子幂等）。
     *
     * @param procInstId 流程实例 id
     * @param nodeId     节点 id
     * @param receiver   接收人登录名
     * @return 已存在条数（0 或 1）
     */
    int countByUniqueKey(@Param("procInstId") String procInstId,
                         @Param("nodeId") String nodeId,
                         @Param("receiver") String receiver);

    /**
     * 写入一条阅读记录（钩子调用）。
     *
     * @param record 阅读记录
     * @return 影响行数
     */
    int insertReadRecord(ReadRecord record);

    /**
     * 标记已阅：只更新本人、且当前仍未阅的记录（幂等）。
     *
     * @param loginUser 会话登录人（限定 receiver，防越权）
     * @param ids       阅读记录 id 列表（非空，由 Service 校验）
     * @param readTime  已阅时间（Java 传入，避免方言日期函数）
     * @return 实际更新行数
     */
    int markRead(@Param("loginUser") String loginUser,
                 @Param("ids") List<String> ids,
                 @Param("readTime") Date readTime);
}
