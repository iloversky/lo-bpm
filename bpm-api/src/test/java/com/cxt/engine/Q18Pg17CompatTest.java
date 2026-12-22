package com.cxt.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit4.SpringRunner;

import com.cxt.dao.mapper.ProcInstMapper;
import com.zaxxer.hikari.HikariDataSource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Q-18 PostgreSQL 17 单库回归：
 * 业务表（Flyway PostgreSQL 迁移）与 Flowable 7.2 引擎表统一位于 flowable7 库的 public schema，
 * 验证同库建表、flowable: 流程运行与业务 Mapper 同 schema 查询。
 */
@RunWith(SpringRunner.class)
@SpringBootTest
public class Q18Pg17CompatTest {

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    private static EmbeddedPostgres startPostgres() {
        try {
            EmbeddedPostgres pg = EmbeddedPostgres.builder().setPort(0).start();
            try (Connection connection = DriverManager.getConnection(pg.getJdbcUrl("postgres", "postgres"),
                    "postgres", "postgres");
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE flowable7");
            }
            return pg;
        } catch (Exception e) {
            throw new IllegalStateException("启动嵌入式 PostgreSQL 17 失败", e);
        }
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        // 单库：业务表 + Flowable 表都位于 flowable7 库的 public schema
        String jdbcUrl = POSTGRES.getJdbcUrl("postgres", "flowable7");
        registry.add("spring.datasource.url", () -> jdbcUrl);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration/postgresql");
        registry.add("pagehelper.helper-dialect", () -> "postgresql");
        // PG：使用当前数据库的 public schema，不设置 catalog / 独立 schema
        registry.add("flowable.database-catalog", () -> "");
        registry.add("flowable.database-schema", () -> "");
    }

    @After
    public void closePoolsBeforePostgresShutdown() {
        dataSource.close();
    }

    @AfterClass
    public static void stopPostgres() throws Exception {
        POSTGRES.close();
    }

    @Autowired
    @Qualifier("dataSource")
    private HikariDataSource dataSource;

    @Autowired
    private WorkflowEngine workflowEngine;

    @Autowired
    private ProcInstMapper procInstMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    public void flowableAndBusinessSchemaWorkTogetherOnPostgres17() {
        String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
        assertNotNull(version);
        assertTrue(version.toUpperCase().contains("POSTGRESQL"));

        Integer flowableTables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() "
                        + "AND (table_name LIKE 'act_%' OR table_name LIKE 'flw_%')", Integer.class);
        assertNotNull(flowableTables);
        assertTrue("同库应包含 Flowable 引擎表，实际=" + flowableTables, flowableTables >= 45);
        Integer businessTables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() "
                        + "AND table_name LIKE 'bpm_%'", Integer.class);
        assertNotNull(businessTables);
        assertTrue("同库应包含 bpm_ 业务表，实际=" + businessTables, businessTables >= 10);
        Integer legacyTables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() "
                        + "AND table_name IN ('sa_user', 'act_system', 'model_detail', 'act_hi_ispass', 'act_cu_read_record')",
                Integer.class);
        assertEquals(Integer.valueOf(5), legacyTables);

        String key = "q18_pg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_PG\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q18 PG 流程\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\"/>\n"
                + "    <bpmn:userTask id=\"approve\" name=\"审批\" flowable:assignee=\"pgUser\"/>\n"
                + "    <bpmn:endEvent id=\"end\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo deployed = workflowEngine.deploy("q18-pg", key + ".bpmn20.xml", xml);
        Map<String, Object> vars = new HashMap<String, Object>();
        vars.put("submitUser", "pgTester");
        WorkflowEngine.ProcessInstanceInfo started = workflowEngine.startProcessByKey(key, "PG-BIZ-1", vars);
        String procInstId = started.id();

        List<WorkflowEngine.TaskInfo> tasks = workflowEngine.listActiveTasks(procInstId);
        assertEquals(1, tasks.size());
        assertEquals("approve", tasks.get(0).taskDefinitionKey());
        assertEquals("pgUser", tasks.get(0).assignee());
        workflowEngine.addComment(tasks.get(0).id(), procInstId, "PG 审批意见");
        assertEquals(1, workflowEngine.listProcessInstanceComments(procInstId).size());

        // 业务 Mapper 通过无前缀 ACT_* 在同一 public schema 读取引擎表
        assertEquals(deployed.processDefinitionId(), procInstMapper.findProcessDefIdByKey(key));
        assertEquals("pgTester", procInstMapper.findProcVariables(procInstId, "submitUser"));
        assertEquals(procInstId, procInstMapper.lockProcessByTaskId(tasks.get(0).id()));

        workflowEngine.completeTask(tasks.get(0).id(), null);
        assertTrue(workflowEngine.listActiveTasks(procInstId).isEmpty());
        assertTrue(workflowEngine.getProcessInstance(procInstId).ended());
        workflowEngine.deleteDeployment(deployed.deploymentId(), true);
    }
}