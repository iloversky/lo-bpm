package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ModelListQuery;
import com.cxt.api.mapper.ApiModelMapper;
import com.cxt.api.service.ApiModelService;
import com.cxt.vo.ModelVo;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 流程定义列表查询服务实现。
 *
 * <p>分页使用 PageHelper，{@code startPage} 后紧跟唯一的 mapper 查询；
 * instCount 归一化逻辑与存量 {@code ProcServiceImpl.findAllModel} 保持一致，
 * 保证新接口与旧页面展示的实例数口径一致。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
@Service
public class ApiModelServiceImpl implements ApiModelService {

    /** 日志门面 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiModelServiceImpl.class);

    /** 未部署状态 */
    private static final String STATUS_NOT_DEPLOYED = "0";

    /** 单条实例 */
    private static final String INST_COUNT_ONE = "1";

    /** 零条实例 */
    private static final String INST_COUNT_ZERO = "0";

    /** 流程定义查询 Mapper */
    @Resource
    private ApiModelMapper apiModelMapper;

    @Override
    public PageResult<ModelVo> listModels(ModelListQuery query) {
        LOGGER.debug("进入流程定义列表查询，query={}", query);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        List<ModelVo> modelList = apiModelMapper.listModels(query.getSystemId(), query.getModelName(), query.getDeployStatus());
        if (modelList == null) {
            modelList = new ArrayList<ModelVo>();
        }
        normalizeInstCount(modelList);
        PageInfo<ModelVo> pageInfo = new PageInfo<ModelVo>(modelList);
        PageResult<ModelVo> result = new PageResult<ModelVo>(pageInfo.getList(), pageInfo.getTotal(),
                pageInfo.getPageNum(), pageInfo.getPageSize());
        LOGGER.debug("结束流程定义列表查询，total={}", pageInfo.getTotal());
        return result;
    }

    /**
     * 归一化流程实例数，口径与存量 findAllModel 一致。
     *
     * @param modelList 流程定义列表
     */
    private void normalizeInstCount(List<ModelVo> modelList) {
        if (modelList == null) {
            return;
        }
        for (ModelVo modelVo : modelList) {
            if (STATUS_NOT_DEPLOYED.equals(modelVo.getDepStatus())) {
                modelVo.setInstCount(INST_COUNT_ZERO);
                continue;
            }
            if (modelVo.getInstId() == null) {
                modelVo.setInstCount(INST_COUNT_ZERO);
                continue;
            }
            if (INST_COUNT_ONE.equals(modelVo.getInstCount()) && modelVo.getDefId() == null) {
                modelVo.setInstCount(INST_COUNT_ZERO);
            }
        }
    }
}
