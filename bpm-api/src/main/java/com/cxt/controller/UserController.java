package com.cxt.controller;

import com.cxt.entity.User;
import com.cxt.security.LoginAttemptService;
import com.cxt.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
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

    //通用跳转方法
    @RequestMapping(value = "/{viewName}", method = RequestMethod.GET)
    public String toProcOperate(@PathVariable("viewName") String viewName, ModelMap modelMap, HttpServletRequest req,
                                @RequestParam(value = "aimPage", required = false) String aimPage) {
//        if(req.getParameter("closeEditor") != null)
//        {
//            modelMap.addAttribute("closeEditor",req.getParameter("closeEditor").toString());
//        }
//        System.out.println(modelMap.get("procInstId"));
        if (aimPage != null) {
            modelMap.addAttribute("aimPage", aimPage);
        }
        return viewName;
    }

}
