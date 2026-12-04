package com.example.logindemo.controller;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.exception.LoginStateException;
import com.example.logindemo.model.ApiResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理：把登录态异常与业务异常映射为 400 + ApiResult，
 * 参数异常映射为 400，未知异常映射为 500 并记录错误日志。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 登录态解析异常 -> 400，code 取异常携带的错误码。 */
    @ExceptionHandler(LoginStateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleLoginStateException(LoginStateException e) {
        log.warn("LoginState error: {} - {}", e.getCode(), e.getMessage());
        return ApiResult.error(e.getCode(), e.getMessage());
    }

    /** 业务异常 -> 400，code 取异常携带的错误码。 */
    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleBusinessException(BusinessException e) {
        log.warn("Business error: {} - {}", e.getCode(), e.getMessage());
        return ApiResult.error(e.getCode(), e.getMessage());
    }

    /** 非法参数 -> 400，code 固定为 BAD_REQUEST。 */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("Illegal argument: {}", e.getMessage());
        return ApiResult.error("BAD_REQUEST", e.getMessage());
    }

    /** 未预期异常 -> 500，对外返回 INTERNAL_ERROR，内部记录完整堆栈。 */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResult<Void> handleGenericException(Exception e) {
        log.error("Unexpected error", e);
        return ApiResult.error(ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getMessage());
    }
}
