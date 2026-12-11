package com.cu.sso.server.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.server.application.domain.ApplicationPluginInstanceBo;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import com.cu.sso.server.internalclient.InternalAppEnd;
import com.cu.sso.server.internalclient.InternalAppLoginClient;
import com.cu.sso.server.internalclient.InternalAppSession;
import com.cu.sso.server.portal.security.PortalSessionFilter;
import com.cu.sso.server.web.error.GlobalExceptionHandler;
import com.cu.sso.server.web.filter.FilterTestSupport;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 验证门户应用列表排除系统应用与停用实例，且未登录访问返回 401。
 *
 * @author kewen
 * @since 2026-12-11
 */
class PortalApplicationListTest {

    /** 门户应用服务（仓储与注册表为模拟对象）。 */
    private PortalApplicationService service;

    /** 登录客户端模拟对象（会话校验）。 */
    private InternalAppLoginClient loginClient;

    @BeforeEach
    void setUp() {
        ApplicationPluginInstanceRepository repository = mock(ApplicationPluginInstanceRepository.class);
        when(repository.findAllIncludingDisabled()).thenReturn(List.of(
                instance("identity-hub-admin", "管理端", "oidc", true),
                instance("identity-hub-portal", "用户端", "oidc", true),
                instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true),
                instance("corp-oidc", "企业 OIDC 应用", "oidc", true),
                instance("retired-app", "已停用应用", "oauth2", false)));

        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        ApplicationPlugin oauth2Plugin = mock(ApplicationPlugin.class);
        when(oauth2Plugin.displayName()).thenReturn("OAuth2");
        ApplicationPlugin oidcPlugin = mock(ApplicationPlugin.class);
        when(oidcPlugin.displayName()).thenReturn("OIDC");
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(oauth2Plugin));
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(oidcPlugin));

        service = new PortalApplicationService(repository, pluginRegistry);

        loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0002");
        when(loginClient.validateSession(eq(InternalAppEnd.PORTAL), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
    }

    @Test
    void listExcludesSystemAndDisabledApplications() {
        assertThat(service.listApplications())
                .extracting(app -> app.applicationPluginInstanceId())
                .containsExactly("corp-oauth2", "corp-oidc");
        assertThat(service.listApplications().get(0).pluginDisplayName()).isEqualTo("OAuth2");
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mvc().perform(get("/api/portal/v1/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
    }

    @Test
    void authenticatedRequestReturnsApplicationList() throws Exception {
        mvc().perform(get("/api/portal/v1/applications")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].name").value("企业 OAuth 应用"))
                .andExpect(jsonPath("$.data[0].pluginDisplayName").value("OAuth2"));
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new PortalApplicationController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
    }

    private ApplicationPluginInstanceBo instance(String instanceId, String name, String pluginId, boolean enabled) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginInstanceKey(instanceId);
        instance.setApplicationPluginId(pluginId);
        instance.setName(name);
        instance.setEnabled(enabled);
        instance.setApplicationPluginAttributes("{}");
        return instance;
    }
}
