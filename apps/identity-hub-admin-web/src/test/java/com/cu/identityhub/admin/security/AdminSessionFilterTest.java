package com.cu.identityhub.admin.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证管理端登录会话过滤器：有效会话放行、缺失/失效会话 401、换码与公开路径豁免。
 *
 * @author kewen
 * @since 2026-12-11
 */
class AdminSessionFilterTest {

    private static final String ADMIN_PATH = "/api/admin/test";
    private static final String SIGNING_KEYS_PATH = "/api/admin/v1/signing-keys";
    private static final String EXCHANGE_PATH = "/api/admin/v1/auth/exchange";
    private static final String PUBLIC_PATH = "/api/public/test";
    private static final String GOOD_SESSION = "good-session";

    /** 会话过滤器（客户端为模拟对象）。 */
    private AdminSessionFilter filter;

    @BeforeEach
    void setUp() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSessionId(GOOD_SESSION);
        session.setSub("E0001");
        when(loginClient.validateSession(eq(InternalAppEnd.ADMIN), any()))
                .thenAnswer(invocation -> GOOD_SESSION.equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
        filter = new AdminSessionFilter(loginClient);
    }

    @Test
    void allowsValidSession() throws Exception {
        mvc().perform(post(ADMIN_PATH).cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void rejectsMissingSession() throws Exception {
        mvc().perform(post(ADMIN_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void rejectsInvalidSession() throws Exception {
        mvc().perform(post(ADMIN_PATH).cookie(new Cookie("ih_admin_session", "bad-session")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void protectsSigningKeyEndpoints() throws Exception {
        mvc().perform(post(SIGNING_KEYS_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void allowsExchangeWithoutSession() throws Exception {
        mvc().perform(post(EXCHANGE_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void ignoresPublicPaths() throws Exception {
        mvc().perform(post(PUBLIC_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void semicolonPathParamsDoNotBypassSessionCheck() throws Exception {
        // 分号参数是经典绕过形态：原始 URI 为 /api/admin;/test 时容器仍分发到管理端点，
        // 过滤器必须按剥离分号后的路径判定受保护范围，无会话时返回 401。
        mvc().perform(post("/api/admin;/test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
        mvc().perform(post("/api/admin/test;foo=bar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void semicolonPathWithValidSessionPasses() throws Exception {
        mvc().perform(post("/api/admin;/test").cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void exchangeWithSemicolonParamsStaysExempt() throws Exception {
        // 换码端点带分号参数时与容器分发口径一致，仍按换码豁免，不误拦为需会话。
        mvc().perform(post(EXCHANGE_PATH + ";foo=bar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void encodedSeparatorAnomaliesAreRejectedEvenWithSession() throws Exception {
        // %3b/%2f 不是合法客户端形态：按拒绝处理，携带有效会话也不能进入业务端点。
        mvc().perform(post("/api/admin%3b/test").cookie(sessionCookie()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
        mvc().perform(post("/api%2fadmin/test").cookie(sessionCookie()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
        mvc().perform(post("/api/admin%3b/test"))
                .andExpect(status().isUnauthorized());
    }

    private Cookie sessionCookie() {
        return new Cookie("ih_admin_session", GOOD_SESSION);
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(FilterTestSupport.bridge(), filter)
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

        @PostMapping(EXCHANGE_PATH)
        ApiResult<Void> exchange() {
            return ApiResult.ok();
        }

        @PostMapping(PUBLIC_PATH)
        ApiResult<Void> publicApi() {
            return ApiResult.ok();
        }
    }
}
