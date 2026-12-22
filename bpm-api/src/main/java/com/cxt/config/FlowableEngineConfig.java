package com.cxt.config;

import javax.sql.DataSource;

import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.ProcessEngineConfigurationConfigurer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import com.zaxxer.hikari.HikariDataSource;

/**
 * Q-17 / 单库收口：Flowable 7.2 引擎表与 BPM 自定义表（含系统设置、业务扩展表）
 * 统一使用单一数据库 {@code flowable7}，不再使用第二数据源。
 *
 * <p>排除 Flowable 自动配置的 ProcessEngine 构建，改为这里显式装配：
 * 业务 Mapper 与 Flowable 引擎共享同一个 DataSource 与 PlatformTransactionManager。</p>
 */
@Configuration
public class FlowableEngineConfig {

    private static DataSource buildHikari(String url, String driverClassName, String username, String password) {
        DataSourceProperties properties = new DataSourceProperties();
        properties.setUrl(url);
        properties.setDriverClassName(driverClassName);
        properties.setUsername(username);
        properties.setPassword(password);
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    /** 单一数据源：业务表与 Flowable 引擎表统一位于 flowable7 库。 */
    @Bean
    @Primary
    public HikariDataSource dataSource(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.driver-class-name}") String driverClassName,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        return (HikariDataSource) buildHikari(url, driverClassName, username, password);
    }

    /** 单一事务管理器：MyBatis 业务事务与 Flowable 引擎事务共用。 */
    @Bean
    @Primary
    public PlatformTransactionManager transactionManager(@Qualifier("dataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    /**
     * 构建 Flowable 7.2 ProcessEngine。
     * 保留 MySQL/PG 自动建表/升级（database-schema-update），并应用所有 ProcessEngineConfigurationConfigurer
     * （含知会事件监听器注册器）。
     */
    @Bean
    public SpringProcessEngineConfiguration springProcessEngineConfiguration(
            @Qualifier("dataSource") DataSource dataSource,
            @Qualifier("transactionManager") PlatformTransactionManager transactionManager,
            ObjectProvider<ProcessEngineConfigurationConfigurer> configurers,
            @Value("${flowable.database-schema-update:true}") String schemaUpdate,
            @Value("${flowable.async-executor-activate:false}") boolean asyncExecutorActivate,
            @Value("${flowable.history-level:full}") String historyLevel,
            @Value("${flowable.database-catalog:flowable7}") String databaseCatalog,
            @Value("${flowable.database-schema:}") String databaseSchema) {
        SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
        configuration.setDataSource(dataSource);
        configuration.setTransactionManager(transactionManager);
        configuration.setDatabaseSchemaUpdate(schemaUpdate);
        configuration.setAsyncExecutorActivate(asyncExecutorActivate);
        configuration.setHistory(historyLevel);
        if (databaseCatalog != null && !databaseCatalog.trim().isEmpty()) {
            configuration.setDatabaseCatalog(databaseCatalog.trim());
        }
        if (databaseSchema != null && !databaseSchema.trim().isEmpty()) {
            configuration.setDatabaseSchema(databaseSchema.trim());
        }
        // 旧设计器已退场，启动时不扫描部署目录自动部署
        configuration.setDeploymentResources(new org.springframework.core.io.Resource[0]);
        configurers.orderedStream().forEach(configurer -> configurer.configure(configuration));
        return configuration;
    }

    @Bean
    public ProcessEngine processEngine(SpringProcessEngineConfiguration springProcessEngineConfiguration) {
        return springProcessEngineConfiguration.buildProcessEngine();
    }
}