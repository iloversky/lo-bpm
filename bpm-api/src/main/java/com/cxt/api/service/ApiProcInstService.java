package com.cxt.api.service;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ProcInstListQuery;
import com.cxt.entity.ProcInstance;

/**
 * 流程实例列表查询服务，供 GET /api/proc-insts 使用。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiProcInstService {

    /**
     * 分页查询流程实例列表。
     *
     * @param query 查询参数（含分页）
     * @return 分页结果
     */
    PageResult<ProcInstance> listProcInsts(ProcInstListQuery query);
}
