package com.cxt.api.controller;

import com.cxt.api.common.ApiParamValidator;
import com.cxt.api.common.PageResult;
import com.cxt.api.common.Result;
import com.cxt.api.dto.ProcInstListQuery;
import com.cxt.api.service.ApiProcInstService;
import com.cxt.entity.ProcInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;

/**
 * 流程实例列表 JSON 接口，GET /api/proc-insts。
 *
 * <p>新增接口，受现有 SessionInterceptor 保护（/api/** 不在白名单）；
 * 统一返回 {@code Result<PageResult<ProcInstance>>}，不解析任何 HTML。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@RestController
@RequestMapping("/api")
public class ApiProcInstController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiProcInstController.class);

    /** 流程实例列表服务 */
    @Resource
    private ApiProcInstService apiProcInstService;

    /**
     * 分页查询流程实例列表。
     *
     * @param query 查询参数（systemId/procName/busKey/submitter/status/pageNum/pageSize）
     * @return 统一响应，data 为分页结果
     */
    @GetMapping("/proc-insts")
    public Result<PageResult<ProcInstance>> listProcInsts(ProcInstListQuery query) {
        LOGGER.debug("GET /api/proc-insts，query={}", query);
        Result<PageResult<ProcInstance>> paramError = ApiParamValidator.validatePage(query);
        if (paramError != null) {
            return paramError;
        }
        return Result.success(apiProcInstService.listProcInsts(query));
    }
}
