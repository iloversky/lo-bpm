package com.cxt.api.mapper;

import com.cxt.entity.BpmApiAuditLog;
import com.cxt.entity.BpmApiToken;
import com.cxt.entity.BpmSystem;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * B-01 鉴权与租户 Mapper。
 *
 * <p>SQL 使用 MySQL / PostgreSQL 通用写法：不含反引号、方言函数与自增依赖。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmAuthMapper {

    /** 新增业务系统。 */
    int insertSystem(BpmSystem system);

    /** 更新业务系统基础配置（Q-19）。 */
    int updateSystem(BpmSystem system);

    /** 轮换 AppSecret 哈希（Q-19）。 */
    int updateSystemSecret(@Param("systemCode") String systemCode,
                           @Param("appSecretHash") String appSecretHash,
                           @Param("updatedAt") Date updatedAt);

    /** 按系统编码查询业务系统。 */
    BpmSystem selectSystemByCode(@Param("systemCode") String systemCode);

    /** 按 appKey 查询业务系统（换取 Token 用）。 */
    BpmSystem selectSystemByAppKey(@Param("appKey") String appKey);

    /** 查询全部业务系统（脱敏展示由 Service 完成）。 */
    List<BpmSystem> listSystems();

    /** 新增 API Token。 */
    int insertToken(BpmApiToken token);

    /** 按 Token 哈希查询。 */
    BpmApiToken selectTokenByHash(@Param("tokenHash") String tokenHash);

    /** 按 Token id 查询。 */
    BpmApiToken selectTokenById(@Param("id") String id);

    /** 吊销 Token：仅 ACTIVE 状态更新为 REVOKED。 */
    int revokeToken(@Param("id") String id, @Param("revokedAt") Date revokedAt);

    /** 更新最近使用时间。 */
    int updateTokenLastUsed(@Param("id") String id, @Param("lastUsedAt") Date lastUsedAt);

    /** 查询某业务系统的 Token 列表（脱敏展示由 Service 完成）。 */
    List<BpmApiToken> listTokensBySystem(@Param("systemCode") String systemCode);

    /** 写入审计日志。 */
    int insertAudit(BpmApiAuditLog log);
}