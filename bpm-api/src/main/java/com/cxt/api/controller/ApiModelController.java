package com.cxt.api.controller;

import com.cxt.api.common.ApiParamValidator;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.dto.ModelListQuery;
import com.cxt.api.service.ApiModelService;
import com.cxt.vo.ModelVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;

/**
 * 流程定义列表 JSON 接口，GET /api/models。
 *
 * <p>新增接口，受现有 SessionInterceptor 保护（/api/** 不在白名单）；
 * 统一返回 {@code Result<PageResult<ModelVo>>}，不解析任何 HTML。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@RestController
@RequestMapping("/api")
public class ApiModelController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiModelController.class);

    /** 流程定义列表服务 */
    @Resource
    private ApiModelService apiModelService;

    /**
     * 分页查询流程定义列表。
     *
     * @param query 查询参数（systemId/modelName/deployStatus/pageNum/pageSize）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/models")
    public Result<PageResult<ModelVo>> listModels(ModelListQuery query) {
        LOGGER.debug("GET /api/models，query={}", query);
        Result<PageResult<ModelVo>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        return Result.success(apiModelService.listModels(query));
    }
}
