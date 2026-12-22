package com.cxt.controller;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import org.activiti.editor.constants.ModelDataJsonConstants;
import org.activiti.engine.ActivitiException;
import org.slf4j.Logger;

import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.io.IOException;

@RestController
@RequestMapping(value = "/modalService")
public class ModelEditorJsonRestResource implements ModelDataJsonConstants {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ModelEditorJsonRestResource.class);

    @Resource
    private ProcService procService;

    public ModelEditorJsonRestResource() {
    }

    @RequestMapping(
            value = {"/model/{modelId}/json"},
            method = {RequestMethod.GET},
            produces = {"application/json"}
    )
    public ObjectNode getEditorJson(@PathVariable String modelId) throws Exception {
        ObjectNode modelNode = null;
        modelNode = procService.getEditorJson(modelId);
        return modelNode;


    }

    //获取流程图以及当前流程实例的审批意见
    @RequestMapping(
            value = {"/modelAndComment/{modelIdAndInstId}/json"},
            method = {RequestMethod.GET},
            produces = {"application/json"}
    )
    public ObjectNode getEditorJsonAndComment(@PathVariable String modelIdAndInstId) throws Exception {
        LOGGER.debug("开始获取流程图及流程实例审批信息");
        ObjectNode modelNode = null;
        try {
            modelNode = procService.getEditorJsonAndComment(modelIdAndInstId);
        } catch (BusinessException e) {
            LOGGER.error("获取流程图及流程实例审批信息失败：{}", e.getMessage());
            ObjectMapper objectMapper = new ObjectMapper();
            modelNode = objectMapper.createObjectNode();
            modelNode.put("errMsg", e.getMessage());
            return modelNode;
        }
        LOGGER.debug("结束获取流程图及流程实例审批信息");
        return modelNode;
    }
}
