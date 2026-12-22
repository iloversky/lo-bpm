package com.cxt.api.service;

import com.cxt.vo.ParticipantVo;

import java.util.List;

/**
 * 用户选择列表查询服务（加签选人）。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface ApiUserService {

    /**
     * 按关键字查询可选用户。
     *
     * @param keyword 账号/展示名关键字，可为空
     * @return 用户列表，永不为 null
     */
    List<ParticipantVo> listUsers(String keyword);
}
