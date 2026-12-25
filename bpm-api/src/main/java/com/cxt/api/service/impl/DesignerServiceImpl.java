package com.cxt.api.service.impl;

import com.cxt.api.dto.DesignerCopyRequest;
import com.cxt.api.dto.DesignerCreateRequest;
import com.cxt.api.dto.DesignerImportRequest;
import com.cxt.api.dto.DesignerSaveRequest;
import com.cxt.api.mapper.ApiSystemMapper;
import com.cxt.api.mapper.ApiUserMapper;
import com.cxt.api.service.DesignerService;
import com.cxt.dao.mapper.ModelMapper;
import com.cxt.entity.ModelDetail;
import com.cxt.entity.ProcModel;
import com.cxt.entity.SystemType;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import com.cxt.vo.DesignerCommentVo;
import com.cxt.vo.DesignerDeployVo;
import com.cxt.vo.DesignerDictVo;
import com.cxt.vo.DesignerModelStatVo;
import com.cxt.vo.DesignerModelVo;
import com.cxt.vo.DesignerOptionVo;
import com.cxt.vo.DesignerTraceVo;
import com.cxt.vo.ParticipantVo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.common.engine.api.io.InputStreamProvider;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.Model;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.task.Comment;
import org.flowable.task.api.Task;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 新版流程设计器服务实现（D-03 接口骨架 + D-04 存储与格式标识）。
 *
 * <p>存储口径：</p>
 * <ul>
 *   <li>ACT_RE_MODEL.NAME_ / META_INFO_：名称、revision、description；</li>
 *   <li>ACT_RE_MODEL.CATEGORY_：新版固定写 {@code bpmn2}，旧模型为 null/其它值；</li>
 *   <li>ACT_RE_MODEL.EDITOR_SOURCE（MODEL_EDITOR_SOURCE_）：BPMN 2.0 XML（UTF-8）；</li>
 *   <li>model_detail：沿用存量表，depstatus=0/1、datastatus=1。</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@Service
public class DesignerServiceImpl implements DesignerService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(DesignerServiceImpl.class);

    /** 新版设计器格式标识（写入/读取 ACT_RE_MODEL.CATEGORY_） */
    public static final String CATEGORY_BPMN2 = "bpmn2";

    /** 流程名称最大长度 */
    public static final int MAX_NAME_LENGTH = 200;

    /** 流程描述最大长度 */
    public static final int MAX_DESCRIPTION_LENGTH = 1000;

    /** BPMN XML 最大字符数（2MB） */
    public static final int MAX_XML_LENGTH = 2 * 1024 * 1024;

    /** 未部署 */
    private static final String STATUS_UNDEPLOYED = "0";

    /** 已部署 */
    private static final String STATUS_DEPLOYED = "1";

    /** model_detail 有效数据标识 */
    private static final String DATA_STATUS_VALID = "1";

    /** metaInfo 字段：名称 */
    private static final String META_NAME = "name";

    /** metaInfo 字段：版本 */
    private static final String META_REVISION = "revision";

    /** metaInfo 字段：描述 */
    private static final String META_DESCRIPTION = "description";

    /** JSON 工具 */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** Activiti 仓储服务 */
    @Resource
    private RepositoryService repositoryService;

    /** Activiti 历史服务 */
    @Resource
    private HistoryService historyService;

    /** Activiti 任务服务 */
    @Resource
    private TaskService taskService;

    /** 存量模型明细 Mapper（只复用其既有方法，不改 SQL 口径） */
    @Resource
    private ModelMapper modelMapper;

    /** 用户字典查询 Mapper */
    @Resource
    private ApiUserMapper apiUserMapper;

    /** 系统别字典查询 Mapper */
    @Resource
    private ApiSystemMapper apiSystemMapper;

    /** 存量流程服务（下线/删除沿用既有语义，保证行为一致） */
    @Resource
    private ProcService procService;

    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer createModel(String loginUser, DesignerCreateRequest request) {
        LOGGER.debug("进入新版设计器新建模型，loginUser={}, request={}", loginUser, request);
        if (request == null) {
            throw new IllegalArgumentException("参数错误：请求体不能为空");
        }
        rejectBlank(loginUser, "登录人不能为空");
        String name = normalizeRequired(request.getName(), "流程名称", MAX_NAME_LENGTH);
        String description = normalizeOptional(request.getDescription(), "流程描述", MAX_DESCRIPTION_LENGTH);
        Integer systemId = request.getSystemId();
        if (systemId == null || systemId.intValue() <= 0) {
            throw new IllegalArgumentException("参数错误：systemId 必须是正整数");
        }
        validateSystemExists(systemId);

        Model model = repositoryService.newModel();
        model.setName(name);
        model.setCategory(CATEGORY_BPMN2);
        model.setMetaInfo(buildMetaInfo(name, 1, description));
        repositoryService.saveModel(model);
        String modelId = model.getId();
        if (modelId == null || modelId.trim().isEmpty()) {
            throw new IllegalStateException("创建模型失败：未生成模型 id");
        }
        String initialXml = buildInitialXml(modelId, name);
        repositoryService.addModelEditorSource(modelId, initialXml.getBytes(StandardCharsets.UTF_8));

        ModelDetail detail = new ModelDetail();
        detail.setModelId(modelId);
        detail.setCreUserId(loginUser);
        detail.setModUserId(loginUser);
        detail.setSystemId(String.valueOf(systemId));
        detail.setDepStatus(STATUS_UNDEPLOYED);
        detail.setDataStatus(DATA_STATUS_VALID);
        modelMapper.addModelDetail(detail);

        Integer resultId = parseModelId(modelId);
        LOGGER.debug("结束新版设计器新建模型，modelId={}", resultId);
        return resultId;
    }

    @Override
    public DesignerModelVo getModelXml(String modelId) {
        LOGGER.debug("进入新版设计器读取 XML，modelId={}", modelId);
        Model model = requireBpmn2Model(modelId);
        byte[] bytes = repositoryService.getModelEditorSource(model.getId());
        String xml = bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8);
        return toModelVo(model, xml);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DesignerModelVo saveModelXml(String modelId, DesignerSaveRequest request) {
        LOGGER.debug("进入新版设计器保存 XML，modelId={}", modelId);
        if (request == null) {
            throw new IllegalArgumentException("参数错误：请求体不能为空");
        }
        Model model = requireBpmn2Model(modelId);
        String id = model.getId();
        if (isDeployed(model, id)) {
            throw new IllegalStateException("流程已被部署，不能保存修改！");
        }
        String name = normalizeRequired(request.getName(), "流程名称", MAX_NAME_LENGTH);
        String description = normalizeOptional(request.getDescription(), "流程描述", MAX_DESCRIPTION_LENGTH);
        String xml = request.getXml();
        if (xml == null || xml.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：xml 不能为空");
        }
        if (xml.length() > MAX_XML_LENGTH) {
            throw new IllegalArgumentException("参数错误：xml 长度不能超过 " + MAX_XML_LENGTH + " 字符");
        }
        validateBpmnXml(xml);

        ObjectNode meta = readMetaInfo(model.getMetaInfo());
        meta.put(META_NAME, name);
        meta.put(META_DESCRIPTION, description == null ? "" : description);
        if (!meta.has(META_REVISION)) {
            meta.put(META_REVISION, 1);
        }
        model.setName(name);
        model.setMetaInfo(meta.toString());
        repositoryService.saveModel(model);
        repositoryService.addModelEditorSource(id, xml.getBytes(StandardCharsets.UTF_8));
        saveThumbnail(id, request.getSvg());

        DesignerModelVo vo = new DesignerModelVo();
        vo.setModelId(parseModelId(id));
        vo.setName(name);
        vo.setDescription(description);
        vo.setSystemId(findSystemId(id));
        vo.setCategory(CATEGORY_BPMN2);
        vo.setDeployed(Boolean.FALSE);
        vo.setXml(xml);
        LOGGER.debug("结束新版设计器保存 XML，modelId={}", id);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DesignerDeployVo deployModel(String modelId) {
        LOGGER.debug("进入新版设计器部署，modelId={}", modelId);
        Model model = requireBpmn2Model(modelId);
        String id = model.getId();
        if (isDeployed(model, id)) {
            throw new IllegalStateException("该流程已被部署，不能重复部署！");
        }
        byte[] source = repositoryService.getModelEditorSource(id);
        if (source == null || source.length == 0) {
            throw new IllegalStateException("模型 XML 为空，无法部署！");
        }
        String xml = new String(source, StandardCharsets.UTF_8);
        if (xml.trim().isEmpty()) {
            throw new IllegalStateException("模型 XML 为空，无法部署！");
        }
        BpmnModel bpmnModel = validateBpmnXml(xml);
        String processKey = bpmnModel.getMainProcess().getId();
        if (processKey == null || processKey.trim().isEmpty()) {
            throw new IllegalArgumentException("流程定义缺少 process id，无法部署！");
        }

        String modelName = model.getName() == null ? id : model.getName();
        String resourceName = safeResourceName(modelName) + ".bpmn20.xml";
        Deployment deployment;
        try {
            deployment = repositoryService.createDeployment()
                    .name(modelName)
                    .addInputStream(resourceName, new ByteArrayInputStream(source))
                    .deploy();
        } catch (Exception e) {
            LOGGER.error("新版设计器部署失败，modelId={}", id, e);
            throw new IllegalStateException("部署失败：" + safeMessage(e));
        }
        modelMapper.updateDepId(deployment.getId(), id);
        modelMapper.updateDepStat(STATUS_DEPLOYED, id);

        DesignerDeployVo vo = new DesignerDeployVo();
        vo.setDeploymentId(deployment.getId());
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deployment.getId()).singleResult();
        if (processDefinition != null) {
            // 把“系统别”落到流程定义分类与治理元数据，供运行时按系统匹配通知策略、待办推送
            applySystemOwnership(model, id, processDefinition);
            vo.setProcessDefinitionId(processDefinition.getId());
            vo.setProcessDefinitionKey(processDefinition.getKey());
            vo.setVersion(processDefinition.getVersion());
        }
        LOGGER.debug("结束新版设计器部署，modelId={}, deploymentId={}", id, deployment.getId());
        return vo;
    }

    @Override
    public DesignerTraceVo trace(String procInstId) {
        LOGGER.debug("进入新版设计器追踪查询，procInstId={}", procInstId);
        if (procInstId == null || procInstId.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：procInstId 不能为空");
        }
        HistoricProcessInstance instance = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(procInstId).singleResult();
        if (instance == null) {
            throw new IllegalStateException("流程实例不存在！");
        }
        String procDefId = instance.getProcessDefinitionId();
        ProcessDefinition definition = procDefId == null ? null
                : repositoryService.createProcessDefinitionQuery().processDefinitionId(procDefId).singleResult();

        DesignerTraceVo vo = new DesignerTraceVo();
        vo.setProcInstId(procInstId);
        vo.setProcDefId(procDefId);
        if (definition != null) {
            vo.setProcDefKey(definition.getKey());
            vo.setProcDefName(definition.getName());
            vo.setModelId(findModelIdByDeployment(definition.getDeploymentId()));
        }
        if (vo.getProcDefName() == null) {
            vo.setProcDefName(instance.getProcessDefinitionName());
        }
        vo.setXml(readProcessXml(procDefId, instance));
        vo.setComments(readComments(procInstId));
        vo.setActiveNodeIds(readActiveNodeIds(procInstId));
        vo.setHistoryNodeIds(readHistoryNodeIds(procInstId));
        LOGGER.debug("结束新版设计器追踪查询，procInstId={}", procInstId);
        return vo;
    }

    @Override
    public DesignerDictVo dict() {
        DesignerDictVo vo = new DesignerDictVo();
        vo.setParticipantTypes(Arrays.asList(
                new DesignerOptionVo("BPM", "流程变量"),
                new DesignerOptionVo("DEPT", "部门/组织领导"),
                new DesignerOptionVo("ROLE", "角色"),
                new DesignerOptionVo("NODE", "指定节点审批人"),
                new DesignerOptionVo("ROLEGRP", "角色组"),
                new DesignerOptionVo("CLAZZ", "自定义类")
        ));
        vo.setCcTypes(Arrays.asList(
                new DesignerOptionVo("USER", "指定用户"),
                new DesignerOptionVo("ROLE", "指定角色"),
                new DesignerOptionVo("STARTER", "流程发起人"),
                new DesignerOptionVo("SUBMITTER", "提交人"),
                new DesignerOptionVo("VAR", "流程变量")
        ));
        List<ParticipantVo> users = apiUserMapper.listUsers(null);
        vo.setUsers(users == null ? new ArrayList<ParticipantVo>() : users);
        // 本地身份不维护角色/部门表（见 LocalIdentityProvider），接入远程身份后可补齐
        vo.setRoles(new ArrayList<DesignerOptionVo>());
        vo.setDepartments(new ArrayList<DesignerOptionVo>());
        List<SystemType> systems = apiSystemMapper.listSystems();
        vo.setSystems(systems == null ? new ArrayList<SystemType>() : systems);
        return vo;
    }

    @Override
    public byte[] getThumbnail(String modelId) {
        Model model = requireBpmn2Model(modelId);
        return repositoryService.getModelEditorSourceExtra(model.getId());
    }

    /**
     * 将前端 bpmn-js 导出的 SVG 经 Batik 转成 PNG 缩略图，存入 MODEL_EDITOR_SOURCE_EXTRA_。
     *
     * <p>缩略图属于增强信息：SVG 为空或转码失败只记警告，不阻断 XML 保存。</p>
     *
     * @param modelId 模型 id
     * @param svg     SVG 文本（可为空）
     */
    private void saveThumbnail(String modelId, String svg) {
        if (svg == null || svg.trim().isEmpty()) {
            return;
        }
        try {
            PNGTranscoder transcoder = new PNGTranscoder();
            transcoder.addTranscodingHint(PNGTranscoder.KEY_HEIGHT, Float.valueOf(160f));
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            transcoder.transcode(
                    new TranscoderInput(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8))),
                    new TranscoderOutput(out));
            byte[] png = out.toByteArray();
            if (png.length > 0) {
                repositoryService.addModelEditorSourceExtra(modelId, png);
                LOGGER.debug("生成模型缩略图成功，modelId={}, bytes={}", modelId, png.length);
            }
        } catch (Exception e) {
            LOGGER.warn("生成模型缩略图失败（不影响 XML 保存），modelId={}: {}", modelId, e.getMessage());
        }
    }

    /**
     * 查询并校验模型存在且为新版 bpmn2 格式（旧设计器模型不允许被新接口写入/读取）。
     *
     * @param modelId 模型 id
     * @return Activiti 模型对象
     */
    private Model requireBpmn2Model(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：modelId 不能为空");
        }
        String trimmedId = modelId.trim();
        if (!trimmedId.matches("^\\d+$")) {
            throw new IllegalArgumentException("参数错误：modelId 必须是数字");
        }
        Model model = repositoryService.getModel(trimmedId);
        if (model == null) {
            throw new IllegalStateException("模型不存在！");
        }
        if (!CATEGORY_BPMN2.equals(model.getCategory())) {
            throw new IllegalStateException("该模型不是新版设计器格式（经典版设计器创建），请使用经典版设计器打开！");
        }
        return model;
    }

    /**
     * 查询模型是否已部署。
     *
     * @param model   Activiti 模型
     * @param modelId 模型 id
     * @return true 表示已部署
     */
    private boolean isDeployed(Model model, String modelId) {
        if (model.getDeploymentId() != null && !model.getDeploymentId().trim().isEmpty()) {
            return true;
        }
        return STATUS_DEPLOYED.equals(modelMapper.checkDepStat(modelId));
    }

    /**
     * 将模型对象转为读取 VO。
     *
     * @param model Activiti 模型
     * @param xml   BPMN XML
     * @return 读取 VO
     */
    private DesignerModelVo toModelVo(Model model, String xml) {
        ObjectNode meta = readMetaInfo(model.getMetaInfo());
        DesignerModelVo vo = new DesignerModelVo();
        vo.setModelId(parseModelId(model.getId()));
        vo.setName(model.getName());
        JsonNode descriptionNode = meta.get(META_DESCRIPTION);
        vo.setDescription(descriptionNode == null || descriptionNode.isNull() ? null : descriptionNode.asText());
        vo.setSystemId(findSystemId(model.getId()));
        vo.setCategory(model.getCategory());
        vo.setDeployed(Boolean.valueOf(isDeployed(model, model.getId())));
        vo.setXml(xml);
        return vo;
    }

    /**
     * 读取模型所属系统别 id。
     *
     * @param modelId 模型 id
     * @return 系统别 id，查不到或非数字返回 null
     */
    private Integer findSystemId(String modelId) {
        ProcModel procModel = modelMapper.findModelById(modelId);
        if (procModel == null || procModel.getSystemId() == null) {
            return null;
        }
        try {
            return Integer.valueOf(procModel.getSystemId().trim());
        } catch (NumberFormatException e) {
            LOGGER.warn("模型 {} 的 systemId 非数字：{}", modelId, procModel.getSystemId());
            return null;
        }
    }

    /**
     * 校验系统别存在（复用 /api/systems 数据源 act_system）。
     *
     * @param systemId 系统别 id
     */
    private void validateSystemExists(Integer systemId) {
        List<SystemType> systems = apiSystemMapper.listSystems();
        if (systems != null) {
            for (SystemType system : systems) {
                if (system != null && String.valueOf(systemId).equals(system.getId())) {
                    return;
                }
            }
        }
        throw new IllegalArgumentException("参数错误：所属系统别不存在");
    }

    /**
     * 部署后写入流程归属：引擎侧 ACT_RE_PROCDEF.CATEGORY_ 与治理表 bpm_process_definition_meta。
     *
     * <p>此前只写了部署（DEPLOYMENT）的 category，运行时按流程定义取系统别时拿到的是
     * BPMN 命名空间，导致通知策略、待办推送、超时策略按系统匹配全部落到 GLOBAL。</p>
     */
    private void applySystemOwnership(Model model, String modelId, ProcessDefinition definition) {
        String systemCode = null;
        try {
            Integer systemId = findSystemId(modelId);
            if (systemId != null) {
                List<SystemType> systems = apiSystemMapper.listSystems();
                if (systems != null) {
                    for (SystemType system : systems) {
                        if (system != null && String.valueOf(systemId).equals(system.getId())) {
                            systemCode = system.getSysCode();
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("解析模型 {} 的归属系统失败：{}", modelId, e.getMessage());
        }
        if (systemCode == null || systemCode.trim().isEmpty()) {
            LOGGER.warn("模型 {} 未配置归属系统，流程定义 {} 的系统别按 GLOBAL 处理", modelId, definition.getId());
            return;
        }
        String code = systemCode.trim();
        try {
            repositoryService.setProcessDefinitionCategory(definition.getId(), code);
        } catch (Exception e) {
            LOGGER.warn("写入流程定义分类失败 defId={}：{}", definition.getId(), e.getMessage());
        }
        if (jdbcTemplate == null) {
            return;
        }
        try {
            jdbcTemplate.update("UPDATE bpm_process_definition_meta SET status = 'SUPERSEDED', updated_at = NOW() "
                    + "WHERE system_code = ? AND process_key = ? AND status = 'ACTIVE'", code, definition.getKey());
            jdbcTemplate.update("INSERT INTO bpm_process_definition_meta "
                            + "(id, system_code, process_key, process_name, definition_id, deployment_id, version, status, created_by, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, NOW(), NOW())",
                    java.util.UUID.randomUUID().toString(), code, definition.getKey(), definition.getName(),
                    definition.getId(), definition.getDeploymentId(), definition.getVersion(), "designer");
        } catch (Exception e) {
            LOGGER.warn("写入流程定义治理元数据失败 defId={}：{}", definition.getId(), e.getMessage());
        }
    }

    /**
     * 读取流程定义 XML（优先部署资源原文，失败时由 BpmnModel 回写）。
     *
     * @param procDefId 流程定义 id
     * @param instance  历史实例（兜底名称用）
     * @return XML 文本
     */
    private String readProcessXml(String procDefId, HistoricProcessInstance instance) {
        if (procDefId != null) {
            InputStream in = null;
            try {
                in = repositoryService.getProcessModel(procDefId);
                if (in != null) {
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int len;
                    while ((len = in.read(buffer)) != -1) {
                        out.write(buffer, 0, len);
                    }
                    return new String(out.toByteArray(), StandardCharsets.UTF_8);
                }
            } catch (Exception e) {
                LOGGER.warn("读取流程定义资源失败，尝试由 BpmnModel 回写，procDefId={}", procDefId, e);
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignore) {
                        // ignore
                    }
                }
            }
            try {
                BpmnModel bpmnModel = repositoryService.getBpmnModel(procDefId);
                if (bpmnModel != null) {
                    return new String(new BpmnXMLConverter().convertToXML(bpmnModel), StandardCharsets.UTF_8);
                }
            } catch (Exception e) {
                LOGGER.warn("由 BpmnModel 回写 XML 失败，procDefId={}", procDefId, e);
            }
        }
        LOGGER.warn("未能读取流程定义 XML，procInstId={}", instance == null ? null : instance.getId());
        return "";
    }

    /**
     * 读取流程实例评论。
     *
     * @param procInstId 流程实例 id
     * @return 评论列表
     */
    private List<DesignerCommentVo> readComments(String procInstId) {
        List<DesignerCommentVo> result = new ArrayList<DesignerCommentVo>();
        List<Comment> comments;
        try {
            comments = taskService.getProcessInstanceComments(procInstId);
        } catch (Exception e) {
            LOGGER.warn("读取流程实例评论失败，procInstId={}", procInstId, e);
            return result;
        }
        if (comments == null) {
            return result;
        }
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (Comment comment : comments) {
            if (comment == null) {
                continue;
            }
            DesignerCommentVo vo = new DesignerCommentVo();
            vo.setId(comment.getId());
            vo.setTaskId(comment.getTaskId());
            vo.setNodeId(resolveTaskNodeId(comment.getTaskId()));
            vo.setUserId(comment.getUserId());
            vo.setTime(comment.getTime() == null ? null : formatter.format(comment.getTime()));
            vo.setMessage(comment.getFullMessage());
            vo.setFullMessage(comment.getFullMessage());
            result.add(vo);
        }
        return result;
    }

    /**
     * 读取当前活动节点 id 列表（运行中任务对应 taskDefinitionKey 去重）。
     *
     * @param procInstId 流程实例 id
     * @return 活动节点 id 列表
     */
    private List<String> readActiveNodeIds(String procInstId) {
        List<String> result = new ArrayList<String>();
        List<Task> tasks;
        try {
            tasks = taskService.createTaskQuery().processInstanceId(procInstId).list();
        } catch (Exception e) {
            LOGGER.warn("读取流程实例活动任务失败，procInstId={}", procInstId, e);
            return result;
        }
        if (tasks == null) {
            return result;
        }
        Set<String> keys = new LinkedHashSet<String>();
        for (Task task : tasks) {
            if (task != null && task.getTaskDefinitionKey() != null) {
                keys.add(task.getTaskDefinitionKey());
            }
        }
        result.addAll(keys);
        return result;
    }

    /**
     * 读取历史节点 id 列表（ACT_HI_ACTINST 去重，不含顺序流，用于追踪态历史节点着色）。
     *
     * @param procInstId 流程实例 id
     * @return 历史节点 id 列表
     */
    private List<String> readHistoryNodeIds(String procInstId) {
        Set<String> keys = new LinkedHashSet<String>();
        try {
            List<HistoricActivityInstance> activities = historyService.createHistoricActivityInstanceQuery()
                    .processInstanceId(procInstId).list();
            if (activities != null) {
                for (HistoricActivityInstance activity : activities) {
                    if (activity == null || activity.getActivityId() == null) {
                        continue;
                    }
                    String type = activity.getActivityType();
                    if ("sequenceFlow".equalsIgnoreCase(type)) {
                        continue;
                    }
                    keys.add(activity.getActivityId());
                }
            }
        } catch (Exception e) {
            LOGGER.warn("读取流程实例历史节点失败，procInstId={}", procInstId, e);
        }
        return new ArrayList<String>(keys);
    }

    /**
     * 解析评论所属任务对应的 BPMN 节点 id（taskDefinitionKey）。
     *
     * @param taskId 任务 id
     * @return 节点 id，解析不到返回 null
     */
    private String resolveTaskNodeId(String taskId) {
        if (taskId == null || taskId.trim().isEmpty()) {
            return null;
        }
        try {
            HistoricTaskInstance historicTask = historyService.createHistoricTaskInstanceQuery()
                    .taskId(taskId).singleResult();
            if (historicTask != null && historicTask.getTaskDefinitionKey() != null) {
                return historicTask.getTaskDefinitionKey();
            }
        } catch (Exception e) {
            LOGGER.debug("按历史任务解析节点失败，taskId={}：{}", taskId, e.getMessage());
        }
        try {
            Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
            if (task != null) {
                return task.getTaskDefinitionKey();
            }
        } catch (Exception e) {
            LOGGER.debug("按运行任务解析节点失败，taskId={}：{}", taskId, e.getMessage());
        }
        return null;
    }

    /**
     * 按部署 id 反查模型 id。
     *
     * @param deploymentId 部署 id
     * @return 模型 id，查不到返回 null
     */
    private Integer findModelIdByDeployment(String deploymentId) {
        if (deploymentId == null || deploymentId.trim().isEmpty()) {
            return null;
        }
        try {
            List<Model> models = repositoryService.createModelQuery().deploymentId(deploymentId).list();
            if (models == null || models.isEmpty() || models.get(0) == null) {
                return null;
            }
            return parseModelId(models.get(0).getId());
        } catch (Exception e) {
            LOGGER.warn("按部署反查模型失败，deploymentId={}", deploymentId, e);
            return null;
        }
    }

    /**
     * 校验 BPMN XML 可解析且包含主流程。
     *
     * @param xml BPMN XML
     * @return 解析后的 BpmnModel
     */
    private BpmnModel validateBpmnXml(String xml) {
        final byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        BpmnModel bpmnModel;
        try {
            bpmnModel = new BpmnXMLConverter().convertToBpmnModel(new InputStreamProvider() {
                @Override
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(bytes);
                }
            }, false, false);
        } catch (Exception e) {
            throw new IllegalArgumentException("BPMN XML 解析失败：" + safeMessage(e));
        }
        if (bpmnModel == null || bpmnModel.getMainProcess() == null) {
            throw new IllegalArgumentException("流程定义不能为空！");
        }
        return bpmnModel;
    }

    /**
     * 生成新建模型的初始 XML（仅含空流程，画布中由用户拖拽节点）。
     *
     * @param modelId     模型 id
     * @param processName 流程名称
     * @return BPMN 2.0 XML
     */
    private String buildInitialXml(String modelId, String processName) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" ")
                .append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
                .append("xmlns:activiti=\"http://activiti.org/bpmn\" ")
                .append("xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\" ")
                .append("xmlns:omgdc=\"http://www.omg.org/spec/DD/20100524/DC\" ")
                .append("xmlns:omgdi=\"http://www.omg.org/spec/DD/20100524/DI\" ")
                .append("typeLanguage=\"http://www.w3.org/2001/XMLSchema\" ")
                .append("expressionLanguage=\"http://www.w3.org/1999/XPath\" ")
                .append("targetNamespace=\"http://www.activiti.org/processdef\">\n");
        sb.append("  <process id=\"process_").append(modelId).append("\" name=\"")
                .append(escapeXml(processName)).append("\" isExecutable=\"true\" />\n");
        // bpmn-js 要求存在 BPMNDiagram/DI 才能渲染；空 Plane 表示可拖拽的空画布
        sb.append("  <bpmndi:BPMNDiagram id=\"BPMNDiagram_process_").append(modelId).append("\">\n");
        sb.append("    <bpmndi:BPMNPlane id=\"BPMNPlane_process_").append(modelId)
                .append("\" bpmnElement=\"process_").append(modelId).append("\" />\n");
        sb.append("  </bpmndi:BPMNDiagram>\n");
        sb.append("</definitions>\n");
        return sb.toString();
    }

    /**
     * 构造 metaInfo JSON 字符串。
     *
     * @param name        名称
     * @param revision    版本号
     * @param description 描述
     * @return metaInfo JSON
     */
    private String buildMetaInfo(String name, int revision, String description) {
        ObjectNode meta = OBJECT_MAPPER.createObjectNode();
        meta.put(META_NAME, name);
        meta.put(META_REVISION, revision);
        meta.put(META_DESCRIPTION, description == null ? "" : description);
        return meta.toString();
    }

    /**
     * 读取 metaInfo，解析失败时返回空对象。
     *
     * @param metaInfo metaInfo JSON 字符串
     * @return ObjectNode
     */
    private ObjectNode readMetaInfo(String metaInfo) {
        if (metaInfo != null && !metaInfo.trim().isEmpty()) {
            try {
                JsonNode node = OBJECT_MAPPER.readTree(metaInfo);
                if (node != null && node.isObject()) {
                    return (ObjectNode) node;
                }
            } catch (Exception e) {
                LOGGER.warn("model metaInfo 解析失败，按空对象处理：{}", metaInfo);
            }
        }
        return OBJECT_MAPPER.createObjectNode();
    }

    /**
     * 校验必填文本并返回 trim 后结果。
     *
     * @param value     原值
     * @param fieldName 字段中文名
     * @param maxLength 最大长度
     * @return trim 后的值
     */
    private String normalizeRequired(String value, String fieldName, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：" + fieldName + "不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("参数错误：" + fieldName + "长度不能超过 " + maxLength + " 字符");
        }
        return trimmed;
    }

    /**
     * 校验可选文本并返回 trim 后结果（空则返回 null）。
     *
     * @param value     原值
     * @param fieldName 字段中文名
     * @param maxLength 最大长度
     * @return trim 后的值或 null
     */
    private String normalizeOptional(String value, String fieldName, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("参数错误：" + fieldName + "长度不能超过 " + maxLength + " 字符");
        }
        return trimmed;
    }

    /**
     * 断言字符串非空。
     *
     * @param value   值
     * @param message 错误提示
     */
    private void rejectBlank(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：" + message);
        }
    }

    /**
     * 解析模型 id 为整数。
     *
     * @param modelId 模型 id 字符串
     * @return 整数 id
     */
    private Integer parseModelId(String modelId) {
        try {
            return Integer.valueOf(modelId.trim());
        } catch (Exception e) {
            throw new IllegalStateException("模型 id 非法：" + modelId);
        }
    }

    /**
     * 生成安全的部署资源文件名前缀。
     *
     * @param modelName 模型名称
     * @return 去除路径分隔符后的名称
     */
    private String safeResourceName(String modelName) {
        String safe = modelName == null ? "process" : modelName.trim();
        if (safe.isEmpty()) {
            safe = "process";
        }
        return safe.replace('/', '_').replace('\\', '_');
    }

    /**
     * XML 文本转义。
     *
     * @param text 原文
     * @return 转义结果
     */
    private String escapeXml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    /**
     * 取异常提示，空值兜底为异常类名。
     *
     * @param e 异常
     * @return 提示文本
     */
    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer importModel(String loginUser, DesignerImportRequest request) throws Exception {
        if (request == null) {
            throw new IllegalArgumentException("参数错误：请求体不能为空");
        }
        rejectBlank(loginUser, "登录人不能为空");
        String xml = request.getXml();
        if (xml == null || xml.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：导入文件内容不能为空");
        }
        if (xml.length() > MAX_XML_LENGTH) {
            throw new IllegalArgumentException("参数错误：BPMN 文件长度不能超过 " + MAX_XML_LENGTH + " 字符");
        }
        String name = request.getName();
        if (name == null || name.trim().isEmpty()) {
            name = deriveNameFromFileName(request.getFileName());
        }
        name = normalizeRequired(name, "流程名称", MAX_NAME_LENGTH);
        String description = normalizeOptional(request.getDescription(), "流程描述", MAX_DESCRIPTION_LENGTH);
        Integer systemId = request.getSystemId();
        if (systemId == null || systemId.intValue() <= 0) {
            throw new IllegalArgumentException("参数错误：systemId 必须是正整数");
        }
        validateSystemExists(systemId);
        BpmnModel parsed = validateBpmnXml(xml);
        if (parsed.getLocationMap().isEmpty() && parsed.getFlowLocationMap().isEmpty()) {
            throw new IllegalArgumentException("BPMN 文件缺少图形坐标信息（DI），无法导入设计器");
        }
        long sameNameCount = repositoryService.createModelQuery().modelName(name).count();
        if (sameNameCount > 0) {
            throw new IllegalArgumentException("流程名称已存在：" + name);
        }

        Model model = repositoryService.newModel();
        model.setName(name);
        model.setCategory(CATEGORY_BPMN2);
        model.setMetaInfo(buildMetaInfo(name, 1, description));
        repositoryService.saveModel(model);
        String modelId = model.getId();
        repositoryService.addModelEditorSource(modelId, xml.getBytes(StandardCharsets.UTF_8));

        ModelDetail detail = new ModelDetail();
        detail.setModelId(modelId);
        detail.setCreUserId(loginUser);
        detail.setModUserId(loginUser);
        detail.setSystemId(String.valueOf(systemId));
        detail.setDepStatus(STATUS_UNDEPLOYED);
        detail.setDataStatus(DATA_STATUS_VALID);
        modelMapper.addModelDetail(detail);
        return parseModelId(modelId);
    }

    @Override
    public byte[] exportModel(String modelId) throws Exception {
        Model model = requireBpmn2Model(modelId);
        byte[] bytes = repositoryService.getModelEditorSource(model.getId());
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("流程内容为空，无法导出");
        }
        return bytes;
    }

    @Override
    public void checkModelName(String name, Integer systemId) {
        LOGGER.debug("进入新版设计器校验流程名称，name={}, systemId={}", name, systemId);
        String normalized = normalizeRequired(name, "流程名称", MAX_NAME_LENGTH);
        if (systemId == null || systemId.intValue() <= 0) {
            throw new IllegalArgumentException("参数错误：systemId 必须是正整数");
        }
        validateSystemExists(systemId);
        int count = modelMapper.findBySysidAndName(normalized, String.valueOf(systemId));
        if (count > 0) {
            LOGGER.debug("流程名称重复，name={}, systemId={}", normalized, systemId);
            throw new BusinessException("流程名称重复，操作失败！");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer copyModel(String loginUser, String sourceModelId, DesignerCopyRequest request) throws Exception {
        LOGGER.debug("进入新版设计器复制模型，loginUser={}, sourceModelId={}", loginUser, sourceModelId);
        rejectBlank(loginUser, "登录人不能为空");
        if (request == null) {
            throw new IllegalArgumentException("参数错误：请求体不能为空");
        }
        Model source = requireBpmn2Model(sourceModelId);
        String name = normalizeRequired(request.getName(), "流程名称", MAX_NAME_LENGTH);
        Integer systemId = request.getSystemId() == null ? findSystemId(source.getId()) : request.getSystemId();
        if (systemId == null || systemId.intValue() <= 0) {
            throw new IllegalArgumentException("参数错误：systemId 必须是正整数");
        }
        validateSystemExists(systemId);
        String description = request.getDescription();
        if (description == null || description.trim().isEmpty()) {
            JsonNode descriptionNode = readMetaInfo(source.getMetaInfo()).get(META_DESCRIPTION);
            description = descriptionNode == null || descriptionNode.isNull() ? null : descriptionNode.asText();
        }
        description = normalizeOptional(description, "流程描述", MAX_DESCRIPTION_LENGTH);
        checkModelName(name, systemId);

        byte[] sourceBytes = repositoryService.getModelEditorSource(source.getId());
        if (sourceBytes == null || sourceBytes.length == 0) {
            throw new BusinessException("源流程内容为空，无法复制！");
        }
        String sourceXml = new String(sourceBytes, StandardCharsets.UTF_8);

        Model model = repositoryService.newModel();
        model.setName(name);
        model.setCategory(CATEGORY_BPMN2);
        model.setMetaInfo(buildMetaInfo(name, 1, description));
        repositoryService.saveModel(model);
        String newModelId = model.getId();
        if (newModelId == null || newModelId.trim().isEmpty()) {
            throw new IllegalStateException("复制模型失败：未生成模型 id");
        }
        String copiedXml = rewriteProcessIdentity(sourceXml, newModelId, name, sourceXml);
        validateBpmnXml(copiedXml);
        repositoryService.addModelEditorSource(newModelId, copiedXml.getBytes(StandardCharsets.UTF_8));

        byte[] sourceExtra = repositoryService.getModelEditorSourceExtra(source.getId());
        if (sourceExtra != null && sourceExtra.length > 0) {
            repositoryService.addModelEditorSourceExtra(newModelId, sourceExtra);
        }

        ModelDetail detail = new ModelDetail();
        detail.setModelId(newModelId);
        detail.setCreUserId(loginUser);
        detail.setModUserId(loginUser);
        detail.setSystemId(String.valueOf(systemId));
        detail.setDepStatus(STATUS_UNDEPLOYED);
        detail.setDataStatus(DATA_STATUS_VALID);
        modelMapper.addModelDetail(detail);

        Integer resultId = parseModelId(newModelId);
        LOGGER.debug("结束新版设计器复制模型，sourceModelId={}, newModelId={}", sourceModelId, resultId);
        return resultId;
    }

    @Override
    public DesignerModelStatVo modelStat(String modelId) {
        LOGGER.debug("进入新版设计器查询模型状态，modelId={}", modelId);
        String id = requireModelIdText(modelId);
        Model model = repositoryService.getModel(id);
        ProcModel procModel = modelMapper.findModelById(id);
        if (model == null && procModel == null) {
            throw new BusinessException("该流程不存在，操作失败！");
        }
        boolean deployed = model != null && model.getDeploymentId() != null && !model.getDeploymentId().trim().isEmpty();
        if (!deployed) {
            deployed = STATUS_DEPLOYED.equals(modelMapper.checkDepStat(id));
        }
        int runningTaskCount = modelMapper.findTaskByModelId(id);

        DesignerModelStatVo vo = new DesignerModelStatVo();
        vo.setModelId(parseModelId(id));
        vo.setDeployed(Boolean.valueOf(deployed));
        vo.setRunningTaskCount(Integer.valueOf(runningTaskCount));
        vo.setEditable(Boolean.valueOf(!deployed));
        vo.setOfflineable(Boolean.valueOf(deployed));
        vo.setDeletable(Boolean.valueOf(!deployed));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offlineModel(String modelId) throws Exception {
        LOGGER.debug("进入新版设计器下线模型，modelId={}", modelId);
        String id = requireModelIdText(modelId);
        if (repositoryService.getModel(id) == null) {
            throw new BusinessException("该流程不存在，操作失败！");
        }
        procService.offlineModelById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteModel(String modelId) throws Exception {
        LOGGER.debug("进入新版设计器删除模型，modelId={}", modelId);
        String id = requireModelIdText(modelId);
        if (repositoryService.getModel(id) == null) {
            throw new BusinessException("流程定义不存在,请刷新浏览器！");
        }
        procService.deleteModel(id);
    }

    /**
     * 校验并返回合法的模型 id 文本。
     *
     * @param modelId 模型 id
     * @return 去空白后的模型 id
     */
    private String requireModelIdText(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) {
            throw new IllegalArgumentException("参数错误：modelId 不能为空");
        }
        String trimmedId = modelId.trim();
        if (!trimmedId.matches("^\\d+$")) {
            throw new IllegalArgumentException("参数错误：modelId 必须是数字");
        }
        return trimmedId;
    }

    /**
     * 复制时重写流程定义标识：process 的 id/name，以及 BPMNPlane 的 bpmnElement 指向。
     *
     * <p>不重新序列化 BPMN 模型（避免丢失 bpmn-js 自定义扩展属性），只做标签级文本替换。</p>
     *
     * @param xml         源 XML
     * @param newModelId  新模型 id
     * @param processName 新流程名称
     * @param originalXml 源 XML（用于定位旧流程 id）
     * @return 重写后的 XML
     */
    private String rewriteProcessIdentity(String xml, String newModelId, String processName, String originalXml) {
        java.util.regex.Pattern pattern =
                java.util.regex.Pattern.compile("<((?:[A-Za-z0-9_]+:)?process)\\b([^>]*)>");
        java.util.regex.Matcher matcher = pattern.matcher(xml);
        if (!matcher.find()) {
            throw new BusinessException("源流程缺少 process 节点，无法复制！");
        }
        String originalAttrs = matcher.group(2);
        java.util.regex.Matcher idMatcher =
                java.util.regex.Pattern.compile("\\sid\\s*=\\s*\"([^\"]*)\"").matcher(originalAttrs);
        String oldProcessId = idMatcher.find() ? idMatcher.group(1) : null;

        String newProcessId = "process_" + newModelId;
        String newAttrs = replaceXmlAttribute(originalAttrs, "id", newProcessId);
        newAttrs = replaceXmlAttribute(newAttrs, "name", processName);
        String newOpening = "<" + matcher.group(1) + newAttrs + ">";
        String result = xml.substring(0, matcher.start()) + newOpening + xml.substring(matcher.end());

        if (oldProcessId != null && !oldProcessId.isEmpty() && !oldProcessId.equals(newProcessId)) {
            result = result.replace("bpmnElement=\"" + oldProcessId + "\"", "bpmnElement=\"" + newProcessId + "\"");
        }
        LOGGER.debug("复制模型重写流程标识，oldProcessId={}, newProcessId={}", oldProcessId, newProcessId);
        return result;
    }

    /**
     * 替换或追加 XML 开始标签中的属性值。
     *
     * @param attrs    开始标签的属性串
     * @param attrName 属性名
     * @param value    新值
     * @return 替换后的属性串
     */
    private String replaceXmlAttribute(String attrs, String attrName, String value) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(\\s" + attrName + "\\s*=\\s*\")([^\"]*)(\")")
                .matcher(attrs);
        if (matcher.find()) {
            return attrs.substring(0, matcher.start(2)) + escapeXml(value) + attrs.substring(matcher.end(2));
        }
        return attrs + " " + attrName + "=\"" + escapeXml(value) + "\"";
    }

    private String deriveNameFromFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        String base = fileName.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("(?i)\\.bpmn20\\.xml$", "").replaceAll("(?i)\\.bpmn$", "");
        return base.trim();
    }}

