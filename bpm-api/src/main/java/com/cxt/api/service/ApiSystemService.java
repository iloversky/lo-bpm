package com.cxt.api.service;

import com.cxt.entity.SystemType;

import java.util.List;

/**
 * 系统别字典查询服务。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiSystemService {

    /**
     * 查询全部系统别字典。
     *
     * @return 系统别列表，永不为 null
     */
    List<SystemType> listSystems();
}
