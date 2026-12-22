package com.cxt.api.service;

import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.vo.BpmIdentityConfigVo;

/**
 * B-02 外部身份接口配置服务。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmIdentityConfigService {

    /** 获取生效配置（已解密凭据，仅供内部调用）。 */
    BpmIdentityConfig resolveConfig(String systemCode);

    /** 查询脱敏配置。 */
    BpmIdentityConfigVo getMaskedConfig(String systemCode);

    /** 新增或更新业务系统身份接口配置（乐观锁版本号递增）。 */
    BpmIdentityConfigVo saveConfig(String systemCode, BpmIdentityConfigRequest request, String operator);
}