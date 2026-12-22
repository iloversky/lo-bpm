package com.cxt.api.mapper;

import com.cxt.entity.SystemType;

import java.util.List;

/**
 * 新增 /api/systems 接口专用的系统别字典查询 Mapper。
 *
 * <p>独立于存量 {@code ModelMapper.findAllSystem}，SQL 仅做简单查询与排序，
 * 不改变任何现有接口行为。对应的 XML 位于 mybatis/mapper/ApiSystemMapper.xml。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiSystemMapper {

    /**
     * 查询全部系统别字典。
     *
     * @return 系统别列表（id / sysName / sysCode）
     */
    List<SystemType> listSystems();
}
