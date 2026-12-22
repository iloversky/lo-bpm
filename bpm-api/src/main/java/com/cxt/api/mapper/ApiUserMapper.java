package com.cxt.api.mapper;

import com.cxt.vo.ParticipantVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 新增 /api/my/users 接口专用的用户查询 Mapper。
 *
 * <p>用户来源与登录同源的 {@code sa_user} 表（本地身份数据），只返回账号与展示名，
 * 不查询密码字段。对应的 SQL 位于 mybatis/mapper/ApiUserMapper.xml。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiUserMapper {

    /**
     * 按关键字（账号/展示名模糊）查询可选取的用户，最多返回 100 条。
     *
     * @param keyword 关键字，空则返回全部（上限 100）
     * @return 用户列表（username / realname）
     */
    List<ParticipantVo> listUsers(@Param("keyword") String keyword);
}
