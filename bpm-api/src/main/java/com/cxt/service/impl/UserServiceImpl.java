package com.cxt.service.impl;


import com.cxt.dao.mapper.UserMapper;
import com.cxt.entity.User;
import com.cxt.service.UserService;
import com.cxt.vo.UserVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;


/**
 * Created by Administrator on 2018-09-27.
 */
@Service("userService")
@Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
public class UserServiceImpl implements UserService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserServiceImpl.class);
    /** Q-12：BCrypt 强哈希；兼容存量明文口令，登录成功后自动升级。 */
    private static final PasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    @Autowired
    private UserMapper userMapper;

    @Override
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public User login(String username, String password) {
        if (username == null || password == null) {
            return null;
        }
        User user = userMapper.selectByUsername(username);
        if (user == null || user.getPassword() == null) {
            return null;
        }
        String stored = user.getPassword();
        if (isBcrypt(stored)) {
            try {
                if (PASSWORD_ENCODER.matches(password, stored)) {
                    return user;
                }
            } catch (IllegalArgumentException e) {
                LOGGER.warn("用户 {} 的 BCrypt 口令格式非法，拒绝登录", username);
            }
            return null;
        }
        // 存量明文口令：校验通过后立即升级为 BCrypt（Q-12）
        if (stored.equals(password)) {
            try {
                userMapper.updatePassword(user.getId(), PASSWORD_ENCODER.encode(password));
            } catch (Exception e) {
                LOGGER.warn("用户 {} 明文口令升级 BCrypt 失败：{}", username, e.getMessage());
            }
            return user;
        }
        return null;
    }

    @Override
//    @Transactional(propagation = Propagation.REQUIRED,isolation = Isolation.READ_COMMITTED,rollbackFor =
//        Exception.class,timeout = 5000)
    public void regist(UserVo userVo) {
        User user = new User();
        user.setPassword(PASSWORD_ENCODER.encode(userVo.getPassword()));
        user.setUserName(userVo.getUserName());
        user.setUserNum(userVo.getUserNum());
        Integer id = userMapper.insert(user);
        System.out.println(id);
    }

    private static boolean isBcrypt(String stored) {
        return stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$");
    }
}