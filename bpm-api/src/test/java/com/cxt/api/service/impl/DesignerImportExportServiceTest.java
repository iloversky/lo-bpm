package com.cxt.api.service.impl;

import com.cxt.api.dto.DesignerImportRequest;
import com.cxt.api.mapper.ApiSystemMapper;
import com.cxt.api.mapper.ApiUserMapper;
import com.cxt.dao.mapper.ModelMapper;
import com.cxt.entity.ModelDetail;
import com.cxt.entity.SystemType;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.Model;
import org.flowable.engine.repository.ModelQuery;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Q-01/Q-02 导入导出服务单测。 */
public class DesignerImportExportServiceTest {
    private DesignerServiceImpl service;
    private RepositoryService repo;
    private Map<String, Object> modelState;
    private Model model;
    private ModelDetail addedDetail;
    private long sameNameCount;
    private byte[] storedXml;

    @Before
    public void setUp() throws Exception {
        service = new DesignerServiceImpl();
        sameNameCount = 0;
        modelState = new HashMap<String, Object>();
        modelState.put("id", "60001");
        model = (Model) Proxy.newProxyInstance(Model.class.getClassLoader(), new Class[]{Model.class}, new InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                String n = m.getName();
                if (n.startsWith("get")) {
                    String k = Character.toLowerCase(n.charAt(3)) + n.substring(4);
                    return modelState.get(k);
                }
                if (n.startsWith("set")) {
                    String k = Character.toLowerCase(n.charAt(3)) + n.substring(4);
                    modelState.put(k, a[0]);
                    return null;
                }
                return null;
            }
        });
        repo = (RepositoryService) Proxy.newProxyInstance(RepositoryService.class.getClassLoader(), new Class[]{RepositoryService.class}, new InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                String n = m.getName();
                if ("newModel".equals(n)) return model;
                if ("saveModel".equals(n)) return null;
                if ("addModelEditorSource".equals(n)) { storedXml = (byte[]) a[1]; return null; }
                if ("getModel".equals(n)) return model;
                if ("getModelEditorSource".equals(n)) return storedXml;
                if ("createModelQuery".equals(n)) return modelQuery();
                return null;
            }
        });
        ApiSystemMapper sys = (ApiSystemMapper) Proxy.newProxyInstance(ApiSystemMapper.class.getClassLoader(), new Class[]{ApiSystemMapper.class}, new InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                SystemType st = new SystemType();
                st.setId("4");
                return Collections.singletonList(st);
            }
        });
        ModelMapper mm = (ModelMapper) Proxy.newProxyInstance(ModelMapper.class.getClassLoader(), new Class[]{ModelMapper.class}, new InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                if ("addModelDetail".equals(m.getName())) addedDetail = (ModelDetail) a[0];
                return null;
            }
        });
        inject("repositoryService", repo);
        inject("historyService", Proxy.newProxyInstance(HistoryService.class.getClassLoader(), new Class[]{HistoryService.class}, (p,m,a)->null));
        inject("taskService", Proxy.newProxyInstance(TaskService.class.getClassLoader(), new Class[]{TaskService.class}, (p,m,a)->null));
        inject("modelMapper", mm);
        inject("apiUserMapper", Proxy.newProxyInstance(ApiUserMapper.class.getClassLoader(), new Class[]{ApiUserMapper.class}, (p,m,a)->null));
        inject("apiSystemMapper", sys);
    }
    private ModelQuery modelQuery() {
        return (ModelQuery) Proxy.newProxyInstance(ModelQuery.class.getClassLoader(), new Class[]{ModelQuery.class}, new InvocationHandler() {
            public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                if ("count".equals(m.getName())) return sameNameCount;
                return p;
            }
        });
    }
    private void inject(String name, Object value) throws Exception {
        Field f = DesignerServiceImpl.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }
    private static final String BPMN_DI = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\" xmlns:omgdc=\"http://www.omg.org/spec/DD/20100524/DC\" xmlns:omgdi=\"http://www.omg.org/spec/DD/20100524/DI\" targetNamespace=\"t\"><process id=\"p1\" name=\"导入流程\" isExecutable=\"true\"><startEvent id=\"s1\"/></process><bpmndi:BPMNDiagram id=\"d\"><bpmndi:BPMNPlane id=\"pl\" bpmnElement=\"p1\"><bpmndi:BPMNShape id=\"sh\" bpmnElement=\"s1\"><omgdc:Bounds x=\"10\" y=\"10\" width=\"36\" height=\"36\"/></bpmndi:BPMNShape></bpmndi:BPMNPlane></bpmndi:BPMNDiagram></definitions>";
    private static final String BPMN_NO_DI = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" targetNamespace=\"t\"><process id=\"p1\" isExecutable=\"true\"><startEvent id=\"s1\"/></process></definitions>";

    @Test
    public void importShouldSaveBpmn2ModelWithDi() throws Exception {
        DesignerImportRequest req = new DesignerImportRequest();
        req.setName("导入流程");
        req.setSystemId(4);
        req.setXml(BPMN_DI);
        Assert.assertEquals(Integer.valueOf(60001), service.importModel("ADMIN", req));
        Assert.assertEquals("bpmn2", modelState.get("category"));
        Assert.assertEquals(BPMN_DI, new String(storedXml, StandardCharsets.UTF_8));
        Assert.assertNotNull(addedDetail);
        Assert.assertEquals("0", addedDetail.getDepStatus());
    }

    @Test
    public void importShouldRejectWithoutDi() throws Exception {
        DesignerImportRequest req = new DesignerImportRequest();
        req.setName("无图流程");
        req.setSystemId(4);
        req.setXml(BPMN_NO_DI);
        try { service.importModel("ADMIN", req); Assert.fail(); } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("DI"));
        }
    }

    @Test
    public void importShouldRejectDuplicateName() throws Exception {
        sameNameCount = 1;
        DesignerImportRequest req = new DesignerImportRequest();
        req.setName("重复流程");
        req.setSystemId(4);
        req.setXml(BPMN_DI);
        try { service.importModel("ADMIN", req); Assert.fail(); } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("已存在"));
        }
    }

    @Test
    public void exportShouldReturnStoredXml() throws Exception {
        modelState.put("category", "bpmn2");
        storedXml = BPMN_DI.getBytes(StandardCharsets.UTF_8);
        Assert.assertEquals(BPMN_DI, new String(service.exportModel("60001"), StandardCharsets.UTF_8));
    }

    @Test
    public void exportShouldRejectEmptyXml() throws Exception {
        modelState.put("category", "bpmn2");
        storedXml = new byte[0];
        try { service.exportModel("60001"); Assert.fail(); } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("为空"));
        }
    }
}
