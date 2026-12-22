package com.cxt.identity;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.entity.HistoryMessage;
import com.cxt.util.Constant;
import com.cxt.vo.ParticipantVo;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 参与者解析器：把节点 formKey 的 BPM 私有 DSL 翻译成语义请求，交给 IdentityRouter 执行。
 *
 * <p>职责边界：本类只做"DSL -> 语义参数"的翻译，不直接查业务表、不含数据源信息；
 * 数据源(local/remote)由 IdentityRouter 按配置决定。业务系统因此只需实现语义接口，
 * 无需理解 DEPT/Role/BPM 等前缀。
 *
 * <p>支持的 formKey（保持存量格式不变，零迁移）：
 * <ul>
 *     <li>BPM:参数名 - 从流程参数取账号</li>
 *     <li>DEPT:Start|Submit|Bpm[:参数名]:[Casecade:]层级 - 按组织层级找领导</li>
 *     <li>Role[:Start|:Submit]:角色编码 - 按角色查人</li>
 *     <li>NODE:节点ID - 取指定节点已审批人</li>
 *     <li>ROLEGRP:角色组编码 - 按角色组查人</li>
 *     <li>CLAZZ - 扩展点，保留 formKey 透传，本期不处理</li>
 * </ul>
 */
@Component
public class ParticipantResolver {

    protected static final Logger LOGGER = LoggerFactory.getLogger(ParticipantResolver.class);

    @Autowired
    private IdentityRouter router;

    /**
     * 解析节点 formKey，把解析出的参与者写入 nodeInfo.nextUserInfo。
     * CLAZZ 类型保留 formKey；其余类型解析后移除 formKey（与存量行为一致）。
     */
    public void resolve(JSONObject bpmParam, JSONObject nodeInfo, ParticipantVo submitUser,
                        ParticipantVo starter, String procInstId) throws Exception {
        if (nodeInfo == null || !nodeInfo.containsKey("formKey")) {
            return;
        }
        String formKey = nodeInfo.getString("formKey");
        if (StringUtils.isBlank(formKey)) {
            return;
        }

        JSONObject variables = bpmParam == null ? new JSONObject() : bpmParam;
        String[] formKeys = formKey.split(":");
        String type = formKeys[0];

        // CLAZZ 是留给业务工程的扩展点：保留 formKey 透传，本期不处理
        if (Constant.ParticipantType.CLAZZ.name().equalsIgnoreCase(type)) {
            LOGGER.info("[resolver] CLAZZ 扩展点，透传 formKey={}", formKey);
            return;
        }

        // 其余类型已翻译为语义请求，移除 formKey，避免业务端 BpmClient 重复处理
        nodeInfo.remove("formKey");

        List<ParticipantVo> userList;
        if (Constant.ParticipantType.BPM.name().equalsIgnoreCase(type)) {
            userList = resolveByParam(formKeys, nodeInfo, variables);
        } else if (Constant.ParticipantType.DEPT.name().equalsIgnoreCase(type)) {
            userList = resolveByDept(formKeys, nodeInfo, variables, submitUser, starter);
        } else if (Constant.ParticipantType.ROLE.name().equalsIgnoreCase(type)) {
            userList = resolveByRole(formKeys, variables);
        } else if (Constant.ParticipantType.NODE.name().equalsIgnoreCase(type)) {
            userList = router.findNodeApprover(procInstId, formKeys[formKeys.length - 1]);
        } else if (Constant.ParticipantType.ROLEGRP.name().equalsIgnoreCase(type)) {
            userList = router.findRoleGroupUsers(formKeys[formKeys.length - 1]);
        } else {
            userList = new ArrayList<>();
        }

        if (userList == null) {
            userList = new ArrayList<>();
        }
        nodeInfo.put("nextUserInfo", userList);
    }

    /** BPM:参数名 - 从节点或流程变量取账号，按账号查人 */
    private List<ParticipantVo> resolveByParam(String[] formKeys, JSONObject nodeInfo, JSONObject variables)
            throws Exception {
        String pkey = formKeys[formKeys.length - 1];
        String username = readParam(pkey, nodeInfo, variables);
        if (StringUtils.isBlank(username)) {
            throw new Exception("Not Found Participant:" + pkey);
        }
        List<ParticipantVo> result = new ArrayList<>();
        ParticipantVo user = router.lookupUser(username);
        if (user != null) {
            result.add(user);
        }
        return result;
    }

    /**
     * DEPT:Start|Submit|Bpm[:参数名]:[Casecade:]层级 - 确定账号后按组织层级查领导。
     * 语义化为 findLeader(userId, level, cascade)，由 router 决定本地还是远程。
     */
    private List<ParticipantVo> resolveByDept(String[] formKeys, JSONObject nodeInfo, JSONObject variables,
                                              ParticipantVo submitUser, ParticipantVo starter) throws Exception {
        String username = null;
        String source = formKeys.length > 1 ? formKeys[1] : "";
        if (Constant.ParticipantType.START.name().equalsIgnoreCase(source) && starter != null) {
            username = starter.getUsername();
        } else if (Constant.ParticipantType.SUBMIT.name().equalsIgnoreCase(source) && submitUser != null) {
            username = submitUser.getUsername();
        } else if (Constant.ParticipantType.BPM.name().equalsIgnoreCase(source)) {
            username = readParam(formKeys[2], nodeInfo, variables);
            if (StringUtils.isBlank(username)) {
                throw new Exception("Not Found Participant:" + formKeys[2]);
            }
        }

        // 末尾两段：倒数第二段可能是 Casecade 标记，最后是层级权重
        String level = formKeys[formKeys.length - 1];
        boolean cascade = formKeys.length >= 2
                && Constant.ParticipantType.CASECADE.name().equalsIgnoreCase(formKeys[formKeys.length - 2]);
        if (StringUtils.isBlank(username)) {
            LOGGER.warn("[resolver] DEPT 未确定发起人/提交人，返回空参与者 formKey={}", String.join(":", formKeys));
            return new ArrayList<>();
        }
        return router.findLeader(username, level, cascade);
    }

    /** Role[:Start|:Submit]:角色编码 - 按角色查人，角色后缀来自流程变量 */
    @SuppressWarnings("unchecked")
    private List<ParticipantVo> resolveByRole(String[] formKeys, JSONObject variables) {
        String roleCode = formKeys[formKeys.length - 1];
        String procRoleSuffix = variables.getString("procRoleSuffix");
        List<ParticipantVo> result = router.findRoleUsers(roleCode, procRoleSuffix);
        if (CollectionUtils.isEmpty(result) && StringUtils.isNotBlank(procRoleSuffix)) {
            // 业务特定角色无结果时，回退公共角色（与存量行为一致）
            result = router.findRoleUsers(roleCode, null);
        }
        return result;
    }

    /** 从节点属性或流程变量中读取参数值 */
    private String readParam(String key, JSONObject nodeInfo, JSONObject variables) {
        String value = null;
        if (nodeInfo.containsKey(key)) {
            value = nodeInfo.getString(key);
        }
        if (StringUtils.isBlank(value) && variables != null && variables.containsKey(key)) {
            value = variables.getString(key);
        }
        return value;
    }
}
