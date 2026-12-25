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