package com.cxt.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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

import com.cxt.dao.mapper.ProcInstMapper;

/**
 * Q-17 Flowable 7.2 集成兼容性验证：
 * flowable: 命名空间部署、运行时任务生命周期、多实例、评论/历史、任意节点跳转、
 * 管理员终止，以及业务 MyBatis 同库查询 ACT_*。
 */
@RunWith(SpringRunner.class)
@SpringBootTest
public class Q17FlowableCompatTest {

    @Autowired
    private WorkflowEngine workflowEngine;

    @Autowired
    private ProcInstMapper procInstMapper;

    private String deploymentId;
    private String simpleDeploymentId;

    @After
    public void cleanup() {
        if (deploymentId != null) {
            try {
                workflowEngine.deleteDeployment(deploymentId, true);
            } catch (Exception ignored) {
                // 清理失败不影响断言结果
            }
        }
        if (simpleDeploymentId != null) {
            try {
                workflowEngine.deleteDeployment(simpleDeploymentId, true);
            } catch (Exception ignored) {
                // 清理失败不影响断言结果
            }
        }
    }

    @Test
    public void flowableNamespaceLifecycleMultiInstanceJumpAndMapperCompatibility() {
        String key = "q17_compat_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q17\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q17 兼容性流程\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\" name=\"开始\"/>\n"
                + "    <bpmn:userTask id=\"approve1\" name=\"初审\" flowable:candidateUsers=\"eve\" flowable:candidateGroups=\"managers\">\n"
                + "      <bpmn:extensionElements>\n"
                + "        <flowable:ccConfig ccType=\"USER\" ccValue=\"charlie\"/>\n"
                + "      </bpmn:extensionElements>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:userTask id=\"countersign\" name=\"多人会签\" flowable:assignee=\"${approver}\">\n"
                + "      <bpmn:multiInstanceLoopCharacteristics isSequential=\"false\" flowable:collection=\"${approvers}\" flowable:elementVariable=\"approver\"/>\n"
                + "    </bpmn:userTask>\n"
                + "    <bpmn:endEvent id=\"end\" name=\"结束\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve1\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve1\" targetRef=\"countersign\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f3\" sourceRef=\"countersign\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";

        WorkflowEngine.DeploymentInfo deployed = workflowEngine.deploy("q17-compat", key + ".bpmn20.xml", xml);
        deploymentId = deployed.deploymentId();
        assertNotNull(deploymentId);
        assertEquals(key, deployed.processDefinitionKey());
        assertEquals(1, deployed.version());

        Map<String, Object> vars = new HashMap<String, Object>();
        vars.put("approvers", Arrays.asList("alice", "bob"));
        vars.put("submitUser", "tester");
        WorkflowEngine.ProcessInstanceInfo started = workflowEngine.startProcessByKey(key, "BIZ-Q17-1", vars);
        String procInstId = started.id();
        assertTrue(workflowEngine.isProcessInstanceActive(procInstId));

        // 候选组/候选人
        List<WorkflowEngine.TaskInfo> firstTasks = workflowEngine.listActiveTasks(procInstId);
        assertEquals(1, firstTasks.size());
        WorkflowEngine.TaskInfo first = firstTasks.get(0);
        assertEquals("approve1", first.taskDefinitionKey());
        assertEquals(Arrays.asList("eve"), first.candidateUsers());
        assertEquals(Arrays.asList("managers"), first.candidateGroups());
        assertNull(first.assignee());

        // 认领 -> 委派 -> 办理（退回委派人）
        workflowEngine.claimTask(first.id(), "eve");
        assertEquals("eve", workflowEngine.getTask(first.id()).assignee());
        workflowEngine.delegateTask(first.id(), "dave");
        WorkflowEngine.TaskInfo delegated = workflowEngine.getTask(first.id());
        assertEquals("dave", delegated.assignee());
        workflowEngine.resolveTask(first.id(), null);
        assertEquals("eve", workflowEngine.getTask(first.id()).assignee());

        // 评论与变量
        workflowEngine.addComment(first.id(), procInstId, "初审同意");
        List<WorkflowEngine.CommentInfo> comments = workflowEngine.listProcessInstanceComments(procInstId);
        assertEquals(1, comments.size());
        assertEquals("初审同意", comments.get(0).message());

        // 完成首个任务后进入 2 路并行多实例
        workflowEngine.completeTask(first.id(), null);
        List<WorkflowEngine.TaskInfo> multiTasks = workflowEngine.listActiveTasks(procInstId);
        assertEquals(2, multiTasks.size());
        for (WorkflowEngine.TaskInfo task : multiTasks) {
            assertEquals("countersign", task.taskDefinitionKey());
            assertTrue(Arrays.asList("alice", "bob").contains(task.assignee()));
        }
        assertEquals(2, workflowEngine.listActiveTasks(procInstId).size());
        assertEquals(3, workflowEngine.listHistoricTaskInstances(procInstId).size());

        // 业务 Mapper 同库查询 ACT_*
        assertEquals(deployed.processDefinitionId(), procInstMapper.findProcessDefIdByKey(key));
        assertEquals("tester", procInstMapper.findProcVariables(procInstId, "submitUser"));
        assertEquals(procInstId, procInstMapper.lockProcessByTaskId(multiTasks.get(0).id()));
        assertEquals(procInstId, procInstMapper.lockProcessInstance(procInstId));

        // 管理员终止实例
        WorkflowEngine.ProcessInstanceInfo terminated =
                workflowEngine.terminateProcessInstance(procInstId, "Q17 集成测试终止");
        assertNotNull(terminated);
        assertTrue(terminated.ended());
        assertEquals("Q17 集成测试终止", terminated.deleteReason());
        assertFalse(workflowEngine.isProcessInstanceActive(procInstId));
        assertTrue(workflowEngine.listActiveTasks(procInstId).isEmpty());

        // 任意节点跳转（单实例流程 B -> A）
        verifyChangeActivityState();
    }

    private void verifyChangeActivityState() {
        String key = "q17_jump_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Jump\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q17 跳转流程\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\"/>\n"
                + "    <bpmn:userTask id=\"taskA\" name=\"节点A\" flowable:assignee=\"userA\"/>\n"
                + "    <bpmn:userTask id=\"taskB\" name=\"节点B\" flowable:assignee=\"userB\"/>\n"
                + "    <bpmn:endEvent id=\"end\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"taskA\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"taskA\" targetRef=\"taskB\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f3\" sourceRef=\"taskB\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo deployed = workflowEngine.deploy("q17-jump", key + ".bpmn20.xml", xml);
        simpleDeploymentId = deployed.deploymentId();
        WorkflowEngine.ProcessInstanceInfo started = workflowEngine.startProcessByKey(key, null, null);
        String procInstId = started.id();
        WorkflowEngine.TaskInfo taskA = workflowEngine.listActiveTasks(procInstId).get(0);
        assertEquals("taskA", taskA.taskDefinitionKey());
        workflowEngine.completeTask(taskA.id(), null);
        WorkflowEngine.TaskInfo taskB = workflowEngine.listActiveTasks(procInstId).get(0);
        assertEquals("taskB", taskB.taskDefinitionKey());

        Map<String, Object> jumpVars = new HashMap<String, Object>();
        jumpVars.put("jumpReason", "测试跳转");
        workflowEngine.changeActivityState(procInstId, "taskB", "taskA", jumpVars);
        List<WorkflowEngine.TaskInfo> afterJump = workflowEngine.listActiveTasks(procInstId);
        assertEquals(1, afterJump.size());
        assertEquals("taskA", afterJump.get(0).taskDefinitionKey());
        assertEquals("userA", afterJump.get(0).assignee());
        assertEquals("测试跳转", workflowEngine.getProcessVariable(procInstId, "jumpReason"));
        List<WorkflowEngine.HistoricActivityInfo> activities = workflowEngine.listHistoricActivities(procInstId);
        assertTrue(activities.size() >= 3);
        assertNotNull(workflowEngine.getProcessInstance(procInstId));
        workflowEngine.terminateProcessInstance(procInstId, "jump test done");
    }
}