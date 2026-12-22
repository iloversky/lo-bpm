package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.service.ApiSystemService;
import com.cxt.entity.SystemType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import java.util.List;

/**
 * 系统别字典 JSON 接口，GET /api/systems。
 *
 * <p>新增接口，受现有 SessionInterceptor 保护（/api/** 不在白名单）；
 * 统一返回 {@code Result<List<SystemType>>}，供前端下拉统一加载与缓存。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@RestController
@RequestMapping("/api")
public class ApiSystemController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiSystemController.class);

    /** 系统别字典服务 */
    @Resource
    private ApiSystemService apiSystemService;

    /**
     * 查询全部系统别字典。
     *
     * @return 统一响应，data 为系统别列表
     */
    @GetMapping("/systems")
    public Result<List<SystemType>> listSystems() {
        LOGGER.debug("GET /api/systems");
        return Result.success(apiSystemService.listSystems());
    }
}
