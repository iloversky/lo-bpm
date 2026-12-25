package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.flow.BpmFlowForbiddenException;
import com.cxt.api.flow.BpmFlowParamException;
import com.cxt.util.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * /api/v1/flow/** 专用异常处理：统一返回 Result 结构 + 合理 HTTP 状态码。
 */
@RestControllerAdvice(assignableTypes = BpmFlowController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BpmFlowExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmFlowExceptionHandler.class);

    @ExceptionHandler(BpmFlowParamException.class)
    public ResponseEntity<Result<Void>> handleParam(BpmFlowParamException e) {
        return ResponseEntity.badRequest().body(Result.fail(ResultCodeEnum.PARAM_ERROR, e.getMessage()));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Result<Void>> handleBadRequest(Exception e) {
        return ResponseEntity.badRequest().body(Result.fail(ResultCodeEnum.PARAM_ERROR, "请求参数格式错误"));
    }

    @ExceptionHandler(BpmFlowForbiddenException.class)
    public ResponseEntity<Result<Void>> handleForbidden(BpmFlowForbiddenException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Result.fail(ResultCodeEnum.FORBIDDEN, e.getMessage()));
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = "业务处理失败";
        }
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Result.fail(ResultCodeEnum.BIZ_ERROR, message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnexpected(Exception e) {
        LOGGER.error("流程接口处理异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Result.fail(ResultCodeEnum.BIZ_ERROR, "系统内部错误，请联系管理员"));
    }
}