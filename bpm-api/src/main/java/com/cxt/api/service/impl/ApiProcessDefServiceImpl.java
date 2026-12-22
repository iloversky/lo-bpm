package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiProcessDefMapper;
import com.cxt.api.service.ApiProcessDefService;
import com.cxt.vo.ProcessDefVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 可发起流程定义选项服务实现。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Service
public class ApiProcessDefServiceImpl implements ApiProcessDefService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiProcessDefServiceImpl.class);

    /** 流程定义选项 Mapper */
    @Resource
    private ApiProcessDefMapper apiProcessDefMapper;

    @Override
    public List<ProcessDefVo> listProcessDefs() {
        List<ProcessDefVo> list = apiProcessDefMapper.listProcessDefs();
        if (list == null) {
            list = new ArrayList<ProcessDefVo>();
        }
        LOGGER.debug("查询已部署流程定义选项完成，size={}", list.size());
        return list;
    }
}
