package com.cu.identityhub.kernel.web.security;

import com.cu.identityhub.kernel.web.filter.FilterTestSupport;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.application.service.ApplicationLogoutService;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证管理写接口不再豁免 CSRF、两端登录换码端点豁免、公开写接口仍要求 CSRF。
 *
 * @author kewen
 * @since 2026-12-11
 */
class CsrfFilterExchangeExemptionTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .addFilters(FilterTestSupport.bridge(), new CsrfFilter(new SessionCookieManager()))
            .build();

    @Test
    void adminPostRequiresCsrfToken() throws Exception {
        mvc.perform(post("/api/admin/test"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminExchangeDoesNotRequireCsrfToken() throws Exception {
        mvc.perform(post("/api/admin/v1/auth/exchange"))
                .andExpect(status().isOk());
    }

    @Test
    void portalExchangeDoesNotRequireCsrfToken() throws Exception {
        mvc.perform(post("/api/portal/v1/auth/exchange"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPostStillRequiresCsrfToken() throws Exception {
        mvc.perform(post("/api/public/test"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unifiedLogoutPostDoesNotRequireCsrfToken() throws Exception {
        mvc.perform(post("/application/oidc/logout"))
                .andExpect(status().isOk());
        mvc.perform(post("/application/saml/logout"))
                .andExpect(status().isOk());
    }

    @Test
    void logoutConfirmationSubmitRequiresCsrfToken() throws Exception {
        // 确认页的同源提交回带服务端确认令牌参数，不再享受到达入口的 CSRF 豁免：
        // 无双提交参数时直接 403，令牌本身也不能替代 CSRF 校验。
        mvc.perform(post("/application/oidc/logout")
                        .param(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER, "any-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutConfirmationSubmitWithMatchingCsrfTokenPasses() throws Exception {
        mvc.perform(post("/application/oidc/logout")
                        .param(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER, "any-token")
                        .param("__csrf_token", "csrf-value")
                        .cookie(new Cookie("idaas_csrf_token", "csrf-value")))
                .andExpect(status().isOk());
    }

    @Test
    void nonLogoutApplicationPostStillRequiresCsrfToken() throws Exception {
        mvc.perform(post("/application/oidc/other"))
                .andExpect(status().isForbidden());
    }

    @RestController
    static class TestController {

        @PostMapping("/api/admin/test")
        ApiResult<Void> admin() {
            return ApiResult.ok();
        }

        @PostMapping("/api/admin/v1/auth/exchange")
        ApiResult<Void> adminExchange() {
            return ApiResult.ok();
        }

        @PostMapping("/api/portal/v1/auth/exchange")
        ApiResult<Void> portalExchange() {
            return ApiResult.ok();
        }

        @PostMapping("/api/public/test")
        ApiResult<Void> publicApi() {
            return ApiResult.ok();
        }

        @PostMapping("/application/oidc/logout")
        ApiResult<Void> oidcLogout() {
            return ApiResult.ok();
        }

        @PostMapping("/application/saml/logout")
        ApiResult<Void> samlLogout() {
            return ApiResult.ok();
        }
    }
}
