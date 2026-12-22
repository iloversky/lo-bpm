package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.service.ApiUserService;
import com.cxt.vo.ParticipantVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import java.util.List;

/**
 * 加签选人用户列表接口，GET /api/my/users。
 *
 * <p>新增接口，受现有 SessionInterceptor 保护（/api/** 不在白名单）；
 * 数据来源与登录同源（sa_user），只返回账号与展示名。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@RestController
@RequestMapping("/api")
public class ApiUserController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiUserController.class);

    /** 用户选择列表服务 */
    @Resource
    private ApiUserService apiUserService;

    /**
     * 查询可选用户列表。
     *
     * @param keyword 账号/展示名关键字，可空
     * @return 统一响应，data 为用户列表
     */
    @GetMapping("/my/users")
    public Result<List<ParticipantVo>> listUsers(
            @RequestParam(value = "keyword", required = false) String keyword) {
        LOGGER.debug("GET /api/my/users keyword={}", keyword);
        return Result.success(apiUserService.listUsers(keyword));
    }
}
