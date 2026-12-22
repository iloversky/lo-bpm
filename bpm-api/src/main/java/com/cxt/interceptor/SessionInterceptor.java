package com.cxt.interceptor;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Created by 1 on 2019/10/25.
 */
@Component
public class SessionInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getServletPath();
        if ("/login".equals(path)) {
            return true;
        }
        HttpSession httpSession = request.getSession(false);
        boolean loggedIn = httpSession != null && httpSession.getAttribute("loginUser") != null;
        if (path.startsWith("/restOperate")) {
            // Q-13：/restOperate/** 仅允许已通过 BpmAuthInterceptor 校验的 Token/API Key 主体，或已登录浏览器 Session；否则统一 401
            if (request.getAttribute("bpm.auth.principal") != null || loggedIn) {
                return true;
            }
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding("UTF-8");
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"data\":null,\"message\":\"未认证或凭证无效\"}");
            return false;
        }
        if (loggedIn) {
            return true;
        }
        String xr = request.getHeader("X-Requested-With");
        if (xr != null && "XMLHttpRequest".equalsIgnoreCase(xr)) {
            response.setHeader("logStat", "timeout");
            return false;
        }
        response.sendRedirect("/login");
        return false;
    }
}