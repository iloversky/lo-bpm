package com.cxt.dao.mapper;

import com.cxt.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * Created by Administrator on 2018-09-27.
 */

public interface UserMapper {
    public User selectByUsername(@Param("userName") String userName);

    public Integer insert(User user);

    /** 升级/重置用户密码（Q-12 明文口令登录成功后自动升级为 BCrypt）。 */
    public Integer updatePassword(@Param("id") String id, @Param("password") String password);
}
