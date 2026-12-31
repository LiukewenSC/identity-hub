package com.cu.identityhub.kernel.web.error;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.IdentityHubException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：普通 API 的失败统一转换为 ApiResult。
 * 按异常类型分流、按 ErrorCategory 决定 HTTP 状态与日志级别；
 * 标准协议端点保持自己的错误返回，不在此处处理。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 认证失败：401、请求非法 400、配置/渠道失败 500。
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResult<Void>> handleAuthentication(AuthenticationException e,
                                                                 HttpServletRequest request) {
        logByCategory(e.getCategory(), request, e.getCode(), e);
        return response(e.getCategory(), e.getCode(), e.getPublicMessage());
    }

    /**
     * 通知插件失败：配置/收件人 400，发送失败 500。
     */
    @ExceptionHandler(NotificationPluginException.class)
    public ResponseEntity<ApiResult<Void>> handleNotification(NotificationPluginException e,
                                                               HttpServletRequest request) {
        logByCategory(e.getCategory(), request, e.getCode(), e);
        return response(e.getCategory(), e.getCode(), e.getPublicMessage());
    }

    /**
     * 用户目录失败：业务校验失败 400。
     */
    @ExceptionHandler(UserDirectoryException.class)
    public ResponseEntity<ApiResult<Void>> handleUserDirectory(UserDirectoryException e,
                                                                HttpServletRequest request) {
        log.warn("[BUSINESS] {} {} - {} detail={}", request.getMethod(), request.getRequestURI(), e.getCode(),
                e.getDetail());
        return response(ErrorCategory.BUSINESS, e.getCode(), e.getPublicMessage());
    }

    /**
     * 权限系统失败：字段级业务校验失败 400。
     */
    @ExceptionHandler(PermissionException.class)
    public ResponseEntity<ApiResult<Void>> handlePermission(PermissionException e,
                                                            HttpServletRequest request) {
        log.warn("[BUSINESS] {} {} - {} detail={}", request.getMethod(), request.getRequestURI(), e.getCode(),
                e.getDetail());
        return response(ErrorCategory.BUSINESS, e.getCode(), e.getPublicMessage());
    }

    /**
     * 普通业务失败：默认 400，可按异常携带的分类覆盖。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResult<Void>> handleBusiness(BusinessException e, HttpServletRequest request) {
        logByCategory(e.getCategory(), request, e.getCode(), e);
        return response(e.getCategory(), e.getCode(), e.getPublicMessage());
    }

    /**
     * 权限失败：403。
     */
    @ExceptionHandler(AuthorizationException.class)
    public ResponseEntity<ApiResult<Void>> handleAuthorization(AuthorizationException e,
                                                                HttpServletRequest request) {
        log.warn("[AUTHORIZATION] {} {} - {} detail={}", request.getMethod(), request.getRequestURI(), e.getCode(),
                e.getDetail());
        return response(ErrorCategory.AUTHORIZATION, e.getCode(), e.getPublicMessage());
    }

    /**
     * 未分类的统一异常：按异常携带的分类返回。
     */
    @ExceptionHandler(IdentityHubException.class)
    public ResponseEntity<ApiResult<Void>> handleIdentityHub(IdentityHubException e,
                                                              HttpServletRequest request) {
        logByCategory(e.getCategory(), request, e.getCode(), e);
        return response(e.getCategory(), e.getCode(), e.getPublicMessage());
    }

    /**
     * 应用插件契约异常：保持协议边界现状不变。
     */
    @ExceptionHandler(ApplicationPluginException.class)
    public ResponseEntity<ApiResult<Void>> handleApplicationPluginException(ApplicationPluginException e,
                                                                             HttpServletRequest request) {
        log.warn("[PROTOCOL] {} {} - {}", request.getMethod(), request.getRequestURI(), e.getWireCode());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResult.error(e.getWireCode(), e.getMessage()));
    }

    /**
     * 请求参数类型绑定失败（如枚举/日期/数字入参非法）：400，不落入兜底 500。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResult<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e,
                                                                HttpServletRequest request) {
        log.warn("[VALIDATION] {} {} - {}", request.getMethod(), request.getRequestURI(),
                CommonErrors.BAD_REQUEST.code());
        return response(ErrorCategory.VALIDATION, CommonErrors.BAD_REQUEST.code(),
                CommonErrors.BAD_REQUEST.resolveMessage(ErrorCategory.VALIDATION));
    }

    /**
     * 请求体无法反序列化（含解密后 JSON 非法）：400，避免落入兜底 500。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleNotReadable(HttpMessageNotReadableException e,
                                                              HttpServletRequest request) {
        log.warn("[VALIDATION] {} {} - {}", request.getMethod(), request.getRequestURI(),
                CommonErrors.BAD_REQUEST.code());
        return response(ErrorCategory.VALIDATION, CommonErrors.BAD_REQUEST.code(),
                CommonErrors.BAD_REQUEST.resolveMessage(ErrorCategory.VALIDATION));
    }

    /**
     * 非法参数：400。
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResult<Void>> handleIllegalArgument(IllegalArgumentException e,
                                                                  HttpServletRequest request) {
        log.warn("[VALIDATION] {} {} - {}", request.getMethod(), request.getRequestURI(),
                CommonErrors.BAD_REQUEST.code());
        return response(ErrorCategory.VALIDATION, CommonErrors.BAD_REQUEST.code(),
                CommonErrors.BAD_REQUEST.resolveMessage(ErrorCategory.VALIDATION));
    }

    /**
     * 未映射路径：404，避免旧端点删除后被兜底异常处理误报为 500。
     */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiResult<Void>> handleNotFound(Exception e, HttpServletRequest request) {
        log.warn("[NOT_FOUND] {} {} - not found", request.getMethod(), request.getRequestURI());
        return response(ErrorCategory.NOT_FOUND, CommonErrors.NOT_FOUND.code(),
                CommonErrors.NOT_FOUND.resolveMessage(ErrorCategory.NOT_FOUND));
    }

    /**
     * 数据库访问失败：500，记录完整堆栈，对外只返回通用文案。
     */
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiResult<Void>> handleDataAccess(DataAccessException e,
                                                             HttpServletRequest request) {
        log.error("[DATABASE] {} {} - database access failed", request.getMethod(),
                request.getRequestURI(), e);
        return response(ErrorCategory.DATABASE, CommonErrors.INTERNAL_ERROR.code(),
                CommonErrors.INTERNAL_ERROR.resolveMessage(ErrorCategory.DATABASE));
    }

    /**
     * 未预期异常：500，对外返回 INTERNAL_ERROR，内部记录完整堆栈。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Void>> handleGenericException(Exception e, HttpServletRequest request) {
        log.error("[SYSTEM] {} {} - unexpected error", request.getMethod(), request.getRequestURI(), e);
        return response(ErrorCategory.SYSTEM, CommonErrors.INTERNAL_ERROR.code(),
                CommonErrors.INTERNAL_ERROR.resolveMessage(ErrorCategory.SYSTEM));
    }

    private ResponseEntity<ApiResult<Void>> response(ErrorCategory category, String code, String message) {
        return ResponseEntity.status(category.status()).body(ApiResult.error(code, message));
    }

    private void logByCategory(ErrorCategory category, HttpServletRequest request,
                               String code, IdentityHubException exception) {
        if (category.serverFault()) {
            log.error("[{}] {} {} - {}", category.name(), request.getMethod(),
                    request.getRequestURI(), code, exception);
            return;
        }
        // detail 只进日志不进响应（api-error-handling 规格）；公共消息已由响应侧给出。
        log.warn("[{}] {} {} - {} detail={}", category.name(), request.getMethod(),
                request.getRequestURI(), code, exception.getDetail());
    }
}
