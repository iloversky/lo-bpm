package com.cxt.api.service;

import com.cxt.api.dto.DesignerCopyRequest;
import com.cxt.api.dto.DesignerCreateRequest;
import com.cxt.api.dto.DesignerImportRequest;
import com.cxt.api.dto.DesignerSaveRequest;
import com.cxt.vo.DesignerDeployVo;
import com.cxt.vo.DesignerDictVo;
import com.cxt.vo.DesignerModelStatVo;
import com.cxt.vo.DesignerModelVo;
import com.cxt.vo.DesignerTraceVo;

/**
 * 新版流程设计器服务（/api/designer/** 六个接口，三期 D-03/D-04）。
 *
 * <p>存量为只读参照，不改旧模型格式：新版模型在 ACT_RE_MODEL 中以
 * {@code CATEGORY_='bpmn2'} 标识，{@code MODEL_EDITOR_SOURCE_} 存 BPMN 2.0 XML。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public interface DesignerService {

    /**
     * 新建新版流程模型：写入 ACT_RE_MODEL（CATEGORY_=bpmn2）+ 初始 XML + model_detail。
     *
     * @param loginUser 当前登录人用户名（记入 model_detail 创建人）
     * @param request   新建参数（name/description/systemId）
     * @return 新模型 id
     * @throws Exception 创建失败
     */
    Integer createModel(String loginUser, DesignerCreateRequest request) throws Exception;

    /**
     * 读取新版模型 XML 与元信息。
     *
     * @param modelId 模型 id
     * @return 模型信息与 XML
     * @throws Exception 模型不存在或非新版格式
     */
    DesignerModelVo getModelXml(String modelId) throws Exception;

    /**
     * 保存新版模型 XML，并同步 ACT_RE_MODEL.NAME_ 与 metaInfo 中的名称/描述。
     *
     * @param modelId 模型 id
     * @param request 保存参数（name/description/xml）
     * @return 保存后的模型信息与 XML
     * @throws Exception 模型不存在、非新版格式、已部署或 XML 非法
     */
    DesignerModelVo saveModelXml(String modelId, DesignerSaveRequest request) throws Exception;

    /**
     * 将新版模型的 XML 直接部署（addInputStream + deploy），并回写部署状态。
     *
     * @param modelId 模型 id
     * @return 本次部署生成的流程定义信息
     * @throws Exception 模型不存在、非新版格式、已部署或 XML 非法
     */
    DesignerDeployVo deployModel(String modelId) throws Exception;

    /**
     * 流程实例追踪态数据：定义 XML + 评论 + 当前活动节点。
     *
     * @param procInstId 流程实例 id
     * @return 追踪数据
     * @throws Exception 实例不存在等
     */
    DesignerTraceVo trace(String procInstId) throws Exception;

    /**
     * 属性面板字典：参与者类型、知会类型、用户/角色/部门、系统别。
     *
     * @return 字典数据
     */
    DesignerDictVo dict();

    /**
     * 读取新版模型缩略图 PNG（保存时由 SVG 经 Batik 转码存入 MODEL_EDITOR_SOURCE_EXTRA_）。
     *
     * @param modelId 模型 id
     * @return PNG 字节；未生成过返回 null
     * @throws Exception 模型不存在或非新版格式
     */
    byte[] getThumbnail(String modelId) throws Exception;

    /**
     * 导入 BPMN 文件为新版 bpmn2 模型（Q-01）。
     *
     * @param loginUser 当前登录人
     * @param request   导入参数（xml/name/systemId/description/fileName）
     * @return 新模型 id
     * @throws Exception 校验或保存失败
     */
    Integer importModel(String loginUser, DesignerImportRequest request) throws Exception;

    /**
     * 导出新版模型存储的原始 BPMN XML（Q-02）。
     *
     * @param modelId 模型 id
     * @return UTF-8 XML 字节
     * @throws Exception 模型不存在/非新版/内容为空
     */
    byte[] exportModel(String modelId) throws Exception;

    /**
     * 校验流程名称在所属系统别下是否可用（同名不可重复）。
     *
     * @param name     流程名称
     * @param systemId 系统别 id
     * @throws Exception 名称重复或系统别不存在
     */
    void checkModelName(String name, Integer systemId) throws Exception;

    /**
     * 复制新版模型：以源模型 XML 为蓝本新建模型，并重写流程定义 id 与名称。
     *
     * @param loginUser      当前登录人
     * @param sourceModelId  源模型 id
     * @param request        复制参数（name/description/systemId）
     * @return 新模型 id
     * @throws Exception 源模型不存在/非新版/参数非法
     */
    Integer copyModel(String loginUser, String sourceModelId, DesignerCopyRequest request) throws Exception;

    /**
     * 查询模型可操作状态（是否已部署、运行中实例数、是否可编辑/下线/删除）。
     *
     * @param modelId 模型 id
     * @return 状态 VO
     * @throws Exception 模型不存在
     */
    DesignerModelStatVo modelStat(String modelId) throws Exception;

    /**
     * 下线模型：删除 deployment 并回写未部署状态（存在运行中实例时拒绝）。
     *
     * @param modelId 模型 id
     * @throws Exception 已下线/存在运行中实例
     */
    void offlineModel(String modelId) throws Exception;

    /**
     * 删除模型：未部署（或下线残留 deployment）时删除模型与明细。
     *
     * @param modelId 模型 id
     * @throws Exception 已部署或模型不存在
     */
    void deleteModel(String modelId) throws Exception;
}

