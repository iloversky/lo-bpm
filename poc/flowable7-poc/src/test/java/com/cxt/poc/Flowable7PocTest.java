package com.cxt.poc;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.cxt.poc.listener.PocExecutionListener;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.engine.HistoryService;
import org.flowable.engine.ManagementService;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Flowable7PocTest {

    private static final String PROCESS_KEY = "pocLeave";
    private static final String BPMN_RESOURCE = "processes/leave-poc.bpmn20.xml";

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private RepositoryService repositoryService;

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private ManagementService managementService;

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeEach
    void deploy() {
        PocExecutionListener.START_COUNT.set(0);
        repositoryService.createDeployment()
                .name("flowable7-poc-" + System.nanoTime())
                .addClasspathResource(BPMN_RESOURCE)
                .deploy();
    }

    @Test
    void springBoot3AndFlowable72Start() {
        assertThat(processEngine).isNotNull();
        assertThat(ProcessEngine.VERSION).startsWith("7.2.0");
        assertThat(jakarta.servlet.Servlet.class.getName()).startsWith("jakarta.servlet.");
        assertThat(org.springframework.boot.SpringBootVersion.getVersion()).startsWith("3.5.");
    }

    @Test
    void jakartaWebEndpointWorks() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/poc/health", Map.class);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).containsEntry("status", "UP");
        assertThat(response.getBody().toString()).contains("jakarta.servlet.Servlet");
    }

    @Test
    void bpmnModelRoundTripSupportsFlowableNamespace() {
        BpmnXMLConverter converter = new BpmnXMLConverter();
        BpmnModel model = converter.convertToBpmnModel(
                () -> getClass().getClassLoader().getResourceAsStream(BPMN_RESOURCE), false, true);

        assertThat(model.getMainProcess().getId()).isEqualTo(PROCESS_KEY);
        assertThat(model.getMainProcess().getFlowElement("multiApprove")).isNotNull();
        assertThat(model.getMainProcess().getFlowElement("directorTimeout")).isNotNull();

        String xml = new String(converter.convertToXML(model), StandardCharsets.UTF_8);
        assertThat(xml).contains("xmlns:flowable=\"http://flowable.org/bpmn\"");
        assertThat(xml).contains("flowable:assignee");
        assertThat(xml).contains("multiInstanceLoopCharacteristics");
        assertThat(xml).contains("boundaryEvent");
    }

    @Test
    void exclusiveGatewayShortBranchUsesSingleApproval() {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(PROCESS_KEY, baseVariables(1));

        List<Task> tasks = activeTasks(instance.getId());
        assertThat(tasks).hasSize(1);
        assertThat(tasks.get(0).getTaskDefinitionKey()).isEqualTo("leaderApprove");
        assertThat(tasks.get(0).getAssignee()).isEqualTo("zhangsan");
        assertThat(PocExecutionListener.START_COUNT.get()).isGreaterThanOrEqualTo(1);

        taskService.complete(tasks.get(0).getId());
        assertThat(historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instance.getId()).singleResult().getEndTime()).isNotNull();
    }

    @Test
    void longBranchSupportsDelegateCommentParallelAndMultiInstance() {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(PROCESS_KEY, baseVariables(5));

        Task directorTask = singleTask(instance.getId(), "directorApprove");
        assertThat(directorTask.getAssignee()).isEqualTo("lisi");

        taskService.delegateTask(directorTask.getId(), "wangwu");
        Task delegated = taskService.createTaskQuery().taskId(directorTask.getId()).singleResult();
        assertThat(delegated.getAssignee()).isEqualTo("wangwu");
        assertThat(delegated.getOwner()).isEqualTo("lisi");

        taskService.resolveTask(directorTask.getId(), Map.of("directorApproved", true));
        Task resolved = taskService.createTaskQuery().taskId(directorTask.getId()).singleResult();
        assertThat(resolved.getAssignee()).isEqualTo("lisi");

        taskService.addComment(directorTask.getId(), instance.getId(), "同意-测试意见");
        var comments = taskService.getTaskComments(directorTask.getId());
        assertThat(comments).hasSize(1);
        assertThat(comments.get(0).getFullMessage()).isEqualTo("同意-测试意见");

        taskService.complete(directorTask.getId(), Map.of("directorOpinion", "同意"));

        List<Task> parallelTasks = activeTasks(instance.getId());
        assertThat(parallelTasks).hasSize(2);
        assertThat(parallelTasks.stream().map(Task::getTaskDefinitionKey))
                .containsExactlyInAnyOrder("adminTask", "hrTask");

        Task adminTask = parallelTasks.stream()
                .filter(task -> "adminTask".equals(task.getTaskDefinitionKey())).findFirst().orElseThrow();
        Task hrTask = parallelTasks.stream()
                .filter(task -> "hrTask".equals(task.getTaskDefinitionKey())).findFirst().orElseThrow();
        taskService.complete(adminTask.getId());
        assertThat(activeTasks(instance.getId())).hasSize(1);
        taskService.complete(hrTask.getId());

        List<Task> multiTasks = activeTasks(instance.getId());
        assertThat(multiTasks).hasSize(3);
        Set<String> assignees = multiTasks.stream().map(Task::getAssignee).collect(Collectors.toSet());
        assertThat(assignees).containsExactlyInAnyOrder("zhangsan", "lisi", "wangwu");

        List<Task> pending = new ArrayList<>(multiTasks);
        taskService.complete(pending.remove(0).getId());
        taskService.complete(pending.remove(0).getId());
        assertThat(activeTasks(instance.getId())).hasSize(1);
        assertThat(historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instance.getId()).singleResult().getEndTime()).isNull();

        taskService.complete(pending.get(0).getId());
        assertThat(historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instance.getId()).singleResult().getEndTime()).isNotNull();
    }

    @Test
    void boundaryTimerJobEscalatesWhenTriggered() {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(PROCESS_KEY, baseVariables(5));
        assertThat(singleTask(instance.getId(), "directorApprove")).isNotNull();

        var timerJob = managementService.createTimerJobQuery().processInstanceId(instance.getId()).singleResult();
        assertThat(timerJob).isNotNull();

        var executableJob = managementService.moveTimerToExecutableJob(timerJob.getId());
        managementService.executeJob(executableJob.getId());

        List<Task> tasks = activeTasks(instance.getId());
        assertThat(tasks).hasSize(1);
        assertThat(tasks.get(0).getTaskDefinitionKey()).isEqualTo("timeoutTask");
        assertThat(tasks.get(0).getAssignee()).isEqualTo("admin");

        taskService.complete(tasks.get(0).getId());
        assertThat(historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instance.getId()).singleResult().getEndTime()).isNotNull();
    }

    private Map<String, Object> baseVariables(int days) {
        return Map.of(
                "days", days,
                "leader", "zhangsan",
                "director", "lisi",
                "adminUser", "admin",
                "hrUser", "lisi",
                "approvers", List.of("zhangsan", "lisi", "wangwu")
        );
    }

    private List<Task> activeTasks(String processInstanceId) {
        return taskService.createTaskQuery().processInstanceId(processInstanceId).list();
    }

    private Task singleTask(String processInstanceId, String taskDefinitionKey) {
        return taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .taskDefinitionKey(taskDefinitionKey)
                .singleResult();
    }
}