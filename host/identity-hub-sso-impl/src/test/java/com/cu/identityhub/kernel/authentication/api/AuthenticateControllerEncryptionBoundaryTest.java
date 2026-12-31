package com.cu.identityhub.kernel.authentication.api;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证统一认证端点未使用整包请求体解密注解，密码登录保持凭据级加密边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class AuthenticateControllerEncryptionBoundaryTest {

    @Test
    void authenticateEndpointIsNotAnnotatedWithDecryptRequestBody() throws Exception {
        Method method = AuthenticateController.class.getMethod(
                "authenticate", String.class,
                com.cu.identityhub.kernel.authentication.api.dto.AuthenticateReq.class,
                jakarta.servlet.http.HttpServletRequest.class);

        assertThat(method.getAnnotations())
                .noneMatch(annotation -> annotation.annotationType().getSimpleName().equals("DecryptRequestBody"));
    }
}
