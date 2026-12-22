package com.cxt.api.identity;

import java.util.List;

/**
 * B-02 自定义参与者解析扩展点。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmCustomParticipantParser {

    /** 解析器名称，对应表达式 custom:<name>:<param>。 */
    String name();

    List<BpmIdentityModels.User> resolve(String systemCode, String parameter, ParticipantResolveRequest request);
}