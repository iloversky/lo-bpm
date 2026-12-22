package com.cxt.api.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * B-07 集群锁与幂等键 Mapper。
 */
@Mapper
public interface BpmConcurrencyMapper {
    int updateClusterLock(@Param("lockKey") String lockKey, @Param("ownerId") String ownerId,
                          @Param("leaseUntil") Date leaseUntil, @Param("now") Date now);

    int insertClusterLock(@Param("lockKey") String lockKey, @Param("ownerId") String ownerId,
                          @Param("leaseUntil") Date leaseUntil, @Param("now") Date now);

    int deleteClusterLock(@Param("lockKey") String lockKey, @Param("ownerId") String ownerId);

    Map<String, Object> selectIdempotency(@Param("systemCode") String systemCode,
                                          @Param("key") String key);

    int insertIdempotency(Map<String, Object> record);

    int reclaimIdempotency(@Param("systemCode") String systemCode, @Param("key") String key,
                           @Param("now") Date now, @Param("expiresAt") Date expiresAt);

    int completeIdempotency(@Param("systemCode") String systemCode, @Param("key") String key,
                            @Param("responseJson") String responseJson, @Param("expiresAt") Date expiresAt,
                            @Param("now") Date now);

    int deleteIdempotency(@Param("systemCode") String systemCode, @Param("key") String key);

    List<Map<String, Object>> selectIdempotencyList(@Param("systemCode") String systemCode,
                                                    @Param("limit") int limit);
}