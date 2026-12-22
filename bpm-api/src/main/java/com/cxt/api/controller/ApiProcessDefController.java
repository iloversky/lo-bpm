package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.service.ApiProcessDefService;
import com.cxt.vo.ProcessDefVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import java.util.List;

/**
 * 可发起流程定义选项接口，GET /api/process-defs。
 *
 * <p>新增只读接口，受现有 SessionInterceptor 保护；返回已部署流程定义的最小字段，
 * 前端「启动流程」下拉用 {@code key} 直接调存量 startProc。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@RestController
@RequestMapping("/api")
public class ApiProcessDefController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiProcessDefController.class);

    /** 流程定义选项服务 */
    @Resource
    private ApiProcessDefService apiProcessDefService;

    /**
     * 查询已部署流程定义选项。
     *
     * @return 统一响应，data 为流程定义选项列表
     */
    @GetMapping("/process-defs")
    public Result<List<ProcessDefVo>> listProcessDefs() {
        LOGGER.debug("GET /api/process-defs");
        try {
            return Result.success(apiProcessDefService.listProcessDefs());
        } catch (Exception e) {
            LOGGER.error("查询可发起流程定义失败", e);
            String message = e.getMessage() == null || e.getMessage().trim().isEmpty()
                    ? "查询可发起流程定义失败" : e.getMessage();
            return Result.fail(ResultCodeEnum.BIZ_ERROR, message);
        }
    }
}
