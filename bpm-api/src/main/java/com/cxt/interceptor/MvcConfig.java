package com.cxt.interceptor;

import com.cxt.api.auth.BpmAuthInterceptor;
import com.cxt.security.CsrfInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.Resource;
import java.util.Arrays;

/**
 * Created by 1 on 2019/10/25.
 */
@Component
public class MvcConfig implements WebMvcConfigurer {
    @Resource
    private SessionInterceptor sessionInterceptor;

    @Resource
    private BpmAuthInterceptor bpmAuthInterceptor;

    @Resource
    private CsrfInterceptor csrfInterceptor;

    /** Q-12：跨域白名单（逗号分隔），不再使用 @CrossOrigin 全开 */
    @Value("${bpm.cors.allowed-origins:http://localhost:5173,http://localhost:8889}")
    private String allowedOrigins;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // B-01/Q-13：对外 /api/v1/** 强制 Token（/api/v1/auth/token 公开）
        registry.addInterceptor(bpmAuthInterceptor)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns("/api/v1/auth/token");
        // Q-13：SessionInterceptor 覆盖管理端会话接口（无凭证统一 401）；
        // /api/v1/** 交给 bpmAuthInterceptor；/api/admin/** 由 BpmSystemAdminController 自行校验 Session 并返回 401/403 JSON
        registry.addInterceptor(sessionInterceptor)
                .excludePathPatterns("/static/**", "/api/v1/**", "/api/admin/**");
        // Q-12：/api/**（Session 形态接口）状态变更 CSRF 双提交校验
        registry.addInterceptor(csrfInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/v1/**");
        // /api/v1/flow/** 同时服务浏览器 Session，状态变更接口需要 CSRF 双提交校验
        registry.addInterceptor(csrfInterceptor)
                .addPathPatterns("/api/v1/flow/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toArray(String[]::new);
        CorsRegistration cors = registry.addMapping("/api/**").allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "X-Requested-With", "X-XSRF-TOKEN", "Authorization", "X-System-Code", "X-API-Key");
        if (origins.length > 0) {
            cors.allowedOrigins(origins).allowCredentials(true);
        }
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        //需要告知系统，这是要被当成静态文件的！第一个方法设置访问路径前缀，第二个方法设置资源路径
        registry.addResourceHandler("/static/**").addResourceLocations("classpath:/static/");
    }
}