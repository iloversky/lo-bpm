package com.cxt.api.mapper;

import com.cxt.vo.ModelVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 新增 /api/models 接口专用的流程定义查询 Mapper。
 *
 * <p>独立于存量 {@code ModelMapper}，SQL 全部使用 {@code #{}} 参数化绑定，
 * 不改变任何现有接口行为。分页由 PageHelper 在调用方开启。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public interface ApiModelMapper {

    /**
     * 按条件查询流程定义列表。
     *
     * @param systemId     系统 ID，可为空
     * @param modelName    流程名称模糊查询，可为空
     * @param deployStatus 部署状态，可为空
     * @return 流程定义列表
     */
    List<ModelVo> listModels(@Param("systemId") String systemId,
                             @Param("modelName") String modelName,
                             @Param("deployStatus") String deployStatus);
}
