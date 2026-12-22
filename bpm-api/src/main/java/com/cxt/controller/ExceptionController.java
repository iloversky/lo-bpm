package com.cxt.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

/**
 * Created by 1 on 2019/6/29.
 */

@ControllerAdvice
public class ExceptionController {
    protected static final Logger LOGGER = LoggerFactory.getLogger(ExceptionController.class);

    @ExceptionHandler(Exception.class)
    public Object handleException(Exception e, HttpServletRequest request) {
        e.printStackTrace();
        String xr = request.getHeader("X-Requested-With");
        if (xr != null && "XMLHttpRequest".equalsIgnoreCase(xr))              //ajax请求
        {
            LOGGER.error("系统错误：", e);
            return "系统错误操作失败，请联系管理员";
        } else                        //普通请求
        {
            LOGGER.error("系统错误：", e);
            String accept = request.getHeader("Accept");
            if (accept != null && accept.contains("application/json")) {
                Map jsonMap = new HashMap<String, Object>();
                jsonMap.put("errMsg", "系统错误,请联系管理员！");
                return jsonMap;
            }
            return "500";
        }
    }
}
