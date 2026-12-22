package com.cxt.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import org.activiti.editor.constants.ModelDataJsonConstants;
import org.activiti.engine.RepositoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.xml.sax.SAXException;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping(value = "/modalService")
public class ModelSaveRestResource implements ModelDataJsonConstants {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ModelSaveRestResource.class);
    @Autowired
    private RepositoryService repositoryService;
    @Autowired
    private ObjectMapper objectMapper;

    @Resource
    private ProcService procService;

    public ModelSaveRestResource() {
    }

    @RequestMapping(
            value = {"/model/{modelId}/save"},
            method = {RequestMethod.PUT}
    )
    @ResponseStatus(HttpStatus.OK)
    @ResponseBody
    public Object saveModel(@PathVariable String modelId, @RequestParam("name") String name,
                            @RequestParam("json_xml") String json_xml,
                            @RequestParam("svg_xml") String svg_xml,
                            @RequestParam("description") String description) throws Exception     //对接收参数进行了修改
    {
        LOGGER.debug("开始保存流程。。。");
        Map jsonMap = new HashMap<String, Object>();
        try {
            procService.saveModal(modelId, name, json_xml, svg_xml, description);
        } catch (SAXException e) {
            e.printStackTrace();
            LOGGER.error("流程定义xml有错：{}", e.getMessage());
            jsonMap.put("lastUpdated", false);
            jsonMap.put("errMsg", "流程定义xml有错：" + e.getMessage());
            return jsonMap;
        } catch (BusinessException e) {
            LOGGER.error("保存流程出错：{}", e.getMessage());
            jsonMap.put("lastUpdated", false);
            jsonMap.put("errMsg", "保存流程出错：" + e.getMessage());
            return jsonMap;
        }
        LOGGER.debug("结束保存流程。。。");
        jsonMap.put("lastUpdated", true);
        return jsonMap;
    }
}

