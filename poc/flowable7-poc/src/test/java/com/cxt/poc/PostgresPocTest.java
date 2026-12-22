package com.cxt.poc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "flowable.database-schema-update=true",
        "flowable.async-executor-activate=false",
        "flowable.history-level=full",
        "flowable.check-process-definitions=false"
})
class PostgresPocTest {

    private static final EmbeddedPostgres POSTGRES = startPostgres();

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

    @Autowired
    private HikariDataSource dataSource;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.builder().setPort(0).start();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start embedded PostgreSQL", e);
        }
    }

    @AfterAll
    void stopPostgres() throws IOException {
        dataSource.close();
        POSTGRES.close();
    }

    @Test
    void createsFlowableSchemaAndRunsProcessOnPostgres() {
        String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
        assertThat(version).containsIgnoringCase("PostgreSQL");

        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public'", Integer.class);
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT UPPER(table_name) FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tableCount).isNotNull().isGreaterThan(40);
        assertThat(tables).contains("ACT_RU_TASK", "ACT_RU_EXECUTION", "ACT_HI_PROCINST",
                "ACT_HI_TASKINST", "ACT_RE_PROCDEF", "ACT_GE_BYTEARRAY");

        repositoryService.createDeployment()
                .name("pg-poc-" + System.nanoTime())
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