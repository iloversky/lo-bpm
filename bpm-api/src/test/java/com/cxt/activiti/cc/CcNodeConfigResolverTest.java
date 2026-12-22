package com.cxt.activiti.cc;

import com.cxt.api.support.CcConfig;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExtensionAttribute;
import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.RepositoryService;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * 节点知会配置读取器单测（运行时从 BpmnModel 解析，不落库）。
 *
 * <p>覆盖：extensionElements 正式载体（唯一来源，documentation cc: 兜底已于 D-28 下线）、
 * 子流程内节点、按 procDefId 缓存、非法配置忽略与流程定义读取失败的降级。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class CcNodeConfigResolverTest {

    private CcNodeConfigResolver resolver;
    private FakeRepository fakeRepository;

    @Before
    public void setUp() throws Exception {
        resolver = new CcNodeConfigResolver();
        fakeRepository = new FakeRepository();
        Field field = CcNodeConfigResolver.class.getDeclaredField("repositoryService");
        field.setAccessible(true);
        field.set(resolver, fakeRepository.proxy());
        fakeRepository.model = buildModel();
    }

    @Test
    public void shouldResolveFromExtensionElements() {
        List<CcConfig> configs = resolver.resolve("leave:1:1001", "usertask2");

        Assert.assertEquals(2, configs.size());
        Assert.assertEquals("USER", configs.get(0).getCcType());
        Assert.assertEquals("LISI", configs.get(0).getCcValue());
        // STARTER 的 ccValue 按契约可为空
        Assert.assertEquals("STARTER", configs.get(1).getCcType());
        Assert.assertEquals("", configs.get(1).getCcValue());
    }

    @Test
    public void shouldIgnoreDocumentationFallbackAfterD28() {
        // D-28 已下线 documentation cc: JSON 兜底：仅 documentation 配置的节点不再生效
        List<CcConfig> configs = resolver.resolve("leave:1:1001", "usertask3");

        Assert.assertTrue(configs.isEmpty());
    }

    @Test
    public void shouldIgnoreDocumentationWhenExtensionElementsExist() {
        List<CcConfig> configs = resolver.resolve("leave:1:1001", "usertask4");

        Assert.assertEquals(1, configs.size());
        Assert.assertEquals("USER", configs.get(0).getCcType());
        Assert.assertEquals("ONLY_EXT", configs.get(0).getCcValue());
    }

    @Test
    public void shouldReturnEmptyWhenNodeHasNoConfig() {
        Assert.assertTrue(resolver.resolve("leave:1:1001", "usertask1").isEmpty());
        Assert.assertTrue(resolver.resolve("leave:1:1001", "not-exist").isEmpty());
        Assert.assertTrue(resolver.resolve(null, "usertask2").isEmpty());
        Assert.assertTrue(resolver.resolve("leave:1:1001", " ").isEmpty());
    }

    @Test
    public void shouldFindNodeInsideSubProcess() {
        List<CcConfig> configs = resolver.resolve("leave:1:1001", "subtask1");

        Assert.assertEquals(1, configs.size());
        Assert.assertEquals("SUBMITTER", configs.get(0).getCcType());
        Assert.assertEquals("", configs.get(0).getCcValue());
    }

    @Test
    public void shouldIgnoreUnknownTypeAndMalformedJson() {
        Assert.assertTrue(resolver.resolve("leave:1:1001", "usertask5").isEmpty());
        Assert.assertTrue(resolver.resolve("leave:1:1001", "usertask6").isEmpty());
    }

    @Test
    public void shouldCacheByProcessDefinitionId() {
        resolver.resolve("leave:1:1001", "usertask2");
        resolver.resolve("leave:1:1001", "usertask3");
        resolver.resolve("leave:1:1001", "not-exist");

        Assert.assertEquals(1, fakeRepository.getBpmnModelCalls);

        // 新版本流程定义（新的 procDefId）重新读取
        resolver.resolve("leave:2:1002", "usertask2");
        Assert.assertEquals(2, fakeRepository.getBpmnModelCalls);
    }

    @Test
    public void shouldReturnEmptyAndNotCacheWhenRepositoryFails() {
        fakeRepository.error = new IllegalStateException("流程定义不存在");

        Assert.assertTrue(resolver.resolve("leave:9:9999", "usertask2").isEmpty());
        Assert.assertTrue(resolver.resolve("leave:9:9999", "usertask2").isEmpty());
        Assert.assertEquals(2, fakeRepository.getBpmnModelCalls);
    }

    /** 构造测试用 BpmnModel：含普通节点、兜底节点、双来源节点、非法节点与子流程节点 */
    private BpmnModel buildModel() {
        BpmnModel model = new BpmnModel();
        Process process = new Process();
        process.setId("leave");

        // 无配置节点
        UserTask plain = userTask("usertask1", "提交申请");
        process.addFlowElement(plain);

        // extensionElements 正式载体
        UserTask ext = userTask("usertask2", "部门经理审批");
        ext.addExtensionElement(ccElement("USER", "LISI"));
        ext.addExtensionElement(ccElement("STARTER", ""));
        process.addFlowElement(ext);

        // documentation 兜底
        UserTask doc = userTask("usertask3", "财务审核");
        doc.setDocumentation("cc:[{\"ccType\":\"ROLE\",\"ccValue\":\"FINANCE\"},{\"ccType\":\"VAR\",\"ccValue\":\"notifyUsers\"}]");
        process.addFlowElement(doc);

        // 两种来源并存：以 extensionElements 为准
        UserTask both = userTask("usertask4", "双来源节点");
        both.addExtensionElement(ccElement("USER", "ONLY_EXT"));
        both.setDocumentation("cc:[{\"ccType\":\"USER\",\"ccValue\":\"ONLY_DOC\"}]");
        process.addFlowElement(both);

        // 非法类型
        UserTask invalid = userTask("usertask5", "非法类型");
        invalid.addExtensionElement(ccElement("BOSS", "LISI"));
        process.addFlowElement(invalid);

        // documentation JSON 损坏
        UserTask broken = userTask("usertask6", "坏 JSON");
        broken.setDocumentation("cc:[{not-json");
        process.addFlowElement(broken);

        // 子流程内节点
        SubProcess sub = new SubProcess();
        sub.setId("sub1");
        sub.setName("子流程");
        UserTask inSub = userTask("subtask1", "子流程内审批");
        inSub.addExtensionElement(ccElement("SUBMITTER", ""));
        sub.addFlowElement(inSub);
        process.addFlowElement(sub);

        model.addProcess(process);
        return model;
    }

    /** 构造一个 UserTask */
    private UserTask userTask(String id, String name) {
        UserTask task = new UserTask();
        task.setId(id);
        task.setName(name);
        return task;
    }

    /** 构造一个 <activiti:ccConfig ccType ccValue> 扩展元素 */
    private ExtensionElement ccElement(String type, String value) {
        ExtensionElement element = new ExtensionElement();
        element.setName("ccConfig");
        element.setNamespace("http://activiti.org/bpmn");
        element.setNamespacePrefix("activiti");
        // 注意：ExtensionAttribute(namespace, name) 两参构造是 (namespace, name)，这里用无参构造显式设值
        ExtensionAttribute typeAttr = new ExtensionAttribute();
        typeAttr.setName("ccType");
        typeAttr.setValue(type);
        element.addAttribute(typeAttr);
        ExtensionAttribute valueAttr = new ExtensionAttribute();
        valueAttr.setName("ccValue");
        valueAttr.setValue(value);
        element.addAttribute(valueAttr);
        return element;
    }

    /**
     * 假 RepositoryService：只应答 getBpmnModel，其余方法返回默认值。
     */
    private static class FakeRepository {

        private BpmnModel model;
        private RuntimeException error;
        private int getBpmnModelCalls;

        RepositoryService proxy() {
            return (RepositoryService) Proxy.newProxyInstance(
                    RepositoryService.class.getClassLoader(),
                    new Class<?>[]{RepositoryService.class},
                    (proxy, method, args) -> {
                        if ("getBpmnModel".equals(method.getName())) {
                            getBpmnModelCalls++;
                            if (error != null) {
                                throw error;
                            }
                            return model;
                        }
                        Class<?> returnType = method.getReturnType();
                        if (returnType == boolean.class) {
                            return false;
                        }
                        if (returnType == int.class) {
                            return 0;
                        }
                        if (returnType == long.class) {
                            return 0L;
                        }
                        return null;
                    });
        }
    }
}