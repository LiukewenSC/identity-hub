package com.cu.identityhub.kernel.web.error;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.kernel.login.error.LoginErrors;
import com.cu.identityhub.kernel.login.error.LoginStateException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证统一异常处理器的分类、HTTP 状态与 ApiResult 响应。
 *
 * @author kewen
 * @since 2026-12-09
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");

    @Test
    void mapsAuthenticationFailuresToUnauthorized() {
        ResponseEntity<ApiResult<Void>> response = handler.handleAuthentication(
                new AuthenticationException(AuthenticationPluginErrors.USER_IS_LOCKED), request);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getCode()).isEqualTo("USER_IS_LOCKED");
    }

    @Test
    void mapsInvalidAuthenticationRequestsToBadRequest() {
        ResponseEntity<ApiResult<Void>> response = handler.handleAuthentication(
                AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo("INVALID_CREDENTIAL");
    }

    @Test
    void mapsAuthenticationConfigFailuresToServerError() {
        ResponseEntity<ApiResult<Void>> response = handler.handleAuthentication(
                AuthenticationException.config(
                        AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG), request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().getCode())
                .isEqualTo("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG");
    }

    @Test
    void mapsLoginStateFailuresToUnauthorized() {
        ResponseEntity<ApiResult<Void>> response = handler.handleAuthentication(
                new LoginStateException(LoginErrors.INVALID_LOGIN_STATE), request);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody().getCode()).isEqualTo("INVALID_LOGIN_STATE");
    }

    @Test
    void mapsBusinessFailuresToBadRequest() {
        ResponseEntity<ApiResult<Void>> response = handler.handleBusiness(
                new BusinessException(CommonErrors.MISSING_PARAMS, "traceId: REQUIRED"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo("MISSING_PARAMS");
        // detail（含字段名）只进日志，响应必须用公共消息（api-error-handling 规格）。
        assertThat(response.getBody().getMessage()).isEqualTo("Missing required parameters");
    }

    @Test
    void mapsAuthorizationFailuresToForbidden() {
        ResponseEntity<ApiResult<Void>> response = handler.handleAuthorization(
                new AuthorizationException(CommonErrors.INVALID_CSRF_TOKEN), request);

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(response.getBody().getCode()).isEqualTo("INVALID_CSRF_TOKEN");
    }

    @Test
    void mapsNotificationFailuresByCategory() {
        ResponseEntity<ApiResult<Void>> badRequest = handler.handleNotification(
                NotificationPluginException.invalidRecipient(
                        NotificationPluginErrors.INVALID_RECIPIENT), request);
        ResponseEntity<ApiResult<Void>> serverError = handler.handleNotification(
                NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED), request);

        assertThat(badRequest.getStatusCode().value()).isEqualTo(400);
        assertThat(serverError.getStatusCode().value()).isEqualTo(500);
    }

    @Test
    void mapsUserDirectoryFailuresToBadRequest() {
        ResponseEntity<ApiResult<Void>> response = handler.handleUserDirectory(
                new UserDirectoryException(UserErrors.USER_NOT_FOUND, "id", "user not found"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo("USER_NOT_FOUND");
        // detail 只进日志，响应必须用公共消息（api-error-handling 规格）。
        assertThat(response.getBody().getMessage()).isEqualTo("User not found");
    }

    @Test
    void mapsIllegalArgumentsToValidationFailure() {
        ResponseEntity<ApiResult<Void>> response =
                handler.handleIllegalArgument(new IllegalArgumentException("bad input"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo("BAD_REQUEST");
    }

    @Test
    void mapsTypeMismatchToBadRequestInsteadOfInternalError() {
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException exception =
                new org.springframework.web.method.annotation.MethodArgumentTypeMismatchException(
                        "abc", Integer.class, "page", null, new NumberFormatException("abc"));

        ResponseEntity<ApiResult<Void>> response = handler.handleTypeMismatch(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("BAD_REQUEST");
    }

    @Test
    void mapsUnexpectedExceptionsToInternalError() {
        ResponseEntity<ApiResult<Void>> response =
                handler.handleGenericException(new RuntimeException("boom"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().getCode()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void keepsApplicationPluginExceptionBehaviorUnchanged() {
        ApplicationPluginException exception = new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_CLIENT, "invalid_client", "Invalid client");

        ResponseEntity<ApiResult<Void>> response =
                handler.handleApplicationPluginException(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo("invalid_client");
        assertThat(response.getBody().getMessage()).isEqualTo("Invalid client");
    }
}
