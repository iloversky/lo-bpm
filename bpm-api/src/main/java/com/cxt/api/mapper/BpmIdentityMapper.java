package com.cxt.api.mapper;

import com.cxt.entity.BpmIdentityConfig;
import com.cxt.entity.BpmIdentityResolveLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * B-02 外部身份配置与解析日志 Mapper。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Mapper
public interface BpmIdentityMapper {

    BpmIdentityConfig selectConfigBySystem(@Param("systemCode") String systemCode);

    int insertConfig(BpmIdentityConfig config);

    int updateConfig(BpmIdentityConfig config);

    int insertResolveLog(BpmIdentityResolveLog log);
}