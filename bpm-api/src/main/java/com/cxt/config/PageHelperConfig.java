package com.cxt.config;

import java.util.Properties;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.pagehelper.PageInterceptor;

/**
 * PageHelper 6 核心库手工注册（Spring Boot 3 无官方 PageHelper starter）。
 * <p>MyBatis Spring Boot Starter 会自动收集容器中的 {@link org.apache.ibatis.plugin.Interceptor} Bean，
 * 按 {@code pagehelper.helper-dialect} / {@code pagehelper.reasonable} 配置分页方言与页码合理化。</p>
 */
@Configuration
public class PageHelperConfig {

    @Bean
    public PageInterceptor pageInterceptor(@Value("${pagehelper.helper-dialect:mysql}") String dialect,
                                           @Value("${pagehelper.reasonable:true}") boolean reasonable) {
        PageInterceptor interceptor = new PageInterceptor();
        Properties properties = new Properties();
        properties.setProperty("helperDialect", dialect);
        properties.setProperty("reasonable", String.valueOf(reasonable));
        properties.setProperty("supportMethodsArguments", "false");
        properties.setProperty("params", "count=countSql");
        interceptor.setProperties(properties);
        return interceptor;
    }
}