package com.cxt.identity;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.util.Constant;
import com.cxt.vo.ParticipantVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 远程身份实现：按能力调用业务系统 HTTP 接口。
 *
 * <p>本期仅组织层级(findLeader)走远程；其余能力保留方法骨架，
 * 接口就绪后在此补充即可，路由由 IdentityRouter 按配置决定。
 *
 * <p>失败策略：查询异常一律降级为空列表并记录日志，不阻断流程提交。
 */
@Component
public class RemoteIdentityProvider implements IdentityProvider {

    protected static final Logger LOGGER = LoggerFactory.getLogger(RemoteIdentityProvider.class);

    /** 接口路径（相对 identity.url），对接文档约定 */
    private static final String PATH_LOOKUP_USER = "/bpm/identity/user";
    private static final String PATH_FIND_ROLE_USERS = "/bpm/identity/roleUsers";
    private static final String PATH_FIND_LEADER = "/bpm/identity/leader";
    private static final String PATH_FIND_ROLE_GROUP = "/bpm/identity/roleGroupUsers";
    private static final String PATH_FIND_NODE_APPROVER = "/bpm/identity/nodeApprover";

    @Autowired
    private IdentityConfig config;

    private RestTemplate restTemplate;

    private RestTemplate getRestTemplate() {
        if (restTemplate == null) {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(config.getConnTimeout());
            factory.setReadTimeout(config.getReadTimeout());
            restTemplate = new RestTemplate(factory);
        }
        return restTemplate;
    }

    @Override
    public ParticipantVo lookupUser(String username) {
        JSONObject params = new JSONObject();
        params.put("userId", username);
        List<ParticipantVo> users = queryList(PATH_LOOKUP_USER, params);
        return users.isEmpty() ? null : users.get(0);
    }

    @Override
    public List<ParticipantVo> findRoleUsers(String roleCode, String procRoleSuffix) {
        JSONObject params = new JSONObject();
        params.put("roleCode", roleCode);
        params.put("procRoleSuffix", procRoleSuffix);
        return queryList(PATH_FIND_ROLE_USERS, params);
    }

    @Override
    public List<ParticipantVo> findLeader(String username, String level, boolean cascade) {
        JSONObject params = new JSONObject();
        params.put("userId", username);
        params.put("level", level);
        params.put("cascade", cascade);
        return queryList(PATH_FIND_LEADER, params);
    }

    @Override
    public List<ParticipantVo> findRoleGroupUsers(String groupCode) {
        JSONObject params = new JSONObject();
        params.put("groupCode", groupCode);
        return queryList(PATH_FIND_ROLE_GROUP, params);
    }

    @Override
    public List<ParticipantVo> findNodeApprover(String procInstId, String nodeId) {
        JSONObject params = new JSONObject();
        params.put("procInstId", procInstId);
        params.put("nodeId", nodeId);
        return queryList(PATH_FIND_NODE_APPROVER, params);
    }

    /** 统一执行远程查询，解析 state/data/message，异常降级为空列表 */
    private List<ParticipantVo> queryList(String path, JSONObject params) {
        List<ParticipantVo> result = new ArrayList<>();
        String fullUrl = config.getUrl() + path;
        LOGGER.info("[identity-remote] 请求 {} 参数 {}", fullUrl, params.toJSONString());
        if (config.isMock()) {
            LOGGER.info("[identity-remote] mock 模式，返回空列表");
            return result;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("authorizeData", config.getAuthorizeData());
            HttpEntity<JSONObject> requestEntity = new HttpEntity<>(params, headers);
            ResponseEntity<String> response = getRestTemplate()
                    .postForEntity(fullUrl, requestEntity, String.class);
            String body = response.getBody();
            LOGGER.info("[identity-remote] 响应 {}", body);
            if (body == null || body.trim().isEmpty()) {
                return result;
            }
            JSONObject res = JSONObject.parseObject(body);
            if (!Constant.STATE_S.equals(String.valueOf(res.get("state")))) {
                LOGGER.warn("[identity-remote] 接口返回失败 state={} message={}",
                        res.get("state"), res.get("message"));
                return result;
            }
            Object data = res.get("data");
            if (data == null) {
                return result;
            }
            JSONArray arr = JSONArray.parseArray(data.toString());
            if (arr == null) {
                return result;
            }
            for (int i = 0; i < arr.size(); i++) {
                JSONObject item = arr.getJSONObject(i);
                ParticipantVo vo = new ParticipantVo();
                vo.setUsername(item.getString("userId"));
                vo.setRealname(item.getString("userName"));
                if (vo.getUsername() != null) {
                    result.add(vo);
                }
            }
        } catch (Exception e) {
            LOGGER.error("[identity-remote] 调用 {} 失败，降级为空列表: {}", path, e.getMessage());
        }
        return result;
    }
}
