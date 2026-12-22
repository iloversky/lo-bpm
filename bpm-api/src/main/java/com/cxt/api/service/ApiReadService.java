package com.cxt.api.service;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ReadQuery;
import com.cxt.vo.ReadRecordVo;

import java.util.List;

/**
 * 待阅 / 已阅服务（U-15b）。
 *
 * <p>登录人由会话传入，不信任前端；列表走 PageHelper 分页，
 * 标记已阅只更新本人未阅记录（幂等）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public interface ApiReadService {

    /**
     * 分页查询当前登录人的待阅（未阅）记录。
     *
     * @param loginUser 会话登录人
     * @param query     查询参数（busKey/ccType/pageNum/pageSize）
     * @return 分页结果
     */
    PageResult<ReadRecordVo> listTodo(String loginUser, ReadQuery query);

    /**
     * 分页查询当前登录人的已阅记录。
     *
     * @param loginUser 会话登录人
     * @param query     查询参数（busKey/ccType/pageNum/pageSize）
     * @return 分页结果
     */
    PageResult<ReadRecordVo> listDone(String loginUser, ReadQuery query);

    /**
     * 标记已阅：单条与批量共用，只更新本人仍未阅的记录。
     *
     * @param loginUser 会话登录人
     * @param ids       阅读记录 id 列表（空值/空白项在实现里剔除）
     * @return 实际更新条数（重复标记返回 0，不报错）
     */
    int markRead(String loginUser, List<String> ids);
}
