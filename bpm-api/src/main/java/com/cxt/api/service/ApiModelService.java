package com.cxt.api.service;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ModelListQuery;
import com.cxt.vo.ModelVo;

/**
 * 流程定义列表查询服务，供 GET /api/models 使用。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiModelService {

    /**
     * 分页查询流程定义列表。
     *
     * @param query 查询参数（含分页）
     * @return 分页结果
     */
    PageResult<ModelVo> listModels(ModelListQuery query);
}
