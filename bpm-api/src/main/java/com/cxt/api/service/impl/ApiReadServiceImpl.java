package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ReadQuery;
import com.cxt.api.mapper.ApiReadRecordMapper;
import com.cxt.api.service.ApiReadService;
import com.cxt.util.BusinessException;
import com.cxt.vo.ReadRecordVo;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 待阅 / 已阅服务实现（U-15b）。
 *
 * <p>实现口径：登录人取会话值并 trim（空登录名不可能走到这里，Controller 已拦）；
 * Mapper 返回 null 归一为空列表；单次批量标记上限 200 条，与分页上限一致；
 * id 去空白、去重后再更新，重复标记幂等返回 0。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@Service
public class ApiReadServiceImpl implements ApiReadService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiReadServiceImpl.class);

    /** 单次批量标记上限（与 PageParam.MAX_PAGE_SIZE 对齐，防止超长 in 语句） */
    public static final int MAX_MARK_SIZE = 200;

    /** 单个 id 最大长度（对齐表字段 varchar(64)） */
    private static final int MAX_ID_LENGTH = 64;

    /** 阅读记录 Mapper */
    @Resource
    private ApiReadRecordMapper apiReadRecordMapper;

    @Override
    public PageResult<ReadRecordVo> listTodo(String loginUser, ReadQuery query) {
        String user = loginUser == null ? "" : loginUser.trim();
        ReadQuery actual = query == null ? new ReadQuery() : query;
        LOGGER.debug("进入待阅列表查询，loginUser={}，query={}", user, actual);

        PageHelper.startPage(actual.getPageNum(), actual.getPageSize());
        List<ReadRecordVo> rows = apiReadRecordMapper.listTodo(user,
                trimToNull(actual.getBusKey()), trimToNull(actual.getCcType()));
        return toPageResult(rows);
    }

    @Override
    public PageResult<ReadRecordVo> listDone(String loginUser, ReadQuery query) {
        String user = loginUser == null ? "" : loginUser.trim();
        ReadQuery actual = query == null ? new ReadQuery() : query;
        LOGGER.debug("进入已阅列表查询，loginUser={}，query={}", user, actual);

        PageHelper.startPage(actual.getPageNum(), actual.getPageSize());
        List<ReadRecordVo> rows = apiReadRecordMapper.listDone(user,
                trimToNull(actual.getBusKey()), trimToNull(actual.getCcType()));
        return toPageResult(rows);
    }

    @Override
    public int markRead(String loginUser, List<String> ids) {
        String user = loginUser == null ? "" : loginUser.trim();
        List<String> validIds = normalizeIds(ids);
        if (validIds.isEmpty()) {
            throw new BusinessException("请选择要标记已阅的记录");
        }
        if (validIds.size() > MAX_MARK_SIZE) {
            throw new BusinessException("单次最多标记 " + MAX_MARK_SIZE + " 条待阅记录");
        }
        Date now = new Date();
        int updated = apiReadRecordMapper.markRead(user, validIds, now);
        LOGGER.debug("标记已阅完成，loginUser={}，请求={} 条，实际更新={} 条", user, validIds.size(), updated);
        return updated;
    }

    /**
     * id 归一：去空白、丢空值、去重（保序），并校验长度。
     *
     * @param ids 原始 id 列表
     * @return 归一后的 id 列表（可能为空）
     */
    List<String> normalizeIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<String>();
        }
        Set<String> unique = new LinkedHashSet<String>();
        for (String id : ids) {
            if (id == null) {
                continue;
            }
            String trimmed = id.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.length() > MAX_ID_LENGTH) {
                throw new BusinessException("待阅记录 id 超过长度上限");
            }
            unique.add(trimmed);
        }
        return new ArrayList<String>(unique);
    }

    /**
     * Mapper 行列表 → 统一分页结果。
     *
     * @param rows Mapper 返回行（可为 null）
     * @return 分页结果
     */
    private PageResult<ReadRecordVo> toPageResult(List<ReadRecordVo> rows) {
        List<ReadRecordVo> safeRows = rows == null ? new ArrayList<ReadRecordVo>() : rows;
        PageInfo<ReadRecordVo> pageInfo = new PageInfo<ReadRecordVo>(safeRows);
        return new PageResult<ReadRecordVo>(pageInfo.getList(), pageInfo.getTotal(),
                pageInfo.getPageNum(), pageInfo.getPageSize());
    }

    /**
     * 空串归一为 null，避免 SQL 里 like '%%' 全表扫。
     *
     * @param value 原始值
     * @return 去空白后的值或 null
     */
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
