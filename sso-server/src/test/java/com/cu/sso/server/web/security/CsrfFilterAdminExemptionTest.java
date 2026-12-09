package com.cu.sso.server.web.security;

import com.cu.sso.server.web.filter.FilterTestSupport;

import com.cu.sso.server.web.api.ApiResult;
import com.cu.sso.server.web.security.SessionCookieManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 /api/admin/** 不再要求 cookie-based CSRF，而公开写接口仍然要求。
 */
class CsrfFilterAdminExemptionTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .addFilters(FilterTestSupport.bridge(), new CsrfFilter(new SessionCookieManager()))
            .build();

    @Test
    void adminPostDoesNotRequireCsrfToken() throws Exception {
        mvc.perform(post("/api/admin/test"))
                .andExpect(status().isOk());
    }

    @Test
    void publicPostStillRequiresCsrfToken() throws Exception {
        mvc.perform(post("/api/public/test"))
                .andExpect(status().isForbidden());
    }

    @RestController
    static class TestController {

        @PostMapping("/api/admin/test")
        ApiResult<Void> admin() {
            return ApiResult.ok();
        }

        @PostMapping("/api/public/test")
        ApiResult<Void> publicApi() {
            return ApiResult.ok();
        }
    }
}
