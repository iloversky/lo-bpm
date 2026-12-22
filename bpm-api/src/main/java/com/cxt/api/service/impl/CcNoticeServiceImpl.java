package com.cxt.api.service.impl;

import com.cxt.activiti.cc.CcNodeConfigResolver;
import com.cxt.api.mapper.ApiReadRecordMapper;
import com.cxt.api.service.CcNoticeService;
import com.cxt.api.support.CcConfig;
import com.cxt.api.support.CcTaskContext;
import com.cxt.entity.ReadRecord;
import com.cxt.identity.IdentityRouter;
import com.cxt.vo.ParticipantVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 知会生成服务实现（U-15c）。
 *
 * <p>处理链路：运行时读取节点知会配置（{@link CcNodeConfigResolver}：按任务所属
 * 流程定义版本从 BPMN 节点扩展属性解析，<b>不落配置表</b>）→ 逐条解析接收人 →
 * 过滤「自己 / 重复 / 空值」→ 判重（实例+节点+接收人）→ 写入阅读记录。
 * 所有外部失败只记 warn，由监听器统一兜底，绝不影响任务创建。</p>
 *
 * <p>接收人解析口径：</p>
 * <ul>
 *   <li>USER：ccValue 直接是登录名，支持逗号/分号分隔多人；</li>
 *   <li>ROLE：走 {@link IdentityRouter#findRoleUsers(String, String)}，本地实现返回空；</li>
 *   <li>STARTER：流程发起人（ccValue 不使用，可为空）；</li>
 *   <li>SUBMITTER：上一办理人（ccValue 不使用，可为空）；</li>
 *   <li>VAR：ccValue 是变量名，值可为字符串（可分隔）或集合。</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@Service
public class CcNoticeServiceImpl implements CcNoticeService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(CcNoticeServiceImpl.class);

    /** 多人分隔符：中英文逗号、分号、竖线、空白 */
    private static final String RECEIVER_SPLIT_REGEX = "[,;，；|\\s]+";

    /** 标题分隔符 */
    private static final String TITLE_SEPARATOR = " / ";

    /** 标题最大长度（对齐表字段 varchar(255)） */
    private static final int MAX_TITLE_LENGTH = 255;

    /** 节点知会配置读取器（从流程定义 BPMN 读取） */
    @Resource
    private CcNodeConfigResolver ccNodeConfigResolver;

    /** 阅读记录 Mapper */
    @Resource
    private ApiReadRecordMapper apiReadRecordMapper;

    /** 身份能力路由（ROLE 类型解析） */
    @Resource
    private IdentityRouter identityRouter;

    @Override
    public int notifyOnTaskCreated(CcTaskContext context) {
        if (context == null || isBlank(context.getProcDefId()) || isBlank(context.getNodeId())) {
            return 0;
        }
        List<CcConfig> configs = ccNodeConfigResolver == null
                ? null : ccNodeConfigResolver.resolve(context.getProcDefId().trim(), context.getNodeId().trim());
        if (configs == null || configs.isEmpty()) {
            return 0;
        }
        LOGGER.debug("节点知会配置命中（来自流程定义），context={}，配置 {} 条", context, configs.size());

        // 同一接收人可能命中多条配置，保留首个命中的配置用于来源追溯
        Map<String, CcConfig> receiverConfigs = new LinkedHashMap<String, CcConfig>();
        for (CcConfig config : configs) {
            for (String receiver : resolveReceivers(config, context)) {
                if (isBlank(receiver)) {
                    continue;
                }
                String trimmed = receiver.trim();
                if (isSameUser(trimmed, context.getAssignee())) {
                    LOGGER.debug("接收人与当前办理人相同，跳过：{}", trimmed);
                    continue;
                }
                if (!receiverConfigs.containsKey(trimmed)) {
                    receiverConfigs.put(trimmed, config);
                }
            }
        }
        if (receiverConfigs.isEmpty()) {
            LOGGER.debug("节点知会未解析出有效接收人，context={}", context);
            return 0;
        }

        int created = 0;
        Date now = new Date();
        for (Map.Entry<String, CcConfig> entry : receiverConfigs.entrySet()) {
            String receiver = entry.getKey();
            if (apiReadRecordMapper.countByUniqueKey(context.getProcInstId(), context.getNodeId(), receiver) > 0) {
                LOGGER.debug("知会记录已存在，跳过：procInstId={}，nodeId={}，receiver={}",
                        context.getProcInstId(), context.getNodeId(), receiver);
                continue;
            }
            ReadRecord record = buildRecord(context, receiver, entry.getValue(), now);
            apiReadRecordMapper.insertReadRecord(record);
            created++;
        }
        LOGGER.debug("节点知会生成完成，procInstId={}，nodeId={}，新增 {} 条",
                context.getProcInstId(), context.getNodeId(), created);
        return created;
    }

    /**
     * 按配置解析接收人（可能多个）。
     *
     * @param config  知会配置
     * @param context 任务上下文
     * @return 接收人登录名列表，解析失败返回空列表
     */
    List<String> resolveReceivers(CcConfig config, CcTaskContext context) {
        String type = config.getCcType() == null ? "" : config.getCcType().trim().toUpperCase();
        String value = config.getCcValue();
        List<String> receivers = new ArrayList<String>();
        if (CcConfig.TYPE_USER.equals(type)) {
            if (isBlank(value)) {
                LOGGER.warn("用户知会 ccValue 为空，已跳过：config={}", config);
                return receivers;
            }
            receivers.addAll(split(value));
            return receivers;
        }
        if (CcConfig.TYPE_ROLE.equals(type)) {
            if (isBlank(value)) {
                LOGGER.warn("角色知会 ccValue 为空，已跳过：config={}", config);
                return receivers;
            }
            List<ParticipantVo> users = identityRouter == null ? null : identityRouter.findRoleUsers(value.trim(), null);
            if (users != null) {
                for (ParticipantVo user : users) {
                    if (user != null) {
                        receivers.add(user.getUsername());
                    }
                }
            }
            if (receivers.isEmpty()) {
                LOGGER.warn("角色知会未解析到用户（本地身份实现不提供角色）：config={}", config);
            }
            return receivers;
        }
        if (CcConfig.TYPE_STARTER.equals(type)) {
            if (!isBlank(context.getStartUserId())) {
                receivers.add(context.getStartUserId().trim());
            } else {
                LOGGER.warn("发起人知会未取到 startUserId：context={}", context);
            }
            return receivers;
        }
        if (CcConfig.TYPE_SUBMITTER.equals(type)) {
            if (!isBlank(context.getSubmitUser())) {
                receivers.add(context.getSubmitUser().trim());
            } else {
                LOGGER.warn("提交人知会未取到 submitUser：context={}", context);
            }
            return receivers;
        }
        if (CcConfig.TYPE_VAR.equals(type)) {
            if (isBlank(value)) {
                LOGGER.warn("变量知会 ccValue 为空，已跳过：config={}", config);
                return receivers;
            }
            Object raw = context.variable(value);
            receivers.addAll(toStrings(raw));
            if (receivers.isEmpty()) {
                LOGGER.warn("变量知会取值为空：config={}，context={}", config, context);
            }
            return receivers;
        }
        LOGGER.warn("未知知会类型，已跳过：config={}", config);
        return receivers;
    }

    /**
     * 组装一条阅读记录。
     *
     * @param context  任务上下文
     * @param receiver 接收人
     * @param config   命中的知会配置（用于来源追溯）
     * @param now      生成时间
     * @return 待写入记录
     */
    ReadRecord buildRecord(CcTaskContext context, String receiver, CcConfig config, Date now) {
        ReadRecord record = new ReadRecord();
        record.setId(UUID.randomUUID().toString());
        record.setTitle(buildTitle(context));
        record.setCcType(config == null ? null : config.getCcType());
        record.setCcValue(config == null ? null : config.getCcValue());
        record.setProcInstId(context.getProcInstId());
        record.setTaskId(context.getTaskId());
        record.setNodeId(context.getNodeId());
        record.setNodeName(context.getNodeName());
        record.setBusKey(context.getBusKey());
        record.setSender(context.getAssignee());
        record.setReceiver(receiver);
        record.setReadFlag(ReadRecord.FLAG_UNREAD);
        record.setCreateTime(now);
        record.setReadTime(null);
        return record;
    }

    /**
     * 组装标题：流程名（取不到用 key）+ 业务单号，超长截断。
     *
     * @param context 任务上下文
     * @return 标题
     */
    String buildTitle(CcTaskContext context) {
        String procName = isBlank(context.getProcName()) ? context.getProcDefKey() : context.getProcName().trim();
        String title = isBlank(context.getBusKey()) ? procName : procName + TITLE_SEPARATOR + context.getBusKey().trim();
        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH);
        }
        return title;
    }

    /**
     * 字符串按分隔符拆成登录名列表。
     *
     * @param value 原始字符串
     * @return 登录名列表
     */
    List<String> split(String value) {
        List<String> result = new ArrayList<String>();
        if (value == null) {
            return result;
        }
        for (String item : value.split(RECEIVER_SPLIT_REGEX)) {
            if (!isBlank(item)) {
                result.add(item.trim());
            }
        }
        return result;
    }

    /**
     * 变量值 → 登录名列表（字符串可分隔，集合逐项展开）。
     *
     * @param raw 变量值
     * @return 登录名列表
     */
    List<String> toStrings(Object raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        if (raw instanceof Collection) {
            for (Object item : (Collection<?>) raw) {
                if (item != null && !isBlank(String.valueOf(item))) {
                    result.add(String.valueOf(item).trim());
                }
            }
            return result;
        }
        if (raw instanceof Object[]) {
            for (Object item : (Object[]) raw) {
                if (item != null && !isBlank(String.valueOf(item))) {
                    result.add(String.valueOf(item).trim());
                }
            }
            return result;
        }
        return split(String.valueOf(raw));
    }

    /**
     * 判断两个登录名是否同一人（忽略大小写）。
     *
     * @param left  登录名
     * @param right 登录名
     * @return 同一人返回 true
     */
    boolean isSameUser(String left, String right) {
        if (isBlank(left) || isBlank(right)) {
            return false;
        }
        return left.trim().equalsIgnoreCase(right.trim());
    }

    /**
     * 空值与空白判断。
     *
     * @param value 待判断值
     * @return 为空返回 true
     */
    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
