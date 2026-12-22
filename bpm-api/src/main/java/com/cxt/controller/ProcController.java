package com.cxt.controller;

import com.cxt.entity.ProcInstance;
import com.cxt.entity.SystemType;
import com.cxt.entity.User;
import com.cxt.service.ProcInstService;
import com.cxt.service.ProcService;
import com.cxt.util.BusinessException;
import com.cxt.vo.ModelVo;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.flowable.bpmn.exceptions.XMLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;


/**
 * Created by 1 on 2019/4/26.
 */
@Controller
//@SessionAttributes("param") //该注解可以将指定的model参数放入session中
@RequestMapping("/procOperate")
public class ProcController {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ProcController.class);

    @Resource
    private ProcService procService;

    @Resource
    private ProcInstService procInstService;

//    ***************************流程管理页面操作*************************************


    //新增模型
    @RequestMapping("/create")
    public String create(HttpServletRequest request, HttpServletResponse response, HttpSession session) throws Exception {
        LOGGER.debug("开始新增流程定义。。。");
        String systemId = request.getParameter("systemId");
        String modalName = request.getParameter("modalName");
        String modalDesc = request.getParameter("modalDesc");
        User user = (User) session.getAttribute("loginUser");
        String userId = user.getUserName();
        String modalId = null;
        modalId = procService.createModal(modalName, modalDesc, systemId, userId);
        String url = "redirect:/designer?mode=edit&modelId=" + modalId;
        LOGGER.debug("结束新增流程定义。。。");
        return url;
    }


    //检查流程名称是否重复
    @RequestMapping("/checkDupProcName")
    @ResponseBody
    public String checkDupProcName(String modelName, String systemId) throws Exception {
        LOGGER.debug("开始检查流程名称是否重复。。。");
        try {
            procService.checkDupName(modelName, systemId);
        } catch (BusinessException e) {
            LOGGER.error("检查流程名称出错：", e.getMessage());
            return e.getMessage();
        }
        LOGGER.debug("结束检查流程名称是否重复。。。");
        return "success";
    }

    //复制模型
    @RequestMapping("/copyProc")
    public String copyProc(String oriModelIdAndName, String systemId, String modelName, String modelDesc, HttpSession session) throws Exception {
        LOGGER.debug("开始复制流程定义。。。");
        String oriModelId = oriModelIdAndName.split(":")[0];
        String userId = ((User) session.getAttribute("loginUser")).getUserName();
//        try
//        {
//            procService.checkModelStatById(oriModelId,true,false);
//        }
//        catch(BusinessException e)
//        {
//            LOGGER.error("复制流程出错：{}", e.getMessage());
//            return "forward:/procOperate/findAllModel?resMsg=" + e.getMessage();
//        }
        try {
            String modelId = procService.copyModel(oriModelId, modelName, systemId, modelDesc, userId);
            String url = "redirect:/designer?mode=edit&modelId=" + modelId;
            LOGGER.debug("结束复制流程定义。。。");
            return url;
        } catch (BusinessException e) {
            LOGGER.error("复制流程出错：{}", e.getMessage());
            return "forward:/procOperate/findAllModel?resMsg=" + e.getMessage();
        }
    }

    //进入编辑流程定义页面
    @RequestMapping(value = "/editModel", method = RequestMethod.GET)
    public String editModel(String modelIdAndName) throws Exception {
        LOGGER.debug("开始进入编辑流程定义页面。。。");
        String modelId = modelIdAndName.split(":")[0];
        String url = "redirect:/designer?mode=edit&modelId=" + modelId;
        return url;
    }

    //檢查流程状态
    @RequestMapping(value = "/checkModelStat", method = RequestMethod.POST)
    @ResponseBody
    public String checkModelStat(String modelIdAndName, Boolean ifDelete, Boolean ifDeployed) throws Exception {
        LOGGER.debug("开始检查流程状态。。。");
        String modelId = modelIdAndName.split(":")[0];
        try {
            procService.checkModelStatById(modelId, ifDelete, ifDeployed);
        } catch (BusinessException e) {
            LOGGER.error("流程状态异常：{}", e.getMessage());
            return e.getMessage();
        }
        LOGGER.debug("結束檢查流程状态。。。");
        return "success";
    }


    //流程管理默认查询
    @RequestMapping("/findAllModel")
    public ModelAndView findAllModel(String resMsg) throws Exception {
        LOGGER.debug("开始流程定义默认查询。。。");
        ModelAndView mav = new ModelAndView();
        PageHelper.startPage(1, 10);
        Map map = procService.findAllModel();
        List<ModelVo> modelVoList = (List<ModelVo>) map.get("modelVoList");
        Page modelVoListPage = (Page) modelVoList;
        if (modelVoList.size() == 0) {
            modelVoListPage.setPages(1);
        }
        mav.addObject("modelVoList", modelVoList);
        mav.addObject("page", modelVoListPage);
        mav.addObject("systemList", map.get("systemList"));
        if (resMsg != null && !"".equals(resMsg)) {
            mav.addObject("resMsg", resMsg);
        }
        mav.setViewName("ProcDefManage");
        LOGGER.debug("结束流程定义默认查询。。。");
        return mav;
    }

    //流程管理条件查询
    @RequestMapping("/queryModel")
    public ModelAndView queryModel(String systemId, String modelName, String depStat, String pageNum, String pageSize) throws Exception {
//        modelName = modelName != "" ? modelName : null;
        LOGGER.debug("开始流程定义条件查询。。。");
        int pNum = Integer.valueOf(pageNum);
        int pSize = Integer.valueOf(pageSize);
        PageHelper.startPage(pNum, pSize);


        Map map = procService.findModel(systemId, modelName, depStat);
        ModelAndView mav = new ModelAndView();
        List<ModelVo> modelVoList = (List<ModelVo>) map.get("modelVoList");
        Page modelVoListPage = (Page) modelVoList;
        if (modelVoList.size() == 0) {
            modelVoListPage.setPages(1);
        }
        mav.addObject("modelVoList", modelVoList);
        mav.addObject("page", modelVoListPage);
        mav.addObject("systemList", map.get("systemList"));

        //用于保留查询条件
        if (systemId != null && !systemId.equals("")) {
            mav.addObject("systemId", Integer.valueOf(systemId));
        }
        mav.addObject("modelName", modelName);
        mav.addObject("depStat", depStat);

        mav.setViewName("ProcDefManage");
        LOGGER.debug("结束流程定义条件查询。。。");
        return mav;
    }

    //部署模型
    @RequestMapping("/deployModels")
    @ResponseBody
    public String deployModels(String modelIds) throws Exception {
        LOGGER.debug("开始部署流程。。。");
        String[] strings = modelIds.split(",");
        for (String modelIdAndName : strings) {
            try {
                procService.depModelByIdAndName(modelIdAndName.split(":")[0], modelIdAndName.split(":")[1]);
            } catch (XMLException e) {
                LOGGER.error("流程定义xml有错：{}", e.getMessage());
                return "流程定义xml有错：" + e.getMessage();
            } catch (BusinessException e) {
                LOGGER.error("流程部署出错：{}", e.getMessage());
                return e.getMessage();
            }
        }
        System.out.println(modelIds);
        LOGGER.debug("结束部署流程。。。");
        return "部署成功！";
    }

    //下线模型
    @RequestMapping("/offlineModel")
    @ResponseBody
    public String offlineModel(String modelIdAndName) throws Exception {
        LOGGER.debug("开始下线流程。。。");
        String modelId = modelIdAndName.split(":")[0];
        try {
            procService.offlineModelById(modelId);
        } catch (BusinessException e) {
            LOGGER.error("流程下线出错：{}", e.getMessage());
            return e.getMessage();
        }
        LOGGER.debug("结束下线流程。。。");
        return "下线成功！";

    }

    //查看流程图
    @RequestMapping(value = "/showModelPic")
    public String showModelPicture(HttpServletResponse response, String modelIdAndName) throws Exception {
        LOGGER.debug("开始查看流程图。。。");
        ModelAndView mv = new ModelAndView();
//        InputStream inputStream = procService.showPng2(modelIdAndName.split(":")[0]);
        String modelId = modelIdAndName.split(":")[0];
        String url = "redirect:/designer?mode=view&modelId=" + modelId;
        return url;
//        InputStream inputStream = procService.showPng(modelIdAndName.split(":")[0]);
//        OutputStream out = response.getOutputStream();
//        for (int b = -1; (b = inputStream.read()) != -1; )
//        {
//            out.write(b);
//        }
//        out.close();
//        inputStream.close();
    }

    //删除流程定义
    @RequestMapping(value = "/deleteModel")
    @ResponseBody
    public String deleteModel(String modelIdAndName) throws Exception {
        LOGGER.debug("开始删除流程定义。。。");
        String modelId = modelIdAndName.split(":")[0];
        try {
            procService.deleteModel(modelId);
        } catch (BusinessException e) {
            LOGGER.error("删除流程出错：" + e.getMessage());
            return e.getMessage();
        }
        LOGGER.debug("结束删除流程定义。。。");
        return "删除成功！";
    }

    //导出流程定义xml文件
    @RequestMapping(value = "/exportModel")
    public ResponseEntity<byte[]> exportModel(HttpServletRequest request, String modelIdAndName) throws Exception {
        LOGGER.debug("开始导出流程定义xml文件。。。");
        String modelId = modelIdAndName.split(":")[0];
        String modelName = modelIdAndName.split(":")[1];
        byte[] bpmnBytesx = procService.exportModel(modelId);
        String fileName = modelName + ".bpmn";
        fileName = new String(fileName.getBytes("gbk"), "iso8859-1");
        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Disposition", "attachment;filename=" + fileName);
        ResponseEntity<byte[]> response = new ResponseEntity<byte[]>(bpmnBytesx, headers, HttpStatus.OK);
        LOGGER.debug("结束导出流程定义xml文件。。。");
        return response;
    }

    //导入流程
    @RequestMapping("/importModel")
    public String importModel(@RequestParam("file") MultipartFile file, String systemId, HttpSession httpSession) throws Exception {
        LOGGER.debug("开始导入流程定义。。。");
        String resMsg = "";
        try {
            String fileName = file.getOriginalFilename();
            if (!fileName.endsWith(".bpmn20.xml") && !fileName.endsWith(".bpmn")) {
                LOGGER.debug("导入失败！文件名必须为.bpmn格式");
                throw new BusinessException("导入失败！文件名必须为.bpmn格式");
            }
            User user = (User) httpSession.getAttribute("loginUser");
            String userId = user.getUserName();
            procService.importModel(file, userId, systemId);
            resMsg = "导入成功！";
        } catch (BusinessException e) {
            LOGGER.error("流程导入出错：" + e.getMessage());
            resMsg = e.getMessage();
        }
        LOGGER.debug("结束导入流程定义。。。");
        return "forward:/procOperate/findAllModel?resMsg=" + resMsg;
    }


//    *************************流程实例管理页面操作****************************

    //查找当前所有流程实例信息
    @RequestMapping(value = "/findAllProcInst", method = RequestMethod.GET)
    public ModelAndView findAllProcInst() throws Exception {
        LOGGER.debug("开始默认查询流程实例。。。");
        PageHelper.startPage(1, 10);
        List<ProcInstance> processInstanceList = procInstService.findProcInstDefault();
        Page procInstListPage = (Page) processInstanceList;
        if (processInstanceList.size() == 0) {
            procInstListPage.setPages(1);
        }
        List<SystemType> systemList = procInstService.findAllSystem();
        ModelAndView mav = new ModelAndView();
        mav.addObject("pIList", processInstanceList);
        mav.addObject("page", procInstListPage);
        mav.addObject("systemList", systemList);
        mav.setViewName("procInstManage");
        LOGGER.debug("结束默认查询流程实例。。。");
        return mav;
    }

    //流程实例条件查询
    @RequestMapping("/queryProcInst")
    public ModelAndView queryProcInst(String systemId, String procName, String busKey,
                                      String submitUserName, String runStat, String pageNum, String pageSize) throws Exception {
        LOGGER.debug("开始流程实例条件查询。。。");
        int pNum = Integer.valueOf(pageNum);
        int pSize = Integer.valueOf(pageSize);
        PageHelper.startPage(pNum, pSize);
        List<ProcInstance> procInstanceList = procInstService.queryProcInst(systemId, procName, busKey, submitUserName, runStat);
        List<SystemType> systemList = procInstService.findAllSystem();
        Page procInstanceListPage = (Page) procInstanceList;
        if (procInstanceList.size() == 0) {
            procInstanceListPage.setPages(1);
        }
//        System.out.println(procInstanceListPage.getPages());
        ModelAndView mav = new ModelAndView();
        mav.addObject("pIList", procInstanceList);
        mav.addObject("page", procInstanceListPage);
        if (systemList != null) {
            mav.addObject("systemList", systemList);
        }
        //用于保留查询条件
        if (!systemId.equals("")) {
            mav.addObject("systemId", Integer.valueOf(systemId));
        }
        mav.addObject("procName", procName);
        mav.addObject("busKey", busKey);
        mav.addObject("submitUserName", submitUserName);
        mav.addObject("runStat", runStat);

        mav.setViewName("procInstManage");
        LOGGER.debug("结束流程实例条件查询。。。");
        return mav;
    }

    @RequestMapping(value = "/showInst")
    public String showInst(HttpServletResponse response, String modelIdAndInstId) throws Exception {
        LOGGER.debug("开始查看流程实例信息。。。");
        String[] parts = modelIdAndInstId == null ? new String[0] : modelIdAndInstId.split(":");
        String procInstId = parts.length > 0 ? parts[0] : "";
        String modelId = parts.length > 1 ? parts[1] : "";
        String url = "redirect:/designer?mode=trace&modelId=" + modelId + "&procInstId=" + procInstId;
        return url;
    }

//    @RequestMapping("/deleteProcInst")
//    public String deleteProcInst(String procInstId)
//    {
//        return null;
//    }


}
