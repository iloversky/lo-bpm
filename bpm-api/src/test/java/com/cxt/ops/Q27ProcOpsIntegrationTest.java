package com.cxt.ops;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import com.cxt.api.ops.BpmProcOpsService;
import com.cxt.engine.WorkflowEngine;
import com.cxt.engine.WorkflowEngine.TaskInfo;
import com.cxt.entity.BpmProcOpsAudit;

/**
 * Q-27~Q-30 管理员流程运维完整集成测试（真实 MySQL + Flowable 7.2 + 审计表）。
 */
@RunWith(SpringRunner.class)
@SpringBootTest
public class Q27ProcOpsIntegrationTest {

    @Autowired
    private BpmProcOpsService procOpsService;

    @Autowired
    private WorkflowEngine workflowEngine;

    private String deploymentId;

    @After
    public void cleanup() {
        if (deploymentId != null) {
            try {
                workflowEngine.deleteDeployment(deploymentId, true);
            } catch (Exception ignored) {
                // ignore
            }
        }
    }

    @Test
    public void adminOpsLifecycleWithAudit() {
        String key = "q27_ops_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q27\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q27 流程运维\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\" name=\"开始\"/>\n"
                + "    <bpmn:userTask id=\"review\" name=\"初审\"/>\n"
                + "    <bpmn:userTask id=\"approve\" name=\"终审\"/>\n"
                + "    <bpmn:endEvent id=\"end\" name=\"结束\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"review\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"review\" targetRef=\"approve\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f3\" sourceRef=\"approve\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo deployed = workflowEngine.deploy("q27-ops", key + ".bpmn20.xml", xml);
        deploymentId = deployed.deploymentId();

        // 节点列表
        Map<String, Object> def = procOpsService.listUserTasks(key);
        @SuppressWarnings("unchecked")
        List<WorkflowEngine.UserTaskDefinition> nodes = (List<WorkflowEngine.UserTaskDefinition>) def.get("userTasks");
        assertEquals(2, nodes.size());

        // Q-30 按节点启动：直接启动到终审
        Map<String, Object> started = procOpsService.startAt(key, "approve", "ZHANGSAN", "BIZ-Q27-1",
                "ADMIN", "127.0.0.1", "补录历史流程");
        String procInstId = (String) started.get("procInstId");
        assertNotNull(procInstId);
        assertTrue(workflowEngine.isProcessInstanceActive(procInstId));
        Map<String, Object> active = procOpsService.listActiveTasks(procInstId);
        @SuppressWarnings("unchecked")
        List<TaskInfo> tasks = (List<TaskInfo>) active.get("tasks");
        assertEquals(1, tasks.size());
        assertEquals("approve", tasks.get(0).taskDefinitionKey());
        assertEquals("ZHANGSAN", tasks.get(0).assignee());

        // Q-29 改派到 LISI
        Map<String, Object> reassigned = procOpsService.reassign(procInstId, tasks.get(0).id(), "LISI",
                "ADMIN", "127.0.0.1", "原办理人休假");
        assertEquals("LISI", reassigned.get("assignee"));
        TaskInfo afterReassign = workflowEngine.getTask(tasks.get(0).id());
        assertEquals("LISI", afterReassign.assignee());

        // Q-29 目标办理人无效：400 语义并写 FAIL 审计
        try {
            procOpsService.reassign(procInstId, tasks.get(0).id(), "NO_SUCH_USER",
                    "ADMIN", "127.0.0.1", "无效目标");
            fail("应当拒绝无效办理人");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不存在或已停用"));
        }
        assertEquals("LISI", workflowEngine.getTask(tasks.get(0).id()).assignee());

        // Q-30 节点跳转：终审 -> 初审，并指定 WANGWU
        Map<String, Object> jumped = procOpsService.jump(procInstId, "review", "WANGWU",
                "ADMIN", "127.0.0.1", "退回初审补材料");
        assertEquals("review", jumped.get("targetActivityId"));
        assertEquals(1, workflowEngine.listActiveTasks(procInstId).size());
        TaskInfo reviewTask = workflowEngine.listActiveTasks(procInstId).get(0);
        assertEquals("review", reviewTask.taskDefinitionKey());
        assertEquals("WANGWU", reviewTask.assignee());

        // 缺少原因必须拒绝
        try {
            procOpsService.jump(procInstId, "approve", "ZHANGSAN", "ADMIN", "127.0.0.1", "  ");
            fail("缺少原因应拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("原因"));
        }

        // 跳转到不存在/非用户任务节点必须拒绝且保持原状态
        try {
            procOpsService.jump(procInstId, "end", "ZHANGSAN", "ADMIN", "127.0.0.1", "非法目标");
            fail("非用户任务节点应拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("用户任务节点"));
        }
        assertEquals(1, workflowEngine.listActiveTasks(procInstId).size());

        // Q-28 终止实例
        Map<String, Object> terminated = procOpsService.terminate(procInstId, "ADMIN", "127.0.0.1", "重复发起");
        assertEquals(Boolean.TRUE, terminated.get("ended"));
        assertFalse(workflowEngine.isProcessInstanceActive(procInstId));
        try {
            procOpsService.terminate(procInstId, "ADMIN", "127.0.0.1", "重复终止");
            fail("已结束实例再次终止应拒绝");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("已结束"));
        }

        // 审计查询：成功与失败均留痕
        List<BpmProcOpsAudit> audits = procOpsService.listAudit(procInstId, null, 50);
        assertTrue(audits.size() >= 7);
        boolean hasStart = false;
        boolean hasReassignFail = false;
        boolean hasJump = false;
        boolean hasTerminate = false;
        for (BpmProcOpsAudit audit : audits) {
            assertEquals("ADMIN", audit.getOperator());
            assertEquals(procInstId, audit.getProcInstId());
            if ("START_AT".equals(audit.getAction()) && "SUCCESS".equals(audit.getResult())) {
                hasStart = true;
            }
            if ("REASSIGN".equals(audit.getAction()) && "FAIL".equals(audit.getResult())) {
                hasReassignFail = true;
            }
            if ("JUMP".equals(audit.getAction()) && "SUCCESS".equals(audit.getResult())) {
                hasJump = true;
            }
            if ("TERMINATE".equals(audit.getAction()) && "SUCCESS".equals(audit.getResult())) {
                hasTerminate = true;
            }
        }
        assertTrue(hasStart && hasReassignFail && hasJump && hasTerminate);
    }
}