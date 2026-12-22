package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ProcInstListQuery;
import com.cxt.api.mapper.ApiProcInstMapper;
import com.cxt.api.service.ApiProcInstService;
import com.cxt.entity.ProcInstance;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 流程实例列表查询服务实现。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@Service
public class ApiProcInstServiceImpl implements ApiProcInstService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiProcInstServiceImpl.class);

    /** 流程实例查询 Mapper */
    @Resource
    private ApiProcInstMapper apiProcInstMapper;

    @Override
    public PageResult<ProcInstance> listProcInsts(ProcInstListQuery query) {
        LOGGER.debug("进入流程实例列表查询，query={}", query);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        List<ProcInstance> instList = apiProcInstMapper.listProcInsts(query.getSystemId(), query.getProcName(),
                query.getBusKey(), query.getSubmitter(), query.getStatus());
        if (instList == null) {
            instList = new ArrayList<ProcInstance>();
        }
        PageInfo<ProcInstance> pageInfo = new PageInfo<ProcInstance>(instList);
        PageResult<ProcInstance> result = new PageResult<ProcInstance>(pageInfo.getList(), pageInfo.getTotal(),
                pageInfo.getPageNum(), pageInfo.getPageSize());
        LOGGER.debug("结束流程实例列表查询，total={}", pageInfo.getTotal());
        return result;
    }
}
