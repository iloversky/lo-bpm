package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.dto.DesignerCopyRequest;
import com.cxt.api.dto.DesignerImportRequest;
import com.cxt.api.dto.DesignerCreateRequest;
import com.cxt.api.dto.DesignerSaveRequest;
import com.cxt.api.service.DesignerService;
import com.cxt.api.service.impl.DesignerServiceImpl;
import com.cxt.vo.DesignerDeployVo;
import com.cxt.vo.DesignerDictVo;
import com.cxt.vo.DesignerModelStatVo;
import com.cxt.vo.DesignerModelVo;
import com.cxt.vo.DesignerTraceVo;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpSession;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 新版设计器 Controller 单测（D-03：参数校验、登录校验与异常码映射）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class ApiDesignerControllerTest {

    private ApiDesignerController controller;
    private FakeDesignerService fakeService;

    public ApiDesignerControllerTest() throws Exception {
        controller = new ApiDesignerController();
        fakeService = new FakeDesignerService();
        Field field = ApiDesignerController.class.getDeclaredField("designerService");
        field.setAccessible(true);
        field.set(controller, fakeService);
    }

    @Test
    public void createModelShouldReturnSuccessWhenParamsValid() {
        DesignerCreateRequest body = createBody();
        fakeService.createdId = 123;

        Result<Integer> result = controller.createModel(body, sessionOf(" ADMIN "));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(ResultCodeEnum.SUCCESS.getCode(), result.getCode());
        Assert.assertEquals(Integer.valueOf(123), result.getData());
        Assert.assertEquals(1, fakeService.createCount);
        Assert.assertEquals("ADMIN", fakeService.lastLoginUser);
        Assert.assertSame(body, fakeService.lastCreateRequest);
    }

    @Test
    public void createModelShouldReturnParamErrorWhenBodyNull() {
        Result<Integer> result = controller.createModel(null, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldReturnParamErrorWhenNameBlank() {
        DesignerCreateRequest body = createBody();
        body.setName("   ");
        Result<Integer> result = controller.createModel(body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldReturnParamErrorWhenNameTooLong() {
        DesignerCreateRequest body = createBody();
        body.setName(repeat('a', DesignerServiceImpl.MAX_NAME_LENGTH + 1));
        Result<Integer> result = controller.createModel(body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldReturnParamErrorWhenDescriptionTooLong() {
        DesignerCreateRequest body = createBody();
        body.setDescription(repeat('a', DesignerServiceImpl.MAX_DESCRIPTION_LENGTH + 1));
        Result<Integer> result = controller.createModel(body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldReturnParamErrorWhenSystemIdInvalid() {
        DesignerCreateRequest body = createBody();
        body.setSystemId(0);
        Result<Integer> result = controller.createModel(body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);

        body.setSystemId(null);
        result = controller.createModel(body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldReturnNotLoginWhenSessionMissing() {
        Result<Integer> result = controller.createModel(createBody(), new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.createCount);
    }

    @Test
    public void createModelShouldMapIllegalArgumentToParamError() {
        fakeService.createError = new IllegalArgumentException("参数错误：所属系统别不存在");
        Result<Integer> result = controller.createModel(createBody(), sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals("参数错误：所属系统别不存在", result.getMessage());
    }

    @Test
    public void createModelShouldMapUnexpectedErrorToBizError() {
        fakeService.createError = new IllegalStateException("创建模型失败：未生成模型 id");
        Result<Integer> result = controller.createModel(createBody(), sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("创建模型失败：未生成模型 id", result.getMessage());
    }

    @Test
    public void getModelXmlShouldReturnSuccessWhenParamsValid() {
        DesignerModelVo vo = new DesignerModelVo();
        vo.setModelId(123);
        fakeService.modelVo = vo;

        Result<DesignerModelVo> result = controller.getModelXml("123", sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals("123", fakeService.lastModelId);
    }

    @Test
    public void getModelXmlShouldReturnParamErrorWhenIdInvalid() {
        Result<DesignerModelVo> result = controller.getModelXml("abc", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());

        result = controller.getModelXml("  ", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.getCount);
    }

    @Test
    public void getModelXmlShouldReturnNotLoginWhenSessionMissing() {
        Result<DesignerModelVo> result = controller.getModelXml("123", new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.getCount);
    }

    @Test
    public void getModelXmlShouldReturnBizErrorWhenModelNotFound() {
        fakeService.getError = new IllegalStateException("模型不存在！");
        Result<DesignerModelVo> result = controller.getModelXml("123", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("模型不存在！", result.getMessage());
    }

    @Test
    public void saveModelXmlShouldReturnSuccessWhenParamsValid() {
        DesignerSaveRequest body = saveBody();
        DesignerModelVo vo = new DesignerModelVo();
        fakeService.savedVo = vo;

        Result<DesignerModelVo> result = controller.saveModelXml("123", body, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals("123", fakeService.lastModelId);
        Assert.assertSame(body, fakeService.lastSaveRequest);
    }

    @Test
    public void saveModelXmlShouldReturnParamErrorWhenBodyMissing() {
        Result<DesignerModelVo> result = controller.saveModelXml("123", null, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.saveCount);
    }

    @Test
    public void saveModelXmlShouldReturnParamErrorWhenXmlBlank() {
        DesignerSaveRequest body = saveBody();
        body.setXml("  ");
        Result<DesignerModelVo> result = controller.saveModelXml("123", body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.saveCount);
    }

    @Test
    public void saveModelXmlShouldReturnParamErrorWhenXmlTooLarge() {
        DesignerSaveRequest body = saveBody();
        body.setXml(repeat('a', DesignerServiceImpl.MAX_XML_LENGTH + 1));
        Result<DesignerModelVo> result = controller.saveModelXml("123", body, sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.saveCount);
    }

    @Test
    public void saveModelXmlShouldReturnNotLoginWhenSessionMissing() {
        Result<DesignerModelVo> result = controller.saveModelXml("123", saveBody(), new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.saveCount);
    }

    @Test
    public void saveModelXmlShouldMapIllegalArgumentToParamError() {
        fakeService.saveError = new IllegalArgumentException("BPMN XML 解析失败：x");
        Result<DesignerModelVo> result = controller.saveModelXml("123", saveBody(), sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());
        Assert.assertEquals("BPMN XML 解析失败：x", result.getMessage());
    }

    @Test
    public void deployModelShouldReturnSuccessWhenParamsValid() {
        DesignerDeployVo vo = new DesignerDeployVo();
        vo.setDeploymentId("d1");
        fakeService.deployVo = vo;

        Result<DesignerDeployVo> result = controller.deployModel("123", sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals("123", fakeService.lastModelId);
    }

    @Test
    public void deployModelShouldReturnParamErrorWhenIdInvalidAndNotLoginWhenSessionMissing() {
        Result<DesignerDeployVo> result = controller.deployModel("x1", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());

        result = controller.deployModel("123", new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(0, fakeService.deployCount);
    }

    @Test
    public void deployModelShouldMapBizError() {
        fakeService.deployError = new IllegalStateException("该流程已被部署，不能重复部署！");
        Result<DesignerDeployVo> result = controller.deployModel("123", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
    }

    @Test
    public void traceShouldReturnSuccessAndValidateParams() {
        DesignerTraceVo vo = new DesignerTraceVo();
        fakeService.traceVo = vo;

        Result<DesignerTraceVo> result = controller.trace("10001", sessionOf("ADMIN"));
        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals("10001", fakeService.lastProcInstId);

        result = controller.trace(" ", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(), result.getCode());

        result = controller.trace("10001", new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(1, fakeService.traceCount);
    }

    @Test
    public void traceShouldMapBizError() {
        fakeService.traceError = new IllegalStateException("流程实例不存在！");
        Result<DesignerTraceVo> result = controller.trace("99999", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("流程实例不存在！", result.getMessage());
    }

    @Test
    public void dictShouldReturnSuccessAndRequireLogin() {
        DesignerDictVo vo = new DesignerDictVo();
        fakeService.dictVo = vo;

        Result<DesignerDictVo> result = controller.dict(sessionOf("ADMIN"));
        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals(1, fakeService.dictCount);

        result = controller.dict(new MockHttpSession());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), result.getCode());
        Assert.assertEquals(1, fakeService.dictCount);
    }

    @Test
    public void dictShouldMapUnexpectedError() {
        fakeService.dictError = new IllegalStateException("db down");
        Result<DesignerDictVo> result = controller.dict(sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertEquals("db down", result.getMessage());
    }

    @Test
    public void thumbnailShouldReturnPngWhenPresent() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        fakeService.thumbnail = png;

        ResponseEntity<byte[]> response = controller.thumbnail("123", sessionOf("ADMIN"));

        Assert.assertEquals(200, response.getStatusCodeValue());
        Assert.assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        Assert.assertArrayEquals(png, response.getBody());
        Assert.assertEquals("123", fakeService.lastModelId);
    }

    @Test
    public void thumbnailShouldReturnBadRequestWhenIdInvalid() {
        ResponseEntity<byte[]> response = controller.thumbnail("abc", sessionOf("ADMIN"));
        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals(0, fakeService.thumbnailCount);
    }

    @Test
    public void thumbnailShouldReturnUnauthorizedWhenNotLogin() {
        ResponseEntity<byte[]> response = controller.thumbnail("123", new MockHttpSession());
        Assert.assertEquals(401, response.getStatusCodeValue());
        Assert.assertEquals(0, fakeService.thumbnailCount);
    }

    @Test
    public void thumbnailShouldReturnNotFoundWhenMissingOrError() {
        fakeService.thumbnail = null;
        ResponseEntity<byte[]> response = controller.thumbnail("123", sessionOf("ADMIN"));
        Assert.assertEquals(404, response.getStatusCodeValue());

        fakeService.thumbnailError = new IllegalStateException("不是新版设计器格式");
        response = controller.thumbnail("123", sessionOf("ADMIN"));
        Assert.assertEquals(404, response.getStatusCodeValue());
    }

    private DesignerCreateRequest createBody() {
        DesignerCreateRequest body = new DesignerCreateRequest();
        body.setName("新建流程");
        body.setDescription("描述");
        body.setSystemId(1);
        return body;
    }

    private DesignerSaveRequest saveBody() {
        DesignerSaveRequest body = new DesignerSaveRequest();
        body.setName("新建流程");
        body.setDescription("描述");
        body.setXml("<definitions/>");
        return body;
    }


    @Test
    public void exportModelShouldReturnAttachmentWithRfc5987FileName() throws Exception {
        FakeExportService svc = new FakeExportService();
        Field field = ApiDesignerController.class.getDeclaredField("designerService");
        field.setAccessible(true);
        field.set(controller, svc);
        ResponseEntity<?> resp = controller.exportModel("60001", sessionOf("ADMIN"));
        Assert.assertEquals(200, resp.getStatusCodeValue());
        Assert.assertArrayEquals("<definitions/>".getBytes("UTF-8"), (byte[]) resp.getBody());
        String disposition = resp.getHeaders().getFirst("Content-Disposition");
        Assert.assertTrue(disposition.contains("attachment"));
        Assert.assertTrue(disposition.contains("filename*=UTF-8''"));
        Assert.assertTrue(disposition.contains("%E6%B5%8B%E8%AF%95"));
    }

    @Test
    public void importModelShouldValidateBodyAndLogin() {
        DesignerImportRequest body = new DesignerImportRequest();
        body.setName("导入");
        body.setSystemId(4);
        body.setXml("<definitions/>");
        fakeService.createdId = 99;
        Result<Integer> result = controller.importModel(body, sessionOf("ADMIN"));
        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(Integer.valueOf(99), result.getData());
        Assert.assertEquals(1, fakeService.importCount);
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(), controller.importModel(body, new MockHttpSession()).getCode());
    }

    @Test
    public void checkNameShouldReturnTrueWhenAvailable() {
        Result<Boolean> result = controller.checkName("报销流程", "4", sessionOf("ADMIN"));
        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(Boolean.TRUE, result.getData());
        Assert.assertEquals(1, fakeService.checkNameCount);
    }

    @Test
    public void checkNameShouldReturnParamErrorWhenParamInvalid() {
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(),
                controller.checkName("  ", "4", sessionOf("ADMIN")).getCode());
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(),
                controller.checkName("报销流程", "abc", sessionOf("ADMIN")).getCode());
        Assert.assertEquals(0, fakeService.checkNameCount);
    }

    @Test
    public void checkNameShouldMapDuplicateToBizError() {
        fakeService.checkNameError = new Exception("流程名称重复，操作失败！");
        Result<Boolean> result = controller.checkName("报销流程", "4", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertTrue(result.getMessage().contains("流程名称重复"));
    }

    @Test
    public void copyModelShouldReturnNewIdWhenParamsValid() {
        fakeService.copiedId = 456;
        DesignerCopyRequest body = new DesignerCopyRequest();
        body.setName("报销流程_copy");
        body.setDescription("副本");
        body.setSystemId(4);

        Result<Integer> result = controller.copyModel("41", body, sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertEquals(Integer.valueOf(456), result.getData());
        Assert.assertEquals(1, fakeService.copyCount);
        Assert.assertEquals("41", fakeService.lastModelId);
        Assert.assertSame(body, fakeService.lastCopyRequest);
    }

    @Test
    public void copyModelShouldValidateBodyAndLogin() {
        Assert.assertEquals(ResultCodeEnum.PARAM_ERROR.getCode(),
                controller.copyModel("41", null, sessionOf("ADMIN")).getCode());
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(),
                controller.copyModel("41", copyBody(), new MockHttpSession()).getCode());
        Assert.assertEquals(0, fakeService.copyCount);
    }

    @Test
    public void modelStatShouldReturnStatAndRequireLogin() {
        DesignerModelStatVo vo = new DesignerModelStatVo();
        vo.setModelId(41);
        vo.setDeployed(Boolean.FALSE);
        vo.setDeletable(Boolean.TRUE);
        fakeService.statVo = vo;

        Result<DesignerModelStatVo> result = controller.modelStat("41", sessionOf("ADMIN"));

        Assert.assertTrue(result.isSuccess());
        Assert.assertSame(vo, result.getData());
        Assert.assertEquals(1, fakeService.statCount);
        Assert.assertEquals(ResultCodeEnum.NOT_LOGIN.getCode(),
                controller.modelStat("41", new MockHttpSession()).getCode());
    }

    @Test
    public void modelStatShouldMapBizError() {
        fakeService.statError = new Exception("该流程不存在，操作失败！");
        Result<DesignerModelStatVo> result = controller.modelStat("41", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), result.getCode());
        Assert.assertTrue(result.getMessage().contains("流程不存在"));
    }

    @Test
    public void offlineModelShouldCallServiceAndMapBizError() {
        Result<Void> ok = controller.offlineModel("41", sessionOf("ADMIN"));
        Assert.assertTrue(ok.isSuccess());
        Assert.assertEquals(1, fakeService.offlineCount);

        fakeService.offlineError = new Exception("该流程有正在运行中的实例，无法下线！");
        Result<Void> failed = controller.offlineModel("41", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), failed.getCode());
        Assert.assertTrue(failed.getMessage().contains("无法下线"));
    }

    @Test
    public void deleteModelShouldCallServiceAndMapBizError() {
        Result<Void> ok = controller.deleteModel("41", sessionOf("ADMIN"));
        Assert.assertTrue(ok.isSuccess());
        Assert.assertEquals(1, fakeService.deleteCount);

        fakeService.deleteError = new Exception("流程已被部署，不能删除！");
        Result<Void> failed = controller.deleteModel("41", sessionOf("ADMIN"));
        Assert.assertEquals(ResultCodeEnum.BIZ_ERROR.getCode(), failed.getCode());
        Assert.assertTrue(failed.getMessage().contains("不能删除"));
    }

    private static DesignerCopyRequest copyBody() {
        DesignerCopyRequest body = new DesignerCopyRequest();
        body.setName("报销流程_copy");
        body.setSystemId(4);
        return body;
    }

    private static class FakeExportService extends FakeDesignerService {
        @Override
        public byte[] exportModel(String modelId) throws Exception {
            return "<definitions/>".getBytes("UTF-8");
        }
        @Override
        public DesignerModelVo getModelXml(String modelId) throws Exception {
            DesignerModelVo vo = new DesignerModelVo();
            vo.setModelId(60001);
            vo.setName("测试流程");
            return vo;
        }
    }
    private MockHttpSession sessionOf(String loginUser) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUserHelper.LOGIN_USER_ATTR, loginUser);
        return session;
    }

    private String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * 设计器服务的手写替身。
     */
    private static class FakeDesignerService implements DesignerService {

        private Integer createdId;
        private DesignerModelVo modelVo;
        private DesignerModelVo savedVo;
        private DesignerDeployVo deployVo;
        private DesignerTraceVo traceVo;
        private DesignerDictVo dictVo;
        private byte[] thumbnail;
        private Exception thumbnailError;
        private int thumbnailCount;

        private Exception createError;
        private Exception getError;
        private Exception saveError;
        private Exception deployError;
        private Exception traceError;
        private Exception dictError;

        private int createCount;
        private int getCount;
        private int saveCount;
        private int deployCount;
        private int traceCount;
        private int dictCount;

        private byte[] exportBytes;
        private int importCount;
        private int exportCount;
        private String importedName;

        @Override
        public Integer importModel(String loginUser, DesignerImportRequest request) throws Exception {
            importCount++;
            lastLoginUser = loginUser;
            importedName = request == null ? null : request.getName();
            if (createError != null) throw createError;
            return createdId;
        }

        @Override
        public byte[] exportModel(String modelId) throws Exception {
            exportCount++;
            lastModelId = modelId;
            if (getError != null) throw getError;
            return exportBytes;
        }

        private String lastLoginUser;
        private DesignerCreateRequest lastCreateRequest;
        private DesignerSaveRequest lastSaveRequest;
        private String lastModelId;
        private String lastProcInstId;

        @Override
        public Integer createModel(String loginUser, DesignerCreateRequest request) throws Exception {
            createCount++;
            lastLoginUser = loginUser;
            lastCreateRequest = request;
            if (createError != null) {
                throw createError;
            }
            return createdId;
        }

        @Override
        public DesignerModelVo getModelXml(String modelId) throws Exception {
            getCount++;
            lastModelId = modelId;
            if (getError != null) {
                throw getError;
            }
            return modelVo;
        }

        @Override
        public DesignerModelVo saveModelXml(String modelId, DesignerSaveRequest request) throws Exception {
            saveCount++;
            lastModelId = modelId;
            lastSaveRequest = request;
            if (saveError != null) {
                throw saveError;
            }
            return savedVo;
        }

        @Override
        public DesignerDeployVo deployModel(String modelId) throws Exception {
            deployCount++;
            lastModelId = modelId;
            if (deployError != null) {
                throw deployError;
            }
            return deployVo;
        }

        @Override
        public DesignerTraceVo trace(String procInstId) throws Exception {
            traceCount++;
            lastProcInstId = procInstId;
            if (traceError != null) {
                throw traceError;
            }
            return traceVo;
        }

        @Override
        public DesignerDictVo dict() {
            dictCount++;
            if (dictError instanceof RuntimeException) {
                throw (RuntimeException) dictError;
            }
            return dictVo;
        }

        @Override
        public byte[] getThumbnail(String modelId) throws Exception {
            thumbnailCount++;
            lastModelId = modelId;
            if (thumbnailError != null) {
                throw thumbnailError;
            }
            return thumbnail;
        }

        private DesignerModelStatVo statVo;
        private Exception statError;
        private Exception deleteError;
        private Exception offlineError;
        private Exception checkNameError;
        private Exception copyError;
        private Integer copiedId;
        private DesignerCopyRequest lastCopyRequest;
        private int checkNameCount;
        private int copyCount;
        private int statCount;
        private int offlineCount;
        private int deleteCount;

        @Override
        public void checkModelName(String name, Integer systemId) throws Exception {
            checkNameCount++;
            if (checkNameError != null) {
                throw checkNameError;
            }
        }

        @Override
        public Integer copyModel(String loginUser, String sourceModelId, DesignerCopyRequest request) throws Exception {
            copyCount++;
            lastLoginUser = loginUser;
            lastModelId = sourceModelId;
            lastCopyRequest = request;
            if (copyError != null) {
                throw copyError;
            }
            return copiedId;
        }

        @Override
        public DesignerModelStatVo modelStat(String modelId) throws Exception {
            statCount++;
            lastModelId = modelId;
            if (statError != null) {
                throw statError;
            }
            return statVo;
        }

        @Override
        public void offlineModel(String modelId) throws Exception {
            offlineCount++;
            lastModelId = modelId;
            if (offlineError != null) {
                throw offlineError;
            }
        }

        @Override
        public void deleteModel(String modelId) throws Exception {
            deleteCount++;
            lastModelId = modelId;
            if (deleteError != null) {
                throw deleteError;
            }
        }
    }
}
