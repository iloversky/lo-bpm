package com.cxt.service;


import com.cxt.entity.User;
import com.cxt.vo.UserVo;

/**
 * Created by Administrator on 2018-09-27.
 */
public interface UserService {
    public User login(String username, String password);

    public void regist(UserVo userVo);
}
