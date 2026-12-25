package com.cxt.api.service;

import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmSystemRegisteredVo;
import com.cxt.vo.BpmSystemVo;
import com.cxt.vo.BpmTokenIssuedVo;
import com.cxt.vo.BpmTokenVo;

import java.util.List;

/**
 * B-01 鉴权与租户服务。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmAuthService {

    /** 注册业务系统，返回一次性 appKey / appSecret。 */
    BpmSystemRegisteredVo registerSystem(BpmSystemRegisterRequest request, String operator);

    /** 查询业务系统列表（脱敏）。 */
    List<BpmSystemVo> listSystems();

    /** 管理端为业务系统签发 Token（ACCESS / STATIC），明文仅返回一次。 */
    BpmTokenIssuedVo issueToken(String systemCode, BpmTokenIssueRequest request, String operator);

    /** 轮换 Token：吊销旧 Token 并签发同类型、同权限的新 Token。 */
    BpmTokenIssuedVo rotateToken(String tokenId, String operator);

    /** 吊销 Token。 */
    boolean revokeToken(String tokenId, String operator);

    /** 查询业务系统 Token 列表（脱敏）。 */
    List<BpmTokenVo> listTokens(String systemCode);

    /** 用 appKey + appSecret 换取短期 Access Token。 */
    BpmAuthTokenVo exchangeToken(BpmTokenExchangeRequest request, String clientIp);

    /**
     * 校验 Bearer Token 并返回请求主体；失败返回 null。
     *
     * @param rawToken          原始 Token
     * @param expectedSystemCode 请求头 X-BPM-System-Code，可空；非空时必须匹配
     * @param clientIp          客户端 IP（仅用于日志/扩展）
     * @return 校验通过返回主体，否则 null
     */
    BpmAuthPrincipal authenticate(String rawToken, String expectedSystemCode, String clientIp);

    /**
     * 鉴权失败时诊断审计原因，供拦截器区分 TOKEN_EXPIRED / TOKEN_REVOKED / SYSTEM_MISMATCH 等。
     * 默认返回 null，由调用方回退为通用 INVALID_TOKEN。
     */
    default String diagnoseFailure(String rawToken, String expectedSystemCode, String clientIp) {
        return null;
    }
}