package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiSystemMapper;
import com.cxt.api.service.ApiSystemService;
import com.cxt.entity.SystemType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统别字典查询服务实现。
 *
 * <p>对 Mapper 可能返回的 null 做归一化，保证 Controller 始终拿到非 null 列表，
 * 前端可直接渲染空下拉而无需额外判空。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@Service
public class ApiSystemServiceImpl implements ApiSystemService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiSystemServiceImpl.class);

    /** 系统别查询 Mapper */
    @Resource
    private ApiSystemMapper apiSystemMapper;

    @Override
    public List<SystemType> listSystems() {
        LOGGER.debug("进入系统别字典查询");
        List<SystemType> systemList = apiSystemMapper.listSystems();
        if (systemList == null) {
            systemList = new ArrayList<SystemType>();
        }
        LOGGER.debug("结束系统别字典查询，size={}", systemList.size());
        return systemList;
    }
}
