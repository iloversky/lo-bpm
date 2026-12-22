package com.cxt.poc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfEnvironmentVariable(named = "POC_MYSQL_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${POC_MYSQL_URL}",
        "spring.datasource.username=${POC_MYSQL_USER}",
        "spring.datasource.password=${POC_MYSQL_PASSWORD}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "flowable.database-catalog=flowable7_poc",
        "flowable.database-schema-update=true",
        "flowable.async-executor-activate=false",
        "flowable.history-level=full",
        "flowable.check-process-definitions=false"
})
class MySqlPocTest {

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private RepositoryService repositoryService;

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsFlowableSchemaAndRunsProcessOnMySql8() {
        String product = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        assertThat(product).isNotBlank();

        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()", Integer.class);
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT UPPER(table_name) FROM information_schema.tables WHERE table_schema = DATABASE()", String.class);

        assertThat(tableCount).isNotNull().isGreaterThan(40);
        assertThat(tables).contains("ACT_RU_TASK", "ACT_RU_EXECUTION", "ACT_HI_PROCINST",
                "ACT_HI_TASKINST", "ACT_RE_PROCDEF", "ACT_GE_BYTEARRAY");

        repositoryService.createDeployment()
                .name("mysql-poc-" + System.nanoTime())
                .addClasspathResource("processes/leave-poc.bpmn20.xml")
                .deploy();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey("pocLeave", Map.of(
                "days", 1,
                "leader", "zhangsan",
                "director", "lisi",
                "adminUser", "admin",
                "hrUser", "lisi",
                "approvers", List.of("zhangsan", "lisi", "wangwu")
        ));
        Task task = taskService.createTaskQuery().processInstanceId(instance.getId()).singleResult();
        assertThat(task).isNotNull();
        assertThat(task.getTaskDefinitionKey()).isEqualTo("leaderApprove");
        taskService.complete(task.getId());

        Integer activeTaskCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ACT_RU_TASK WHERE PROC_INST_ID_ = ?", Integer.class, instance.getId());
        assertThat(activeTaskCount).isZero();
    }
}