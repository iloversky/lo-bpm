package com.cxt.api.service.impl;

import com.cxt.api.dto.DesignerCreateRequest;
import com.cxt.api.dto.DesignerSaveRequest;
import com.cxt.api.mapper.ApiSystemMapper;
import com.cxt.api.mapper.ApiUserMapper;
import com.cxt.dao.mapper.ModelMapper;
import com.cxt.entity.ModelDetail;
import com.cxt.entity.ProcModel;
import com.cxt.entity.SystemType;
import com.cxt.vo.DesignerDeployVo;
import com.cxt.vo.DesignerModelVo;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.Model;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 新版设计器服务单测（D-04 存储标识 / D-05 保存 / D-06 XML 直部署）。
 *
 * <p>运行环境 JDK 17 + Mockito 2.15 存在 ByteBuddy 兼容问题，这里用 JDK 动态代理
 * 手写替身，只模拟本服务实际调用的 Activiti 接口方法。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerServiceImplTest {

    private DesignerServiceImpl service;
    private FakeRepo repo;
    private FakeModelMapper modelMapper;
    private FakeSystemMapper systemMapper;

    @Before
    public void setUp() throws Exception {
        service = new DesignerServiceImpl();
        repo = new FakeRepo();
        modelMapper = new FakeModelMapper();
        systemMapper = new FakeSystemMapper();
        inject("repositoryService", repo.proxy);
        inject("historyService", proxy(HistoryService.class, (p, m, args) -> null));
        inject("taskService", proxy(TaskService.class, (p, m, args) -> null));
        inject("modelMapper", modelMapper.proxy);
        inject("apiUserMapper", proxy(ApiUserMapper.class, (p, m, args) -> null));
        inject("apiSystemMapper", systemMapper.proxy);
    }

    @Test
    public void createModelShouldWriteBpmn2CategoryAndInitialXmlWithDiagram() {
        systemMapper.systems = Collections.singletonList(system("4", "演示"));
        repo.newModel = fakeModel("50001", null, null, null, null);

        DesignerCreateRequest request = new DesignerCreateRequest();
        request.setName("  报销流程  ");
        request.setDescription(" 描述 ");
        request.setSystemId(4);

        Integer modelId = service.createModel("ADMIN", request);

        Assert.assertEquals(Integer.valueOf(50001), modelId);
        Assert.assertEquals("报销流程", repo.newModel.getName());
        Assert.assertEquals("bpmn2", repo.newModel.getCategory());
        Assert.assertNotNull(repo.savedModel);
        Assert.assertEquals("bpmn2", repo.savedCategory);
        Assert.assertTrue(repo.savedMeta.contains("\"name\":\"报销流程\""));
        Assert.assertNotNull(repo.savedEditorSource);
        String xml = new String(repo.savedEditorSource, StandardCharsets.UTF_8);
        Assert.assertTrue(xml.contains("process id=\"process_50001\""));
        Assert.assertTrue(xml.contains("<bpmndi:BPMNDiagram"));
        Assert.assertTrue(xml.contains("bpmnElement=\"process_50001\""));
        Assert.assertNotNull(modelMapper.addedDetail);
        Assert.assertEquals("50001", modelMapper.addedDetail.getModelId());
        Assert.assertEquals("ADMIN", modelMapper.addedDetail.getCreUserId());
        Assert.assertEquals("4", modelMapper.addedDetail.getSystemId());
        Assert.assertEquals("0", modelMapper.addedDetail.getDepStatus());
        Assert.assertEquals("1", modelMapper.addedDetail.getDataStatus());
    }

    @Test
    public void createModelShouldRejectUnknownSystem() {
        systemMapper.systems = Collections.emptyList();
        DesignerCreateRequest request = new DesignerCreateRequest();
        request.setName("报销流程");
        request.setSystemId(999);
        try {
            service.createModel("ADMIN", request);
            Assert.fail("应抛出 IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("所属系统别不存在"));
        }
        Assert.assertNull(repo.savedModel);
    }

    @Test
    public void getModelXmlShouldRejectLegacyModel() {
        repo.model = fakeModel("2503", "旧流程", null, "{}", null);
        try {
            service.getModelXml("2503");
            Assert.fail("应拒绝非 bpmn2 模型");
        } catch (IllegalStateException e) {
            Assert.assertTrue(e.getMessage().contains("不是新版设计器格式"));
        }
    }

    @Test
    public void getModelXmlShouldReturnXmlAndMeta() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2",
                "{\"name\":\"报销流程\",\"description\":\"旧描述\",\"revision\":1}", null);
        repo.source = "<definitions />".getBytes(StandardCharsets.UTF_8);
        ProcModel procModel = new ProcModel();
        procModel.setId("50001");
        procModel.setSystemId("4");
        modelMapper.procModel = procModel;

        DesignerModelVo vo = service.getModelXml("50001");

        Assert.assertEquals(Integer.valueOf(50001), vo.getModelId());
        Assert.assertEquals("报销流程", vo.getName());
        Assert.assertEquals("旧描述", vo.getDescription());
        Assert.assertEquals(Integer.valueOf(4), vo.getSystemId());
        Assert.assertEquals("bpmn2", vo.getCategory());
        Assert.assertEquals(Boolean.FALSE, vo.getDeployed());
        Assert.assertEquals("<definitions />", vo.getXml());
    }

    @Test
    public void saveModelXmlShouldPersistXmlAndSyncNameDescription() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2",
                "{\"name\":\"报销流程\",\"revision\":1}", null);
        repo.source = MINIMAL_XML.getBytes(StandardCharsets.UTF_8);

        DesignerSaveRequest request = new DesignerSaveRequest();
        request.setName("新名称");
        request.setDescription("新描述");
        request.setXml(MINIMAL_XML);

        DesignerModelVo vo = service.saveModelXml("50001", request);

        Assert.assertEquals("新名称", vo.getName());
        Assert.assertEquals("新描述", vo.getDescription());
        Assert.assertEquals("新名称", repo.model.getName());
        Assert.assertTrue(repo.model.getMetaInfo().contains("\"name\":\"新名称\""));
        Assert.assertTrue(repo.model.getMetaInfo().contains("\"description\":\"新描述\""));
        Assert.assertNotNull(repo.savedModel);
        Assert.assertNotNull(repo.savedEditorSource);
        Assert.assertEquals(MINIMAL_XML, new String(repo.savedEditorSource, StandardCharsets.UTF_8));
    }

    @Test
    public void saveModelXmlShouldRejectDeployedModel() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2", "{\"name\":\"报销流程\",\"revision\":1}", "d-1");
        DesignerSaveRequest request = new DesignerSaveRequest();
        request.setName("新名称");
        request.setXml(MINIMAL_XML);
        try {
            service.saveModelXml("50001", request);
            Assert.fail("已部署模型不允许保存");
        } catch (IllegalStateException e) {
            Assert.assertTrue(e.getMessage().contains("已被部署"));
        }
        Assert.assertNull(repo.savedModel);
    }

    @Test
    public void saveModelXmlShouldRejectXmlWithoutProcess() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2", "{\"name\":\"报销流程\",\"revision\":1}", null);
        DesignerSaveRequest request = new DesignerSaveRequest();
        request.setName("x");
        request.setXml("<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\"></definitions>");
        try {
            service.saveModelXml("50001", request);
            Assert.fail("无 process 应校验失败");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("流程定义不能为空"));
        }
    }

    @Test
    public void saveModelXmlShouldGeneratePngThumbnailFromSvg() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2",
                "{\"name\":\"报销流程\",\"revision\":1}", null);
        repo.source = MINIMAL_XML.getBytes(StandardCharsets.UTF_8);
        String svg = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"120\" height=\"60\">\n"
                + "  <rect x=\"0\" y=\"0\" width=\"120\" height=\"60\" fill=\"#ffffff\" />\n"
                + "  <rect x=\"20\" y=\"15\" width=\"80\" height=\"30\" fill=\"#6366f1\" />\n"
                + "</svg>";
        DesignerSaveRequest request = new DesignerSaveRequest();
        request.setName("报销流程");
        request.setXml(MINIMAL_XML);
        request.setSvg(svg);

        service.saveModelXml("50001", request);

        Assert.assertNotNull(repo.savedExtra);
        Assert.assertTrue(repo.savedExtra.length > 0);
        Assert.assertEquals((byte) 0x89, repo.savedExtra[0]);
        Assert.assertEquals('P', repo.savedExtra[1]);
        Assert.assertEquals('N', repo.savedExtra[2]);
        Assert.assertEquals('G', repo.savedExtra[3]);
    }

    @Test
    public void getThumbnailShouldReturnBytesForBpmn2AndRejectLegacy() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2", "{\"name\":\"报销流程\",\"revision\":1}", null);
        repo.sourceExtra = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        byte[] png = service.getThumbnail("50001");
        Assert.assertArrayEquals(repo.sourceExtra, png);

        repo.model = fakeModel("2503", "旧流程", null, "{}", null);
        try {
            service.getThumbnail("2503");
            Assert.fail("旧模型不支持新版缩略图");
        } catch (IllegalStateException e) {
            Assert.assertTrue(e.getMessage().contains("不是新版设计器格式"));
        }
    }

    @Test
    public void deployModelShouldDeployXmlAndUpdateDepStatus() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2", "{\"name\":\"报销流程\",\"revision\":1}", null);
        repo.source = MINIMAL_XML.getBytes(StandardCharsets.UTF_8);

        DesignerDeployVo vo = service.deployModel("50001");

        Assert.assertEquals("70001", vo.getDeploymentId());
        Assert.assertEquals("Flow_1:1:70002", vo.getProcessDefinitionId());
        Assert.assertEquals("Flow_1", vo.getProcessDefinitionKey());
        Assert.assertEquals(Integer.valueOf(1), vo.getVersion());
        Assert.assertEquals("报销流程.bpmn20.xml", repo.deploymentResourceName);
        Assert.assertEquals(MINIMAL_XML, new String(repo.deploymentBytes, StandardCharsets.UTF_8));
        Assert.assertEquals("70001", modelMapper.updatedDepId);
        Assert.assertEquals("50001", modelMapper.updatedDepModelId);
        Assert.assertEquals("1", modelMapper.updatedStat);
        Assert.assertEquals("50001", modelMapper.updatedStatModelId);
    }

    @Test
    public void deployModelShouldRejectAlreadyDeployedModel() {
        repo.model = fakeModel("50001", "报销流程", "bpmn2", "{\"name\":\"报销流程\",\"revision\":1}", null);
        modelMapper.depStatus = "1";
        try {
            service.deployModel("50001");
            Assert.fail("已部署模型不允许重复部署");
        } catch (IllegalStateException e) {
            Assert.assertTrue(e.getMessage().contains("不能重复部署"));
        }
        Assert.assertNull(repo.deploymentResourceName);
    }

    private static final String MINIMAL_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                    + "xmlns:activiti=\"http://activiti.org/bpmn\" "
                    + "targetNamespace=\"http://activiti.org/processdef\">\n"
                    + "  <process id=\"Flow_1\" name=\"报销流程\" isExecutable=\"true\">\n"
                    + "    <startEvent id=\"Start\" />\n"
                    + "    <endEvent id=\"End\" />\n"
                    + "  </process>\n"
                    + "</definitions>";

    private SystemType system(String id, String name) {
        SystemType type = new SystemType();
        type.setId(id);
        type.setSysName(name);
        type.setSysCode("DEMO");
        return type;
    }

    private void inject(String name, Object value) throws Exception {
        Field field = DesignerServiceImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    /** Model 接口动态替身：用 map 保存 getter/setter 状态 */
    private static Model fakeModel(String id, String name, String category, String metaInfo, String deploymentId) {
        final Map<String, Object> state = new HashMap<String, Object>();
        state.put("id", id);
        state.put("name", name);
        state.put("category", category);
        state.put("metaInfo", metaInfo);
        state.put("deploymentId", deploymentId);
        return proxy(Model.class, (p, method, args) -> {
            String m = method.getName();
            if (m.startsWith("get")) {
                String key = Character.toLowerCase(m.charAt(3)) + m.substring(4);
                return state.get(key);
            }
            if (m.startsWith("set") && args != null && args.length == 1) {
                String key = Character.toLowerCase(m.charAt(3)) + m.substring(4);
                state.put(key, args[0]);
                return null;
            }
            if ("hasEditorSource".equals(m) || "hasEditorSourceExtra".equals(m)) {
                return Boolean.FALSE;
            }
            return null;
        });
    }

    /** 系统别 Mapper 替身 */
    private static class FakeSystemMapper {
        private java.util.List<SystemType> systems = new java.util.ArrayList<SystemType>();
        private final ApiSystemMapper proxy = proxy(ApiSystemMapper.class, (p, method, args) -> {
            if ("listSystems".equals(method.getName())) {
                return systems;
            }
            return null;
        });
    }

    /** ModelMapper 替身 */
    private static class FakeModelMapper {
        private String depStatus = "0";
        private ProcModel procModel;
        private ModelDetail addedDetail;
        private String updatedDepId;
        private String updatedDepModelId;
        private String updatedStat;
        private String updatedStatModelId;
        private final ModelMapper proxy = proxy(ModelMapper.class, (p, method, args) -> {
            String m = method.getName();
            if ("addModelDetail".equals(m)) {
                addedDetail = (ModelDetail) args[0];
                return null;
            }
            if ("checkDepStat".equals(m)) {
                return depStatus;
            }
            if ("findModelById".equals(m)) {
                return procModel;
            }
            if ("updateDepId".equals(m)) {
                updatedDepId = (String) args[0];
                updatedDepModelId = (String) args[1];
                return null;
            }
            if ("updateDepStat".equals(m)) {
                updatedStat = (String) args[0];
                updatedStatModelId = (String) args[1];
                return null;
            }
            return null;
        });
    }

    /** RepositoryService / DeploymentBuilder / 查询接口替身 */
    private static class FakeRepo {
        private Model model;
        private Model newModel;
        private byte[] source;
        private Model savedModel;
        private String savedCategory;
        private String savedMeta;
        private byte[] savedEditorSource;
        private byte[] savedExtra;
        private byte[] sourceExtra;
        private String deploymentResourceName;
        private byte[] deploymentBytes;

        private final RepositoryService proxy;

        private FakeRepo() {
            final DeploymentBuilder[] builderRef = new DeploymentBuilder[1];
            final Deployment deployment = proxy(Deployment.class, (p, method, args) ->
                    "getId".equals(method.getName()) ? "70001" : null);
            final ProcessDefinition processDefinition = proxy(ProcessDefinition.class, (p, method, args) -> {
                if ("getId".equals(method.getName())) {
                    return "Flow_1:1:70002";
                }
                if ("getKey".equals(method.getName())) {
                    return "Flow_1";
                }
                if ("getVersion".equals(method.getName())) {
                    return 1;
                }
                return null;
            });
            final ProcessDefinitionQuery pdQuery = proxy(ProcessDefinitionQuery.class, (p, method, args) -> {
                if ("deploymentId".equals(method.getName())) {
                    return p;
                }
                if ("singleResult".equals(method.getName())) {
                    return processDefinition;
                }
                return null;
            });
            builderRef[0] = proxy(DeploymentBuilder.class, (p, method, args) -> {
                String m = method.getName();
                if ("name".equals(m)) {
                    return p;
                }
                if ("addInputStream".equals(m)) {
                    deploymentResourceName = (String) args[0];
                    deploymentBytes = readAll((InputStream) args[1]);
                    return p;
                }
                if ("deploy".equals(m)) {
                    return deployment;
                }
                return null;
            });
            proxy = proxy(RepositoryService.class, (p, method, args) -> {
                String m = method.getName();
                if ("newModel".equals(m)) {
                    return newModel;
                }
                if ("saveModel".equals(m)) {
                    Model saved = (Model) args[0];
                    savedModel = saved;
                    savedCategory = saved.getCategory();
                    savedMeta = saved.getMetaInfo();
                    return null;
                }
                if ("addModelEditorSource".equals(m)) {
                    savedEditorSource = (byte[]) args[1];
                    return null;
                }
                if ("getModel".equals(m)) {
                    return model;
                }
                if ("getModelEditorSource".equals(m)) {
                    return source;
                }
                if ("addModelEditorSourceExtra".equals(m)) {
                    savedExtra = (byte[]) args[1];
                    return null;
                }
                if ("getModelEditorSourceExtra".equals(m)) {
                    return sourceExtra;
                }
                if ("createDeployment".equals(m)) {
                    return builderRef[0];
                }
                if ("createProcessDefinitionQuery".equals(m)) {
                    return pdQuery;
                }
                return null;
            });
        }

        private static byte[] readAll(InputStream in) {
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                int len;
                while ((len = in.read(buffer)) != -1) {
                    out.write(buffer, 0, len);
                }
                return out.toByteArray();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}