package com.cxt.api.service;

import com.cxt.vo.ProcessDefVo;

import java.util.List;

/**
 * 可发起流程定义选项服务，供 GET /api/process-defs 使用。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiProcessDefService {

    /**
     * 查询已部署流程定义选项（每个 key 取最新版本）。
     *
     * @return 流程定义选项列表，永不为 null
     */
    List<ProcessDefVo> listProcessDefs();
}
