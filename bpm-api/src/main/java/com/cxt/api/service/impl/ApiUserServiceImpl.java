package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiUserMapper;
import com.cxt.api.service.ApiUserService;
import com.cxt.vo.ParticipantVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户选择列表查询服务实现。
 *
 * <p>对 Mapper 可能返回的 null 做归一化，保证 Controller 始终拿到非 null 列表；
 * 关键字为空时由 SQL 返回全部用户（上限 100 条），供选人下拉初始加载。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
@Service
public class ApiUserServiceImpl implements ApiUserService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiUserServiceImpl.class);

    /** 用户查询 Mapper */
    @Resource
    private ApiUserMapper apiUserMapper;

    @Override
    public List<ParticipantVo> listUsers(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        LOGGER.debug("进入用户选择列表查询，keyword={}", kw);
        List<ParticipantVo> users = apiUserMapper.listUsers(kw);
        if (users == null) {
            users = new ArrayList<ParticipantVo>();
        }
        LOGGER.debug("结束用户选择列表查询，size={}", users.size());
        return users;
    }
}
