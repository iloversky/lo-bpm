package com.cxt.ops;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import com.cxt.engine.WorkflowEngine;
import com.cxt.engine.WorkflowEngine.ProcessDefinitionInfo;
import com.cxt.engine.WorkflowEngine.ProcessInstanceInfo;
import com.cxt.engine.WorkflowEngine.TaskInfo;
import com.cxt.engine.WorkflowEngine.UserTaskDefinition;

/**
 * Q-30 POC：Flowable 7.2 任意节点启动/跳转语义验证（开始节点之后、排他网关、并行分支、多实例会签）。
 */
@RunWith(SpringRunner.class)
@SpringBootTest
public class Q30ProcOpsPocTest {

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
    public void pocArbitraryStartAndJumpSemantics() {
        String key = "q30_poc_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q30\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q30 POC\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\" name=\"开始\">\n"
                + "      <bpmn:outgoing>s1</bpmn:outgoing>\n"
                + "    </bpmn:startEvent>\n"
                + "    <bpmn:userTask id=\"taskA\" name=\"节点A\">\n"
                + "      <bpmn:incoming>s1</bpmn:incoming>\n"
                + "      <bpmn:outgoing>s2</bpmn:outgoing>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:userTask id=\"taskB\" name=\"节点B\">\n"
                + "      <bpmn:incoming>s2</bpmn:incoming>\n"
                + "      <bpmn:outgoing>s3</bpmn:outgoing>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:exclusiveGateway id=\"gw\" name=\"路由\">\n"
                + "      <bpmn:incoming>s3</bpmn:incoming>\n"
                + "      <bpmn:outgoing>s4</bpmn:outgoing>\n"
                + "      <bpmn:outgoing>s5</bpmn:outgoing>\n"
                + "    </bpmn:exclusiveGateway>\n"
                + "    <bpmn:userTask id=\"taskC\" name=\"节点C\">\n"
                + "      <bpmn:incoming>s4</bpmn:incoming>\n"
                + "      <bpmn:outgoing>s6</bpmn:outgoing>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:userTask id=\"taskD\" name=\"节点D\">\n"
                + "      <bpmn:incoming>s5</bpmn:incoming>\n"
                + "      <bpmn:outgoing>s7</bpmn:outgoing>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:endEvent id=\"end\" name=\"结束\">\n"
                + "      <bpmn:incoming>s6</bpmn:incoming>\n"
                + "      <bpmn:incoming>s7</bpmn:incoming>\n"
                + "    </bpmn:endEvent>\n"
                + "    <bpmn:sequenceFlow id=\"s1\" sourceRef=\"start\" targetRef=\"taskA\"/>\n"
                + "    <bpmn:sequenceFlow id=\"s2\" sourceRef=\"taskA\" targetRef=\"taskB\"/>\n"
                + "    <bpmn:sequenceFlow id=\"s3\" sourceRef=\"taskB\" targetRef=\"gw\"/>\n"
                + "    <bpmn:sequenceFlow id=\"s4\" sourceRef=\"gw\" targetRef=\"taskC\">\n"
                + "      <bpmn:conditionExpression xsi:type=\"bpmn:tFormalExpression\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">${route == 'C'}</bpmn:conditionExpression>\n"
                + "    </bpmn:sequenceFlow>\n"
                + "    <bpmn:sequenceFlow id=\"s5\" sourceRef=\"gw\" targetRef=\"taskD\">\n"
                + "      <bpmn:conditionExpression xsi:type=\"bpmn:tFormalExpression\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">${route == 'D'}</bpmn:conditionExpression>\n"
                + "    </bpmn:sequenceFlow>\n"
                + "    <bpmn:sequenceFlow id=\"s6\" sourceRef=\"taskC\" targetRef=\"end\"/>\n"
                + "    <bpmn:sequenceFlow id=\"s7\" sourceRef=\"taskD\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";

        WorkflowEngine.DeploymentInfo deployed = workflowEngine.deploy("q30-poc", key + ".bpmn20.xml", xml);
        deploymentId = deployed.deploymentId();
        ProcessDefinitionInfo def = workflowEngine.getLatestProcessDefinitionByKey(key);
        assertNotNull(def);
        List<UserTaskDefinition> nodes = workflowEngine.listUserTaskDefinitions(def.id());
        assertEquals(4, nodes.size());
        assertFalse(nodes.get(0).multiInstance());

        // 1) 从中间用户任务节点启动
        ProcessInstanceInfo startedAtB = workflowEngine.startProcessAtActivity(def.id(), "taskB", "BIZ-B", null);
        List<TaskInfo> bTasks = workflowEngine.listActiveTasks(startedAtB.id());
        assertEquals(1, bTasks.size());
        assertEquals("taskB", bTasks.get(0).taskDefinitionKey());

        // 2) 跳转到排他网关之后的节点（不经过网关条件求值）
        workflowEngine.moveActiveActivitiesTo(startedAtB.id(), "taskC", null);
        List<TaskInfo> cTasks = workflowEngine.listActiveTasks(startedAtB.id());
        assertEquals(1, cTasks.size());
        assertEquals("taskC", cTasks.get(0).taskDefinitionKey());

        // 3) 从开始节点之后任意节点正常推进（经排他网关条件路由）
        ProcessInstanceInfo normal = workflowEngine.startProcessByKey(key, "BIZ-N", routeVar("D"));
        assertEquals("taskA", workflowEngine.listActiveTasks(normal.id()).get(0).taskDefinitionKey());
        workflowEngine.moveActiveActivitiesTo(normal.id(), "taskB", null);
        Map<String, Object> routeD = routeVar("D");
        workflowEngine.completeTask(workflowEngine.listActiveTasks(normal.id()).get(0).id(), routeD);
        assertEquals("taskD", workflowEngine.listActiveTasks(normal.id()).get(0).taskDefinitionKey());

        // 4) 并行分支测试
        String pKey = "q30_parallel_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String pXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q30P\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + pKey + "\" name=\"Q30 Parallel\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\"/>\n"
                + "    <bpmn:parallelGateway id=\"fork\"/>\n"
                + "    <bpmn:userTask id=\"p1\" name=\"并行1\"/>\n"
                + "    <bpmn:userTask id=\"p2\" name=\"并行2\"/>\n"
                + "    <bpmn:parallelGateway id=\"join\"/>\n"
                + "    <bpmn:userTask id=\"afterJoin\" name=\"汇聚后\"/>\n"
                + "    <bpmn:endEvent id=\"end\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"fork\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"fork\" targetRef=\"p1\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f3\" sourceRef=\"fork\" targetRef=\"p2\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f4\" sourceRef=\"p1\" targetRef=\"join\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f5\" sourceRef=\"p2\" targetRef=\"join\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f6\" sourceRef=\"join\" targetRef=\"afterJoin\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f7\" sourceRef=\"afterJoin\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo pDeployed = workflowEngine.deploy("q30-poc-parallel", pKey + ".bpmn20.xml", pXml);
        ProcessDefinitionInfo pDef = workflowEngine.getLatestProcessDefinitionByKey(pKey);
        ProcessInstanceInfo pStart = workflowEngine.startProcessByKey(pKey, "BIZ-P", null);
        System.out.println("Q30-POC parallel activeIds=" + workflowEngine.getActiveActivityIds(pStart.id()));
        assertEquals(2, workflowEngine.listActiveTasks(pStart.id()).size());
        // 从并行分支节点启动：冻结语义为明确拒绝，且清理已启动实例
        boolean branchRejected = false;
        try {
            workflowEngine.startProcessAtActivity(pDef.id(), "p1", "BIZ-P1", null);
        } catch (IllegalStateException e) {
            branchRejected = e.getMessage().contains("并行分支");
        }
        assertTrue(branchRejected);
        // 从并行汇聚后的节点启动：收敛并行令牌到单个目标节点
        ProcessInstanceInfo pAtAfter = workflowEngine.startProcessAtActivity(pDef.id(), "afterJoin", "BIZ-PJ", null);
        List<TaskInfo> pAfterTasks = workflowEngine.listActiveTasks(pAtAfter.id());
        assertEquals(1, pAfterTasks.size());
        assertEquals("afterJoin", pAfterTasks.get(0).taskDefinitionKey());
        // 运行中并行实例整体跳转到汇聚后节点：多令牌折叠为单任务
        workflowEngine.moveActiveActivitiesTo(pStart.id(), "afterJoin", null);
        System.out.println("Q30-POC parallel collapsed activeTasks=" + workflowEngine.listActiveTasks(pStart.id()).size()
                + " activeIds=" + workflowEngine.getActiveActivityIds(pStart.id()));
        assertEquals(1, workflowEngine.listActiveTasks(pStart.id()).size());
        assertEquals("afterJoin", workflowEngine.listActiveTasks(pStart.id()).get(0).taskDefinitionKey());
        workflowEngine.deleteDeployment(pDeployed.deploymentId(), true);

        // 5) 多实例会签测试
        String mKey = "q30_mi_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String mXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q30M\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + mKey + "\" name=\"Q30 MI\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\"/>\n"
                + "    <bpmn:userTask id=\"taskA\" name=\"提交\"/>\n"
                + "    <bpmn:userTask id=\"countersign\" name=\"会签\" flowable:assignee=\"${approver}\">\n"
                + "      <bpmn:multiInstanceLoopCharacteristics isSequential=\"false\" flowable:collection=\"${approvers}\" flowable:elementVariable=\"approver\"/>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:userTask id=\"miAfter\" name=\"会签后\"/>\n"
                + "    <bpmn:endEvent id=\"end\"/>\n"
                + "    <bpmn:sequenceFlow id=\"m1\" sourceRef=\"start\" targetRef=\"taskA\"/>\n"
                + "    <bpmn:sequenceFlow id=\"m2\" sourceRef=\"taskA\" targetRef=\"countersign\"/>\n"
                + "    <bpmn:sequenceFlow id=\"m3\" sourceRef=\"countersign\" targetRef=\"miAfter\"/>\n"
                + "    <bpmn:sequenceFlow id=\"m4\" sourceRef=\"miAfter\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo mDeployed = workflowEngine.deploy("q30-poc-mi", mKey + ".bpmn20.xml", mXml);
        ProcessDefinitionInfo mDef = workflowEngine.getLatestProcessDefinitionByKey(mKey);
        boolean miFound = false;
        for (UserTaskDefinition node : workflowEngine.listUserTaskDefinitions(mDef.id())) {
            if ("countersign".equals(node.id())) {
                miFound = true;
                assertTrue(node.multiInstance());
            }
        }
        assertTrue(miFound);
        Map<String, Object> miVars = new HashMap<String, Object>();
        miVars.put("approvers", Arrays.asList("ZHANGSAN", "LISI"));
        ProcessInstanceInfo mStart = workflowEngine.startProcessByKey(mKey, "BIZ-MI", miVars);
        assertEquals(1, workflowEngine.listActiveTasks(mStart.id()).size());
        workflowEngine.moveActiveActivitiesTo(mStart.id(), "countersign", null);
        List<TaskInfo> miTasks = workflowEngine.listActiveTasks(mStart.id());
        System.out.println("Q30-POC mi tasks=" + miTasks.size() + " activeIds=" + workflowEngine.getActiveActivityIds(mStart.id()));
        assertEquals(2, miTasks.size());
        // 从多实例会签节点（2 个活动任务）跳转到普通节点
        workflowEngine.moveActiveActivitiesTo(mStart.id(), "miAfter", null);
        List<TaskInfo> afterMi = workflowEngine.listActiveTasks(mStart.id());
        System.out.println("Q30-POC mi jump after tasks=" + afterMi.size() + " activeIds=" + workflowEngine.getActiveActivityIds(mStart.id()));
        assertEquals(1, afterMi.size());
        assertEquals("miAfter", afterMi.get(0).taskDefinitionKey());
        workflowEngine.deleteDeployment(mDeployed.deploymentId(), true);
    }

    private static Map<String, Object> routeVar(String route) {
        Map<String, Object> vars = new HashMap<String, Object>();
        vars.put("route", route);
        return vars;
    }
}