package com.cxt.api.observability;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * B-09 全链路 Trace Filter：生成/透传 X-Bpm-Trace-Id，写入 MDC（traceId/tenant/uri），
 * 输出结构化访问日志并记录 HTTP 指标。任何日志/指标异常均不影响业务请求。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BpmTraceFilter extends OncePerRequestFilter {
    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTraceFilter.class);

    private final BpmMetricsService metricsService;

    public BpmTraceFilter(BpmMetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.currentTimeMillis();
        String traceId = BpmTraceContext.resolveOrCreate(request.getHeader(BpmTraceContext.HEADER));
        String uri = request.getRequestURI();
        String tenant = request.getHeader("X-System-Code");
        if (tenant == null || tenant.trim().isEmpty()) {
            tenant = request.getParameter("systemCode");
        }
        if (tenant != null && tenant.length() > 64) {
            tenant = tenant.substring(0, 64);
        }
        BpmTraceContext.bind(traceId, tenant, uri);
        response.setHeader(BpmTraceContext.HEADER, traceId);
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            long cost = System.currentTimeMillis() - start;
            try {
                LOGGER.info("BPM_ACCESS traceId={} tenant={} method={} uri={} status={} costMs={}",
                        traceId, tenant == null ? "-" : tenant, request.getMethod(), uri, status, cost);
                metricsService.recordHttp(request.getMethod(), status, cost);
            } catch (Exception ignore) {
                // 可观测性失败不得影响主流程
            }
            BpmTraceContext.clear();
        }
    }
}