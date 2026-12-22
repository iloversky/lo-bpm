package com.cxt.api.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * B-06 流程定义治理元数据 Mapper。
 */
@Mapper
public interface BpmDefinitionGovernanceMapper {
    int insertMeta(@Param("m") Map<String, Object> meta);

    Map<String, Object> selectByDefinitionId(@Param("definitionId") String definitionId);

    List<Map<String, Object>> selectMetaList(@Param("systemCode") String systemCode,
                                             @Param("processKey") String processKey,
                                             @Param("status") String status, @Param("limit") int limit);

    int updateStatus(@Param("definitionId") String definitionId, @Param("status") String status,
                     @Param("now") Date now);
}