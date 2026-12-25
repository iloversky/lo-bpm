package com.cxt.controller;

import com.cxt.entity.User;
import com.cxt.security.LoginAttemptService;
import com.cxt.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Created by 1 on 2019/3/31.
 * 实现Controller接口的方式创建控制器
 */
@Controller
public class UserController {
    protected static final Logger LOGGER = LoggerFactory.getLogger(UserController.class);

    @Resource
    private UserService userService;

    @Resource
    private LoginAttemptService loginAttemptService;

    /** 后端根路径/落地页跳转的前端地址；为空时返回提示页（部署部署方按需配置） */
    @Value("${bpm.web.home-url:}")
    private String homeUrl;

    @RequestMapping(value = "/login", method = RequestMethod.GET)
    public ModelAndView toLogin() {
        LOGGER.debug("开始跳转至登录页面。。。");
        ModelAndView mv = new ModelAndView();
        mv.setViewName("login");
        LOGGER.debug("结束跳转至登录页面。。。");
        return mv;
    }

    @RequestMapping(value = "/login", method = RequestMethod.POST)
    public String checkLogin(String username, String password, HttpServletRequest request,
                             HttpServletResponse response, HttpSession session, ModelMap modelMap) {
//        System.out.println(userName);
        LOGGER.debug("开始验证登录操作。。。");
        String clientIp = clientIp(request);
        if (loginAttemptService.isBlocked(username, clientIp)) {
            LOGGER.warn("登录失败次数过多，暂时锁定：username={}, ip={}", username, clientIp);
            modelMap.addAttribute("loginError", "登录失败次数过多，请稍后再试!");
            return "login";
        }
        User user = userService.login(username, password);
//        ModelAndView mv = new ModelAndView();
        if (user != null) {
            loginAttemptService.reset(username, clientIp);
            // Q-12：登录成功后重建会话，防止会话固定攻击
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // 会话已失效时忽略
            }
            HttpSession fresh = request.getSession(true);
            fresh.setAttribute("loginUser", user);
            LOGGER.debug("结束验证登录操作。。。");
//            redirectAttributes.addFlashAttribute("welcome","1");
            return "redirect:/home";
        } else {
            loginAttemptService.recordFailure(username, clientIp);
            LOGGER.error("用户名或密码错误。。。");
            modelMap.addAttribute("loginError", "用户名或密码错误!");
//            mv.setViewName("login");
            return "login";
        }
    }

    @RequestMapping(value = "/logOut", method = RequestMethod.GET)
    public String logOut(HttpServletRequest request, HttpServletResponse response, HttpSession session) {
        LOGGER.debug("开始退出登录。。。");
        try {
            session.invalidate();
        } catch (IllegalStateException ignored) {
            // 会话已失效时忽略
        }
        response.addHeader("Set-Cookie", "JSESSIONID=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax");
        LOGGER.debug("结束退出登录。。。");
        return "redirect:/login";
    }

    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr() == null ? "" : request.getRemoteAddr();
    }

    @RequestMapping(value = "/toHome", method = RequestMethod.GET)
    public String toHome(String aimPage, RedirectAttributes redirectAttributes) {
        if (aimPage != null) {
            redirectAttributes.addFlashAttribute("aimPage", aimPage);
        }
        return "redirect:/home";
    }

    /**
     * 登录成功后的落地页（前端 SPA 入口）。
     *
     * <p>历史实现是一条通配的 {@code @RequestMapping("/{viewName}")} 视图转发，把 /home 当成视图名交给
     * 视图解析器，而服务端已无 home 视图，导致 “Circular view path [home]” 500。前端 VUE 化后不再需要
     * 服务端渲染，这里直接返回一张 200 的中转页：配置了 {@code bpm.web.home-url} 就跳转到前端地址，
     * 未配置则提示部署方配置。
     */
    @RequestMapping(value = {"/", "/home"}, method = RequestMethod.GET, produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String toHomePage() {
        String target = homeUrl == null ? "" : homeUrl.trim();
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
                .append("<title>lo-bpm</title>")
                .append("<style>body{font-family:system-ui,-apple-system,'Segoe UI',sans-serif;padding:48px;color:#1f2329}")
                .append("a{color:#3370ff}</style></head><body>");
        if (target.isEmpty()) {
            html.append("<h2>登录成功</h2>")
                    .append("<p>后端服务运行正常。前端页面由 VUE 站点提供，请访问前端地址（如 http://localhost:5173/home）。</p>")
                    .append("<p>可通过配置项 <code>bpm.web.home-url</code> 指定访问后端根路径时自动跳转的前端地址。</p>");
        } else {
            html.append("<h2>登录成功，正在进入系统…</h2>")
                    .append("<p>若未自动跳转，请点击 <a href=\"").append(target).append("\">").append(target)
                    .append("</a></p>")
                    .append("<script>location.replace('").append(target).append("')</script>");
        }
        html.append("</body></html>");
        return html.toString();
    }

}
