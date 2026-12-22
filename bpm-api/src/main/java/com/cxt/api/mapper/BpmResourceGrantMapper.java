package com.cxt.api.mapper;

import com.cxt.entity.BpmResourceGrant;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 资源级授权 Mapper（bpm_resource_grant）。
 */
public interface BpmResourceGrantMapper {

    int deleteBySubject(@Param("subjectType") String subjectType,
                        @Param("subjectId") String subjectId);

    int insertGrant(BpmResourceGrant grant);

    List<BpmResourceGrant> listBySubject(@Param("subjectType") String subjectType,
                                         @Param("subjectId") String subjectId);
}