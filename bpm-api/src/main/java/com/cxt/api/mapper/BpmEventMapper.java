package com.cxt.api.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * B-05 Outbox / Webhook / 通知模板与日志 / 外部调用日志 Mapper（Map 绑定，snake_case 键）。
 */
@Mapper
public interface BpmEventMapper {
    int insertOutbox(@Param("e") Map<String, Object> e);

    Map<String, Object> selectOutboxById(@Param("id") String id);

    Map<String, Object> selectOutboxByIdem(@Param("key") String key);

    List<Map<String, Object>> selectDueOutbox(@Param("now") Date now, @Param("limit") int limit);

    int claimOutbox(@Param("id") String id, @Param("owner") String owner,
                    @Param("lockUntil") Date lockUntil, @Param("now") Date now);

    int updateOutbox(@Param("id") String id, @Param("status") String status, @Param("retryCount") int retryCount,
                     @Param("nextRetryAt") Date nextRetryAt, @Param("lastError") String lastError, @Param("now") Date now);

    int replayOutbox(@Param("id") String id, @Param("now") Date now);

    List<Map<String, Object>> selectOutboxList(@Param("systemCode") String systemCode,
                                               @Param("status") String status, @Param("limit") int limit);

    int insertSubscription(@Param("s") Map<String, Object> s);

    int updateSubscription(@Param("s") Map<String, Object> s);

    Map<String, Object> selectSubscriptionById(@Param("id") String id);

    List<Map<String, Object>> selectSubscriptions(@Param("systemCode") String systemCode);

    List<Map<String, Object>> selectEnabledSubscriptions(@Param("systemCode") String systemCode);

    int insertDelivery(@Param("d") Map<String, Object> d);

    Map<String, Object> selectDeliveryById(@Param("id") String id);

    List<Map<String, Object>> selectDueDeliveries(@Param("now") Date now, @Param("lockBefore") Date lockBefore,
                                                  @Param("limit") int limit);

    int claimDelivery(@Param("id") String id, @Param("now") Date now, @Param("lockBefore") Date lockBefore);

    int updateDelivery(@Param("id") String id, @Param("status") String status, @Param("attemptCount") int attemptCount,
                       @Param("nextRetryAt") Date nextRetryAt, @Param("statusCode") String statusCode,
                       @Param("lastError") String lastError, @Param("now") Date now);

    int replayDelivery(@Param("id") String id, @Param("now") Date now);

    List<Map<String, Object>> selectDeliveryList(@Param("systemCode") String systemCode,
                                                 @Param("status") String status, @Param("limit") int limit);

    Map<String, Object> selectTemplate(@Param("systemCode") String systemCode,
                                       @Param("templateCode") String templateCode, @Param("channel") String channel);

    int insertTemplate(@Param("t") Map<String, Object> t);

    int updateTemplate(@Param("t") Map<String, Object> t);

    List<Map<String, Object>> selectTemplates(@Param("systemCode") String systemCode);

    int insertNotifyLog(@Param("l") Map<String, Object> l);

    List<Map<String, Object>> selectNotifyLogs(@Param("systemCode") String systemCode, @Param("limit") int limit);

    int insertExternalCall(@Param("c") Map<String, Object> c);

    List<Map<String, Object>> selectExternalCalls(@Param("systemCode") String systemCode,
                                                  @Param("callType") String callType, @Param("limit") int limit);
}