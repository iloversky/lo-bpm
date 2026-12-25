package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.DesignerCopyRequest;
import com.cxt.api.dto.DesignerCreateRequest;
import com.cxt.api.dto.DesignerImportRequest;
import com.cxt.api.dto.DesignerSaveRequest;
import com.cxt.api.service.DesignerService;
import com.cxt.api.service.impl.DesignerServiceImpl;
import com.cxt.vo.DesignerDeployVo;
import com.cxt.vo.DesignerDictVo;
import com.cxt.vo.DesignerModelStatVo;
import com.cxt.vo.DesignerModelVo;
import com.cxt.vo.DesignerTraceVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;

/**
 * 新版流程设计器接口（三期 D-03/D-04，全部新增，不改存量接口）。
 *
 * <ul>
 *   <li>POST /api/designer/models                       新建模型（name/description/systemId）</li>
 *   <li>GET  /api/designer/models/{id}/xml              读取模型 XML 与元信息</li>
 *   <li>PUT  /api/designer/models/{id}/xml              保存 XML 并同步名称/描述</li>
 *   <li>POST /api/designer/models/{id}/deploy           XML 直部署</li>
 *   <li>GET  /api/designer/trace/{procInstId}           追踪态：XML + 评论 + 活动节点</li>
 *   <li>GET  /api/designer/dict                         属性面板字典</li>
 * </ul>
 *
 * <p>统一返回 {@code Result<T>}；/api/** 受 SessionInterceptor 保护，
 * 控制器内再做一次登录人兜底校验（取不到登录人返回 NOT_LOGIN）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
@RestController
@RequestMapping("/api/designer")
public class ApiDesignerController {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiDesignerController.class);

    /** 新版设计器服务 */
    @Resource
    private DesignerService designerService;

    /**
     * 新建新版流程模型。
     *
     * @param body    请求体（name/description/systemId）
     * @param session 当前会话
     * @return 统一响应，data 为新模型 id
     */
    @PostMapping("/models")
    public Result<Integer> createModel(@RequestBody(required = false) DesignerCreateRequest body,
                                       HttpSession session) {
        LOGGER.debug("POST /api/designer/models，body={}", body);
        if (body == null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：请求体不能为空");
        }
        String nameError = validateText(body.getName(), "流程名称", DesignerServiceImpl.MAX_NAME_LENGTH, true);
        if (nameError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, nameError);
        }
        String descError = validateText(body.getDescription(), "流程描述",
                DesignerServiceImpl.MAX_DESCRIPTION_LENGTH, false);
        if (descError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, descError);
        }
        if (body.getSystemId() == null || body.getSystemId().intValue() <= 0) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：systemId 必须是正整数");
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.createModel(loginUser, body));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("新建新版模型失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "新建流程失败"));
        }
    }

    /**
     * 读取新版模型 XML 与元信息。
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return 统一响应，data 为模型信息与 XML
     */
    @GetMapping("/models/{id}/xml")
    public Result<DesignerModelVo> getModelXml(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("GET /api/designer/models/{}/xml", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.getModelXml(id.trim()));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("读取新版模型 XML 失败，modelId={}", id, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "读取流程失败"));
        }
    }

    /**
     * 读取新版模型缩略图 PNG（D-07）。
     *
     * <p>返回图片字节流而非 Result JSON；未登录 401，参数非法 400，无缩略图/模型不存在 404。</p>
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return PNG 图片响应
     */
    @GetMapping("/models/{id}/thumbnail")
    public ResponseEntity<byte[]> thumbnail(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("GET /api/designer/models/{}/thumbnail", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return ResponseEntity.badRequest().build();
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            byte[] png = designerService.getThumbnail(id.trim());
            if (png == null || png.length == 0) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .cacheControl(CacheControl.noStore())
                    .body(png);
        } catch (Exception e) {
            LOGGER.warn("读取新版模型缩略图失败，modelId={}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * 保存新版模型 XML，同步名称/描述。
     *
     * @param id      模型 id
     * @param body    请求体（name/description/xml）
     * @param session 当前会话
     * @return 统一响应，data 为保存后的模型信息与 XML
     */
    @PutMapping("/models/{id}/xml")
    public Result<DesignerModelVo> saveModelXml(@PathVariable("id") String id,
                                                @RequestBody(required = false) DesignerSaveRequest body,
                                                HttpSession session) {
        LOGGER.debug("PUT /api/designer/models/{}/xml", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (body == null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：请求体不能为空");
        }
        String nameError = validateText(body.getName(), "流程名称", DesignerServiceImpl.MAX_NAME_LENGTH, true);
        if (nameError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, nameError);
        }
        String descError = validateText(body.getDescription(), "流程描述",
                DesignerServiceImpl.MAX_DESCRIPTION_LENGTH, false);
        if (descError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, descError);
        }
        if (body.getXml() == null || body.getXml().trim().isEmpty()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：xml 不能为空");
        }
        if (body.getXml().length() > DesignerServiceImpl.MAX_XML_LENGTH) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR,
                    "参数错误：xml 长度不能超过 " + DesignerServiceImpl.MAX_XML_LENGTH + " 字符");
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.saveModelXml(id.trim(), body));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("保存新版模型 XML 失败，modelId={}", id, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "保存流程失败"));
        }
    }

    /**
     * 将新版模型 XML 直接部署。
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return 统一响应，data 为部署后的流程定义信息
     */
    @PostMapping("/models/{id}/deploy")
    public Result<DesignerDeployVo> deployModel(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("POST /api/designer/models/{}/deploy", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.deployModel(id.trim()));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("新版模型部署失败，modelId={}", id, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "部署失败"));
        }
    }

    /**
     * 查询流程实例追踪数据。
     *
     * @param procInstId 流程实例 id
     * @param session    当前会话
     * @return 统一响应，data 为追踪数据
     */
    @GetMapping("/trace/{procInstId}")
    public Result<DesignerTraceVo> trace(@PathVariable("procInstId") String procInstId, HttpSession session) {
        LOGGER.debug("GET /api/designer/trace/{}", procInstId);
        if (procInstId == null || procInstId.trim().isEmpty()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：procInstId 不能为空");
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.trace(procInstId.trim()));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("查询追踪数据失败，procInstId={}", procInstId, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询追踪数据失败"));
        }
    }

    /**
     * 查询属性面板字典。
     *
     * @param session 当前会话
     * @return 统一响应，data 为字典数据
     */
    @GetMapping("/dict")
    public Result<DesignerDictVo> dict(HttpSession session) {
        LOGGER.debug("GET /api/designer/dict");
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.dict());
        } catch (Exception e) {
            LOGGER.error("查询设计器字典失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询字典失败"));
        }
    }

    /**
     * 校验正整数 id（模型 id 必须是数字，避免非法路径参数打到 Activiti 查询）。
     *
     * @param value     值
     * @param fieldName 字段名
     * @return 错误提示；通过返回 null
     */
    private String validateId(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            return "参数错误：" + fieldName + " 不能为空";
        }
        if (!value.trim().matches("^\\d+$")) {
            return "参数错误：" + fieldName + " 必须是数字";
        }
        return null;
    }

    /**
     * 校验文本字段长度与必填。
     *
     * @param value     值
     * @param fieldName 字段中文名
     * @param maxLength 最大长度
     * @param required  是否必填
     * @return 错误提示；通过返回 null
     */
    private String validateText(String value, String fieldName, int maxLength, boolean required) {
        if (value == null || value.trim().isEmpty()) {
            return required ? "参数错误：" + fieldName + "不能为空" : null;
        }
        if (value.trim().length() > maxLength) {
            return "参数错误：" + fieldName + "长度不能超过 " + maxLength + " 字符";
        }
        return null;
    }

    /**
     * 取异常提示，空值兜底为固定中文文案。
     *
     * @param e        异常
     * @param fallback 兜底文案
     * @return 可展示提示
     */
    private String messageOf(Exception e, String fallback) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? fallback : message;
    }

    /**
     * 导入 BPMN 文件为新版模型（Q-01）。
     */
    @PostMapping("/models/import")
    public Result<Integer> importModel(@RequestBody(required = false) DesignerImportRequest body, HttpSession session) {
        if (body == null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：请求体不能为空");
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.importModel(SessionUserHelper.loginUserName(session), body));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "导入参数错误"));
        } catch (Exception e) {
            LOGGER.error("导入 BPMN 模型失败", e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "导入失败"));
        }
    }

    /**
     * 导出新版模型原始 BPMN XML（Q-02），中文文件名按 RFC 5987 编码。
     */
    @GetMapping("/models/{id}/export")
    public ResponseEntity<?> exportModel(@PathVariable("id") String id, HttpSession session) {
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                    .body(Result.fail(ResultCodeEnum.PARAM_ERROR, idError));
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                    .body(Result.fail(ResultCodeEnum.NOT_LOGIN));
        }
        try {
            String modelId = id.trim();
            byte[] xml = designerService.exportModel(modelId);
            String name = "model-" + modelId;
            try {
                name = designerService.getModelXml(modelId).getName();
            } catch (Exception ignore) {
                // 保留兜底文件名
            }
            String safeName = name == null ? ("model-" + modelId) : name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
            if (safeName.isEmpty()) {
                safeName = "model-" + modelId;
            }
            String fileName = safeName + ".bpmn20.xml";
            String encoded = java.net.URLEncoder.encode(fileName, "UTF-8").replace("+", "%20");
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/xml;charset=UTF-8"))
                    .header("Content-Disposition", "attachment; filename=\"model-" + modelId + ".bpmn20.xml\"; filename*=UTF-8''" + encoded)
                    .body(xml);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                    .body(Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "导出失败")));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                    .body(Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "模型不存在")));
        } catch (Exception e) {
            LOGGER.error("导出新版模型失败，modelId={}", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON)
                    .body(Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "导出失败")));
        }
    }

    /**
     * 校验流程名称在系统别下是否可用（同名不可重复）。
     *
     * @param name     流程名称
     * @param systemId 系统别 id
     * @param session  当前会话
     * @return 统一响应，data=true 表示可用
     */
    @GetMapping("/models/check-name")
    public Result<Boolean> checkName(@RequestParam(value = "name", required = false) String name,
                                     @RequestParam(value = "systemId", required = false) String systemId,
                                     HttpSession session) {
        LOGGER.debug("GET /api/designer/models/check-name, name={}, systemId={}", name, systemId);
        String nameError = validateText(name, "流程名称", DesignerServiceImpl.MAX_NAME_LENGTH, true);
        if (nameError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, nameError);
        }
        String systemIdError = validateId(systemId, "systemId");
        if (systemIdError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, systemIdError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            designerService.checkModelName(name.trim(), Integer.valueOf(systemId.trim()));
            return Result.success(Boolean.TRUE);
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.warn("校验流程名称失败，name={}, systemId={}: {}", name, systemId, e.getMessage());
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "流程名称重复，操作失败！"));
        }
    }

    /**
     * 复制新版模型。
     *
     * @param id      源模型 id
     * @param body    请求体（name/description/systemId）
     * @param session 当前会话
     * @return 统一响应，data 为新模型 id
     */
    @PostMapping("/models/{id}/copy")
    public Result<Integer> copyModel(@PathVariable("id") String id,
                                     @RequestBody(required = false) DesignerCopyRequest body,
                                     HttpSession session) {
        LOGGER.debug("POST /api/designer/models/{}/copy", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (body == null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, "参数错误：请求体不能为空");
        }
        String nameError = validateText(body.getName(), "流程名称", DesignerServiceImpl.MAX_NAME_LENGTH, true);
        if (nameError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, nameError);
        }
        String descError = validateText(body.getDescription(), "流程描述",
                DesignerServiceImpl.MAX_DESCRIPTION_LENGTH, false);
        if (descError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, descError);
        }
        String loginUser = SessionUserHelper.loginUserName(session);
        if (loginUser == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.copyModel(loginUser, id.trim(), body));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("复制新版模型失败，modelId={}", id, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "复制流程失败"));
        }
    }

    /**
     * 查询模型可操作状态。
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return 统一响应，data 为状态 VO
     */
    @GetMapping("/models/{id}/stat")
    public Result<DesignerModelStatVo> modelStat(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("GET /api/designer/models/{}/stat", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            return Result.success(designerService.modelStat(id.trim()));
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.error("查询模型状态失败，modelId={}", id, e);
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "查询流程状态失败"));
        }
    }

    /**
     * 下线模型（删除 deployment，保留历史）。
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return 统一响应
     */
    @PostMapping("/models/{id}/offline")
    public Result<Void> offlineModel(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("POST /api/designer/models/{}/offline", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            designerService.offlineModel(id.trim());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.warn("下线模型失败，modelId={}: {}", id, e.getMessage());
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "下线失败"));
        }
    }

    /**
     * 删除模型（未部署才允许）。
     *
     * @param id      模型 id
     * @param session 当前会话
     * @return 统一响应
     */
    @DeleteMapping("/models/{id}")
    public Result<Void> deleteModel(@PathVariable("id") String id, HttpSession session) {
        LOGGER.debug("DELETE /api/designer/models/{}", id);
        String idError = validateId(id, "modelId");
        if (idError != null) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, idError);
        }
        if (SessionUserHelper.loginUserName(session) == null) {
            return Result.fail(ResultCodeEnum.NOT_LOGIN);
        }
        try {
            designerService.deleteModel(id.trim());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, messageOf(e, "参数错误"));
        } catch (Exception e) {
            LOGGER.warn("删除模型失败，modelId={}: {}", id, e.getMessage());
            return Result.fail(ResultCodeEnum.BIZ_ERROR, messageOf(e, "删除失败"));
        }
    }
}

