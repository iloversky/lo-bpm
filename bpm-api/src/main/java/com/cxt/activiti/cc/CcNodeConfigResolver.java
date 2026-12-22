package com.cxt.activiti.cc;

import com.cxt.api.support.CcConfig;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExtensionAttribute;
import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.engine.RepositoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 节点知会配置读取器（运行时从流程定义读取，不落库）。
 *
 * <p>与任务派遣（节点 formKey 参与者 DSL 由 {@code ParticipantResolver} 运行时解析）
 * 同一思路：知会配置是节点的静态属性，只存在于流程定义里；TASK_CREATED 时按任务的
 * {@code processDefinitionId} 取该版本的 {@link BpmnModel}，读节点的扩展属性解析。</p>
 *
 * <p>配置载体（C-35 契约，D-28 已下线 documentation 兜底）：</p>
 * <ol>
 *   <li>节点 {@code extensionElements} 下的 {@code <activiti:ccConfig ccType ccValue/>}（唯一来源）；</li>
 *   <li>没有 → 该节点不产生待阅。</li>
 * </ol>
 *
 * <p>缓存按 {@code processDefinitionId} 维度：流程定义版本一经部署不可变，
 * 重部署会产生新的 defId，因此缓存无需失效逻辑。读取失败不写缓存。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@Component
public class CcNodeConfigResolver {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(CcNodeConfigResolver.class);

    /** 扩展元素名：<activiti:ccConfig> */
    public static final String EXTENSION_NAME = "ccConfig";

    /** 扩展属性名：知会类型 */
    public static final String ATTR_CC_TYPE = "ccType";

    /** 扩展属性名：知会值 */
    public static final String ATTR_CC_VALUE = "ccValue";

    /** 合法的知会对象类型 */
    private static final List<String> VALID_TYPES = java.util.Arrays.asList(
            CcConfig.TYPE_USER, CcConfig.TYPE_ROLE, CcConfig.TYPE_STARTER,
            CcConfig.TYPE_SUBMITTER, CcConfig.TYPE_VAR);

    /** 引擎仓库服务（读流程定义 BPMN） */
    @Resource
    private RepositoryService repositoryService;

    /** 缓存：processDefinitionId → (节点 id → 知会配置列表) */
    private final ConcurrentHashMap<String, Map<String, List<CcConfig>>> cache =
            new ConcurrentHashMap<String, Map<String, List<CcConfig>>>();

    /**
     * 读取指定流程定义版本、指定节点的知会配置。
     *
     * @param procDefId 流程定义 id（含版本，如 leave:3:12345）
     * @param nodeId    节点 id（任务定义 key）
     * @return 知会配置列表；无配置、参数为空或读取失败返回空列表（绝不抛异常）
     */
    public List<CcConfig> resolve(String procDefId, String nodeId) {
        if (isBlank(procDefId) || isBlank(nodeId)) {
            return Collections.emptyList();
        }
        String defId = procDefId.trim();
        String key = nodeId.trim();
        Map<String, List<CcConfig>> byNode = cache.get(defId);
        if (byNode == null) {
            Map<String, List<CcConfig>> loaded = loadFromDefinition(defId);
            if (loaded == null) {
                // 读取失败：不缓存，下次事件再试
                return Collections.emptyList();
            }
            Map<String, List<CcConfig>> existing = cache.putIfAbsent(defId, loaded);
            byNode = existing == null ? loaded : existing;
        }
        List<CcConfig> configs = byNode.get(key);
        return configs == null ? Collections.<CcConfig>emptyList() : configs;
    }

    /**
     * 从流程定义加载全部节点的知会配置。
     *
     * @param procDefId 流程定义 id
     * @return 节点 id → 配置列表；读取失败返回 null（区别于「读成功但没有配置」的空 Map）
     */
    Map<String, List<CcConfig>> loadFromDefinition(String procDefId) {
        try {
            BpmnModel model = repositoryService.getBpmnModel(procDefId);
            if (model == null) {
                return new HashMap<String, List<CcConfig>>();
            }
            Map<String, List<CcConfig>> result = new HashMap<String, List<CcConfig>>();
            List<Process> processes = model.getProcesses();
            if (processes != null) {
                for (Process process : processes) {
                    if (process != null) {
                        collect(process.getFlowElements(), result);
                    }
                }
            }
            return result;
        } catch (Exception e) {
            LOGGER.warn("读取流程定义知会配置失败（本次不生成知会）：procDefId={}", procDefId, e);
            return null;
        }
    }

    /**
     * 遍历流程图元（含子流程内节点）。
     *
     * @param elements 图元集合
     * @param result   结果收集器
     */
    private void collect(Collection<FlowElement> elements, Map<String, List<CcConfig>> result) {
        if (elements == null) {
            return;
        }
        for (FlowElement element : elements) {
            if (element == null) {
                continue;
            }
            List<CcConfig> configs = extract(element);
            if (!configs.isEmpty() && !isBlank(element.getId())) {
                result.put(element.getId().trim(), configs);
            }
            if (element instanceof SubProcess) {
                collect(((SubProcess) element).getFlowElements(), result);
            }
        }
    }

    /**
     * 解析单个节点的知会配置（仅 extensionElements/activiti:ccConfig）。
     *
     * @param element 节点
     * @return 配置列表（可能为空）
     */
    List<CcConfig> extract(FlowElement element) {
        return extractFromExtensionElements(element);
    }

    /**
     * 解析 extensionElements 下的 <activiti:ccConfig> 扩展元素。
     *
     * @param element 节点
     * @return 配置列表
     */
    private List<CcConfig> extractFromExtensionElements(FlowElement element) {
        Map<String, List<ExtensionElement>> extensions = element.getExtensionElements();
        List<CcConfig> configs = new ArrayList<CcConfig>();
        if (extensions == null || extensions.isEmpty()) {
            return configs;
        }
        for (List<ExtensionElement> list : extensions.values()) {
            if (list == null) {
                continue;
            }
            for (ExtensionElement extension : list) {
                if (extension == null || !EXTENSION_NAME.equals(trimToNull(extension.getName()))) {
                    continue;
                }
                String type = attributeOf(extension, ATTR_CC_TYPE);
                String value = attributeOf(extension, ATTR_CC_VALUE);
                CcConfig config = build(type, value);
                if (config == null) {
                    LOGGER.warn("忽略非法知会配置（type 非法）：nodeId={}，ccType={}", element.getId(), type);
                    continue;
                }
                configs.add(config);
            }
        }
        return configs;
    }

    /**
     * 取扩展元素的属性值（首个非空）。
     *
     * @param extension 扩展元素
     * @param name      属性名
     * @return 属性值，取不到返回 null
     */
    private String attributeOf(ExtensionElement extension, String name) {
        Map<String, List<ExtensionAttribute>> attributes = extension.getAttributes();
        if (attributes == null || attributes.isEmpty()) {
            return null;
        }
        List<ExtensionAttribute> values = attributes.get(name);
        if (values != null) {
            for (ExtensionAttribute attribute : values) {
                if (attribute != null && attribute.getValue() != null) {
                    return attribute.getValue();
                }
            }
        }
        // 兼容带命名空间前缀的属性 key（如 activiti:ccType）
        for (Map.Entry<String, List<ExtensionAttribute>> entry : attributes.entrySet()) {
            if (entry.getKey() == null || !entry.getKey().endsWith(":" + name) || entry.getValue() == null) {
                continue;
            }
            for (ExtensionAttribute attribute : entry.getValue()) {
                if (attribute != null && attribute.getValue() != null) {
                    return attribute.getValue();
                }
            }
        }
        return null;
    }

    /**
     * 构造配置项并校验类型。
     *
     * @param rawType  知会类型原始值
     * @param rawValue 知会值原始值
     * @return 合法配置；类型为空或不在五类内返回 null
     */
    CcConfig build(String rawType, String rawValue) {
        String type = trimToNull(rawType);
        if (type == null) {
            return null;
        }
        type = type.toUpperCase();
        if (!VALID_TYPES.contains(type)) {
            return null;
        }
        String value = rawValue == null ? "" : rawValue.trim();
        return new CcConfig(type, value);
    }

    /**
     * 空值/空白判断。
     *
     * @param value 待判断值
     * @return 空白返回 true
     */
    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * 去空白，空串归一为 null。
     *
     * @param value 原始值
     * @return 去空白后的值或 null
     */
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}