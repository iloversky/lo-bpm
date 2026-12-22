package com.cxt.api.mapper;

import com.cxt.vo.ProcessDefVo;

import java.util.List;

/**
 * 新增 /api/process-defs 接口专用的流程定义选项查询 Mapper。
 *
 * <p>读取 Activiti 已部署且未挂起（SUSPENSION_STATE_=1）的流程定义，每个 key 只返回最新版本。
 * SQL 位于 mybatis/mapper/ApiProcessDefMapper.xml。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiProcessDefMapper {

    /**
     * 查询可发起的已部署流程定义（每个 key 取最新版本）。
     *
     * @return 流程定义选项列表
     */
    List<ProcessDefVo> listProcessDefs();
}
