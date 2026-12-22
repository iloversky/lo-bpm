package com.cxt.api.definition;

import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.controller.BpmDefinitionGovernanceController;
import com.cxt.api.mapper.BpmDefinitionGovernanceMapper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B-06 流程定义治理服务与接口测试。
 */
public class BpmDefinitionGovernanceTest {
    private InMemoryMetaMapper mapper;
    private FakeEngine engine;
    private BpmDefinitionGovernanceService service;
    private BpmDefinitionGovernanceController controller;

    @Before
    public void setUp() {
        mapper = new InMemoryMetaMapper();
        engine = new FakeEngine();
        service = new BpmDefinitionGovernanceService(mapper, engine);
        controller = new BpmDefinitionGovernanceController(service);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    private Map<String, Object> req(String key, String xml) {
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("processKey", key);
        r.put("name", key + "-流程");
        r.put("bpmnXml", xml);
        r.put("changeLog", "init");
        return r;
    }

    private void tenant(String code) {
        BpmAuthPrincipal p = new BpmAuthPrincipal();
        p.setSystemCode(code);
        BpmTenantContext.set(p);
    }

    @Test
    public void deployOwnsSystemAndSupersedesPreviousVersion() {
        Map<String, Object> v1 = service.deploy("S1", req("leave", "<def/>"), "ADMIN");
        Assert.assertEquals("ACTIVE", v1.get("status"));
        Assert.assertEquals("S1", v1.get("system_code"));
        Assert.assertEquals(64, String.valueOf(v1.get("bpmn_xml_hash")).length());
        String def1 = String.valueOf(v1.get("definition_id"));

        Map<String, Object> v2 = service.deploy("S1", req("leave", "<def2/>"), "ADMIN");
        String def2 = String.valueOf(v2.get("definition_id"));
        Assert.assertEquals(2, v2.get("version"));
        Assert.assertEquals("SUPERSEDED", service.get("S1", def1).get("status"));
        Assert.assertEquals("ACTIVE", service.get("S1", def2).get("status"));
        Assert.assertTrue(engine.offline.contains(def1));

        Assert.assertEquals(2, service.list("S1", "leave", null, 100).size());
        Assert.assertEquals(0, service.list("S2", null, null, 100).size());
        try {
            service.get("S2", def1);
            Assert.fail("跨租户读取应拒绝");
        } catch (SecurityException e) {
            Assert.assertTrue(e.getMessage().contains("无权"));
        }
        try {
            service.deploy("S1", req("bad", ""), "ADMIN");
            Assert.fail("空 BPMN 应拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("bpmnXml"));
        }
    }

    @Test
    public void offlineAndDeleteRequireNoRunningInstances() {
        String defId = String.valueOf(service.deploy("S1", req("leave", "<def/>"), "ADMIN").get("definition_id"));
        Assert.assertEquals("OFFLINE", service.offline("S1", defId).get("status"));
        Assert.assertTrue(engine.offline.contains(defId));

        engine.running.put(defId, 2L);
        Assert.assertEquals(2L, service.countRunningInstances("S1", defId));
        try {
            service.delete("S1", defId);
            Assert.fail("存在运行实例时删除应拒绝");
        } catch (BpmDefinitionGovernanceService.RunningInstancesException e) {
            Assert.assertEquals(2L, e.count);
            Assert.assertTrue(e.getMessage().contains("禁止删除"));
        }
        Assert.assertFalse(engine.deleted.contains(defId));
        Assert.assertEquals("OFFLINE", service.get("S1", defId).get("status"));

        engine.running.put(defId, 0L);
        Assert.assertEquals("DELETED", service.delete("S1", defId).get("status"));
        Assert.assertTrue(engine.deleted.contains(defId));
        try {
            service.offline("S1", defId);
            Assert.fail("已删除定义下线应拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("已删除"));
        }
    }

    @Test
    public void migrationPolicyAndSupportedElements() {
        Map<String, Object> policy = service.migrationPolicy();
        Assert.assertEquals(Boolean.FALSE, policy.get("supported"));
        Assert.assertEquals("NO_MIGRATION", policy.get("strategy"));
        Map<String, Object> elements = service.supportedElements();
        Assert.assertTrue(((List<?>) elements.get("required")).contains("userTask"));
        Assert.assertTrue(((List<?>) elements.get("required")).contains("parallelGateway"));
        Assert.assertTrue(((List<?>) elements.get("unsupported")).toString().contains("callActivity"));
    }

    @Test
    public void controllerEnforcesTenantAndMapsErrors() {
        Assert.assertEquals(401, controller.list(null, null, 100).getStatusCodeValue());
        tenant("S1");
        ResponseEntity<Result<?>> deployed = controller.deploy(req("leave", "<def/>"));
        Assert.assertEquals(200, deployed.getStatusCodeValue());
        Map<?, ?> body = (Map<?, ?>) deployed.getBody().getData();
        String defId = String.valueOf(body.get("definition_id"));

        Assert.assertEquals(200, controller.supportedElements().getStatusCodeValue());
        Assert.assertEquals(200, controller.migrationPolicy().getStatusCodeValue());
        Assert.assertEquals(200, controller.list("leave", "ACTIVE", 100).getStatusCodeValue());

        engine.running.put(defId, 1L);
        Assert.assertEquals(409, controller.delete(defId).getStatusCodeValue());
        engine.running.put(defId, 0L);

        tenant("S2");
        Assert.assertEquals(403, controller.get(defId).getStatusCodeValue());
        Assert.assertEquals(403, controller.offline(defId).getStatusCodeValue());
        Assert.assertEquals(403, controller.delete(defId).getStatusCodeValue());
    }

    public static class InMemoryMetaMapper implements BpmDefinitionGovernanceMapper {
        final Map<String, Map<String, Object>> data = new LinkedHashMap<String, Map<String, Object>>();

        public int insertMeta(Map<String, Object> meta) {
            data.put(String.valueOf(meta.get("definition_id")), new LinkedHashMap<String, Object>(meta));
            return 1;
        }

        public Map<String, Object> selectByDefinitionId(String definitionId) {
            Map<String, Object> m = data.get(definitionId);
            return m == null ? null : new LinkedHashMap<String, Object>(m);
        }

        public List<Map<String, Object>> selectMetaList(String systemCode, String processKey, String status, int limit) {
            List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
            for (Map<String, Object> m : data.values()) {
                if (systemCode != null && !systemCode.equals(m.get("system_code"))) {
                    continue;
                }
                if (processKey != null && !processKey.equals(m.get("process_key"))) {
                    continue;
                }
                if (status != null && !status.equals(m.get("status"))) {
                    continue;
                }
                if (out.size() < limit) {
                    out.add(new LinkedHashMap<String, Object>(m));
                }
            }
            return out;
        }

        public int updateStatus(String definitionId, String status, Date now) {
            Map<String, Object> m = data.get(definitionId);
            if (m == null) {
                return 0;
            }
            m.put("status", status);
            m.put("updated_at", now);
            return 1;
        }
    }

    public static class FakeEngine implements BpmDefinitionEngine {
        final Map<String, Integer> versions = new HashMap<String, Integer>();
        final List<String> offline = new ArrayList<String>();
        final List<String> deleted = new ArrayList<String>();
        final Map<String, Long> running = new HashMap<String, Long>();

        public Map<String, Object> deploy(String systemCode, String processKey, String processName, String bpmnXml) {
            int v = versions.containsKey(processKey) ? versions.get(processKey) + 1 : 1;
            versions.put(processKey, v);
            String defId = "DEF-" + processKey + "-v" + v;
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("definitionId", defId);
            out.put("deploymentId", "DEP-" + defId);
            out.put("version", v);
            return out;
        }

        public void offline(String definitionId) {
            offline.add(definitionId);
        }

        public void delete(String definitionId) {
            deleted.add(definitionId);
        }

        public long countRunningInstances(String definitionId) {
            Long n = running.get(definitionId);
            return n == null ? 0L : n;
        }
    }
}
