package com.cu.sso.server.controller;

import com.cu.sso.application.core.model.ApplicationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.notification.NotificationService;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.exception.LoginStateException;
import com.cu.sso.server.model.ApiResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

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

    /**
     * 插件契约异常 -> 400，按插件给出的对外错误码归一。
     * 只记录错误码，不记录异常本身，避免插件消息把协议材料带进日志。
     */
    @ExceptionHandler(AuthenticationPluginException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleAuthenticationPluginException(AuthenticationPluginException e) {
        ErrorCode mapped = AuthenticationCompletionService.resolveErrorCode(e.getWireCode());
        log.warn("Authentication plugin error: {}", mapped.getCode());
        return ApiResult.error(mapped.getCode(), mapped.getMessage());
    }

    /**
     * 应用插件契约异常 -> 400，按插件给出的对外错误码归一。
     * 只记录错误码，不记录异常消息，避免协议材料进入日志。
     */
    @ExceptionHandler(ApplicationPluginException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleApplicationPluginException(ApplicationPluginException e) {
        log.warn("Application plugin error: {}", e.getWireCode());
        return ApiResult.error(e.getWireCode(), e.getMessage());
    }

    /**
     * 通知插件契约异常 -> 400，按插件给出的契约分类归一。
     * 只记录错误码，不记录异常消息，避免收件人、正文或提供方原始错误进入日志。
     */
    @ExceptionHandler(NotificationPluginException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleNotificationPluginException(NotificationPluginException e) {
        ErrorCode mapped = NotificationService.resolveErrorCode(e.getErrorCode());
        log.warn("Notification plugin error: {}", mapped.getCode());
        return ApiResult.error(mapped.getCode(), mapped.getMessage());
    }

    /** 非法参数 -> 400，code 固定为 BAD_REQUEST。 */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResult<Void> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("Illegal argument: {}", e.getMessage());
        return ApiResult.error("BAD_REQUEST", e.getMessage());
    }

    /**
     * 未映射路径 -> 404，避免旧端点删除后被兜底异常处理误报为 500。
     * 只记录请求路径，不记录请求体，避免凭据进入日志。
     */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResult<Void> handleNotFound(Exception e) {
        log.warn("No mapping: {}", e.getMessage());
        return ApiResult.error("NOT_FOUND", "Resource not found");
    }

    /** 未预期异常 -> 500，对外返回 INTERNAL_ERROR，内部记录完整堆栈。 */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResult<Void> handleGenericException(Exception e) {
        log.error("Unexpected error", e);
        return ApiResult.error(ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getMessage());
    }
}
