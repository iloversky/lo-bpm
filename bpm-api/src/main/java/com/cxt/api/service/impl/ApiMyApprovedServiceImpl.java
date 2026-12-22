package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyApprovedQuery;
import com.cxt.api.mapper.ApiMyApprovedMapper;
import com.cxt.api.service.ApiMyApprovedService;
import com.cxt.vo.ApprovedVo;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 我的已办查询服务实现（U-09）。
 *
 * <p>登录人固定取会话值并 trim；Mapper 返回 null 归一为空列表；
 * 分页使用 PageHelper，方言由 DB_DIALECT 决定。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Service
public class ApiMyApprovedServiceImpl implements ApiMyApprovedService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiMyApprovedServiceImpl.class);

    /** 我的已办查询 Mapper */
    @Resource
    private ApiMyApprovedMapper apiMyApprovedMapper;

    @Override
    public PageResult<ApprovedVo> listApproved(String loginUser, MyApprovedQuery query) {
        String user = loginUser == null ? "" : loginUser.trim();
        MyApprovedQuery actual = query == null ? new MyApprovedQuery() : query;
        String busKey = actual.getBusKey() == null ? null : actual.getBusKey().trim();
        LOGGER.debug("进入我的已办列表查询，loginUser={}，query={}", user, actual);

        PageHelper.startPage(actual.getPageNum(), actual.getPageSize());
        List<ApprovedVo> rows = apiMyApprovedMapper.listApproved(user, actual.getStatus(), busKey);
        if (rows == null) {
            rows = new ArrayList<ApprovedVo>();
        }
        PageInfo<ApprovedVo> pageInfo = new PageInfo<ApprovedVo>(rows);
        PageResult<ApprovedVo> result = new PageResult<ApprovedVo>(pageInfo.getList(), pageInfo.getTotal(),
                pageInfo.getPageNum(), pageInfo.getPageSize());
        LOGGER.debug("结束我的已办列表查询，total={}", pageInfo.getTotal());
        return result;
    }
}
