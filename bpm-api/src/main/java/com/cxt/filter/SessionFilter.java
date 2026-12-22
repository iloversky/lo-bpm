package com.cxt.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

/**
 * Created by 1 on 2019/9/23.
 */
public class SessionFilter implements Filter {

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {

    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;
        String path = request.getServletPath();
        System.out.print("------------>>>>>>>>>>>>" + path);
        if ("/login".equals(path) || path.startsWith("/restOperate")) {
            filterChain.doFilter(servletRequest, servletResponse);
            return;
        }
        HttpSession httpSession = request.getSession();
        if (httpSession.getAttribute("loginUser") != null) {
            filterChain.doFilter(servletRequest, servletResponse);
            return;
        } else {
            response.sendRedirect("/login");
            return;
        }

    }

    @Override
    public void destroy() {

    }
}
