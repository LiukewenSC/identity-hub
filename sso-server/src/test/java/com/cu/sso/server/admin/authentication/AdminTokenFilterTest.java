package com.cu.sso.server.admin.authentication;

import com.cu.sso.server.config.AppProperties;
import com.cu.sso.server.admin.security.AdminTokenFilter;
import com.cu.sso.server.web.filter.FilterTestSupport;
import com.cu.sso.server.web.api.ApiResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证管理令牌过滤器的四种状态：有效、缺失、错误、未配置，以及公开路径放行。
 */
class AdminTokenFilterTest {

    private static final String ADMIN_PATH = "/api/admin/test";
    private static final String SIGNING_KEYS_PATH = "/api/admin/v1/signing-keys";
    private static final String PUBLIC_PATH = "/api/public/test";

    @Test
    void allowsValidToken() throws Exception {
        mvc("secret").perform(post(ADMIN_PATH).header("X-Admin-Token", "secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void rejectsMissingToken() throws Exception {
        mvc("secret").perform(post(ADMIN_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_ADMIN_TOKEN"));
    }

    @Test
    void rejectsWrongToken() throws Exception {
        mvc("secret").perform(post(ADMIN_PATH).header("X-Admin-Token", "wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_ADMIN_TOKEN"));
    }

    @Test
    void disablesManagementWhenTokenIsNotConfigured() throws Exception {
        mvc("").perform(post(ADMIN_PATH).header("X-Admin-Token", "secret"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ADMIN_API_DISABLED"));
    }

    @Test
    void protectsSigningKeyEndpoints() throws Exception {
        mvc("secret").perform(post(SIGNING_KEYS_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_ADMIN_TOKEN"));
    }

    @Test
    void ignoresPublicPaths() throws Exception {
        mvc("secret").perform(post(PUBLIC_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private MockMvc mvc(String adminToken) {
        AppProperties properties = new AppProperties();
        properties.setAdminToken(adminToken);
        return MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(FilterTestSupport.bridge(), new AdminTokenFilter(properties))
                .build();
    }

    @RestController
    static class TestController {

        @PostMapping(ADMIN_PATH)
        ApiResult<Void> admin() {
            return ApiResult.ok();
        }

        @PostMapping(SIGNING_KEYS_PATH)
        ApiResult<Void> signingKeys() {
            return ApiResult.ok();
        }

        @PostMapping(PUBLIC_PATH)
        ApiResult<Void> publicApi() {
            return ApiResult.ok();
        }
    }
}
