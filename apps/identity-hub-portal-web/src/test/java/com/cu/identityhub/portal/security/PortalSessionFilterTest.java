package com.cu.identityhub.portal.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证门户端登录会话过滤器：有效会话放行、无会话 401、启动路径重定向、
 * 分号路径参数不绕过、异常编码拒绝与换码豁免。
 *
 * @author kewen
 * @since 2026-12-16
 */
class PortalSessionFilterTest {

    private static final String PORTAL_PATH = "/api/portal/test";
    private static final String EXCHANGE_PATH = "/api/portal/v1/auth/exchange";
    private static final String LAUNCH_PATH = "/api/portal/v1/applications/corp-oidc/launch";
    private static final String GOOD_SESSION = "good-session";

    /** 会话过滤器（客户端为模拟对象）。 */
    private PortalSessionFilter filter;

    @BeforeEach
    void setUp() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSessionId(GOOD_SESSION);
        session.setSub("E0001");
        when(loginClient.validateSession(eq(InternalAppEnd.PORTAL), any()))
                .thenAnswer(invocation -> GOOD_SESSION.equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
        filter = new PortalSessionFilter(loginClient);
    }

    @Test
    void allowsValidSession() throws Exception {
        mvc().perform(post(PORTAL_PATH).cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void rejectsMissingSession() throws Exception {
        mvc().perform(post(PORTAL_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
    }

    @Test
    void semicolonPathParamsDoNotBypassSessionCheck() throws Exception {
        // 分号参数不能让受保护路径在过滤器眼中"变身"为前缀之外：容器分发到门户端点，
        // 过滤器必须按剥离分号后的路径判定，无会话时返回 401。
        mvc().perform(post("/api/portal;/test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
        mvc().perform(post("/api/portal/test;foo=bar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
    }

    @Test
    void semicolonPathWithValidSessionPasses() throws Exception {
        mvc().perform(post("/api/portal;/test").cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void encodedSeparatorAnomaliesAreRejectedEvenWithSession() throws Exception {
        mvc().perform(post("/api/portal%3b/test").cookie(sessionCookie()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
        mvc().perform(post("/api%2fportal/test").cookie(sessionCookie()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
    }

    @Test
    void exchangeWithSemicolonParamsStaysExempt() throws Exception {
        mvc().perform(post(EXCHANGE_PATH + ";foo=bar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void unauthenticatedLaunchRedirectsToPortalFrontend() throws Exception {
        mvc().perform(get(LAUNCH_PATH))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/frontend/portal/"));
    }

    @Test
    void unauthenticatedNonLaunchRequestStillReturns401() throws Exception {
        mvc().perform(get("/api/portal/v1/applications"))
                .andExpect(status().isUnauthorized());
    }

    private Cookie sessionCookie() {
        return new Cookie("ih_portal_session", GOOD_SESSION);
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(FilterTestSupport.bridge(), filter)
                .build();
    }

    /** 测试控制器：覆盖普通受保护路径、换码路径与启动路径。 */
    @RestController
    static class TestController {

        /** 受保护测试端点。 */
        @PostMapping(PORTAL_PATH)
        ApiResult<Void> portal() {
            return ApiResult.ok();
        }

        /** 换码测试端点（豁免）。 */
        @PostMapping(EXCHANGE_PATH)
        ApiResult<Void> exchange() {
            return ApiResult.ok();
        }

        /** 启动测试端点。 */
        @GetMapping(LAUNCH_PATH)
        ApiResult<Void> launch() {
            return ApiResult.ok();
        }
    }
}
