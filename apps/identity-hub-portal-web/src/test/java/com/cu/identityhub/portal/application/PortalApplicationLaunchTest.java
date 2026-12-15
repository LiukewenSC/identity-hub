package com.cu.identityhub.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 验证门户启动：列表可启动标记由插件决定，启动端点复核准入后只跳插件目标，
 * 且无会话访问启动路径时重定向门户前端而非返回 401。
 *
 * @author kewen
 * @since 2026-12-15
 */
class PortalApplicationLaunchTest {

    private static final String TARGET = "https://sp.example.com/oauth2/authorization/corp-oidc";

    /** 已启用实例（按标识登记，列表与启动查询共用）。 */
    private final Map<String, ApplicationPluginInstanceBo> enabledById = new LinkedHashMap<>();

    /** 当前用户被准入的实例标识集合。 */
    private final Set<String> allowedIds = new HashSet<>();

    private PortalApplicationService service;
    private InternalAppLoginClient loginClient;
    private ApplicationPlugin oidcPlugin;

    /** 准入判定 mock；基础设施故障与异常错误码用例需在测试内重新打桩。 */
    private ApplicationAccessDecisionService decisionService;

    @BeforeEach
    void setUp() {
        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        when(repository.listEnabled()).thenAnswer(invocation -> new ArrayList<>(enabledById.values()));
        when(repository.findEnabledByInstanceId(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(enabledById.get(invocation.getArgument(0))));

        oidcPlugin = mock(ApplicationPlugin.class);
        when(oidcPlugin.displayName()).thenReturn("OIDC");
        ApplicationPlugin oauth2Plugin = mock(ApplicationPlugin.class);
        when(oauth2Plugin.displayName()).thenReturn("OAuth2");
        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(oidcPlugin));
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(oauth2Plugin));

        decisionService = mock(ApplicationAccessDecisionService.class);
        when(decisionService.evaluateAll(anyList(), eq("E0002"))).thenAnswer(invocation -> {
            Map<String, Boolean> result = new LinkedHashMap<>();
            for (String id : allowedIds) {
                result.put(id, true);
            }
            return result;
        });
        when(decisionService.canAccess(anyString(), eq("E0002")))
                .thenAnswer(invocation -> allowedIds.contains(invocation.getArgument(0)));

        service = new PortalApplicationService(repository, pluginRegistry, decisionService,
                mock(FileStorageService.class));

        loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0002");
        when(loginClient.validateSession(eq(InternalAppEnd.PORTAL), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
    }

    @Test
    void listLaunchableReflectsPluginLaunchSupport() {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        register(instance("corp-oauth2", "corp-oauth2-key", "企业 OAuth 应用", "oauth2"));
        allowedIds.add("corp-oidc");
        allowedIds.add("corp-oauth2");
        when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.of(TARGET));

        assertThat(service.listApplications("E0002"))
                .extracting(app -> app.applicationPluginInstanceId(), app -> app.launchable())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("corp-oidc", true),
                        org.assertj.core.groups.Tuple.tuple("corp-oauth2", false));
    }

    @Test
    void listLaunchableIsFalseWhenPluginLaunchResolutionThrows() {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        when(oidcPlugin.portalLaunchUrl(any())).thenThrow(new IllegalStateException("SECRET-MARKER"));

        assertThat(service.listApplications("E0002")).singleElement()
                .satisfies(app -> {
                    assertThat(app.launchable()).isFalse();
                    assertThat(app.toString()).doesNotContain("SECRET-MARKER");
                });
    }

    @Test
    void launchRedirectsToPluginTargetAndIgnoresTargetParameters() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.of(TARGET));

        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session"))
                        .param("url", "https://evil.example.com/phish")
                        .param("redirect_uri", "https://evil.example.com/cb"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(TARGET));
    }

    @Test
    void launchIsDeniedWhenUserIsNotAuthorized() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.of(TARGET));

        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/frontend/portal/#/?launchError=APP_ACCESS_DENIED"));
    }

    @Test
    void launchIsRejectedForDisabledAndSystemApplications() throws Exception {
        register(instance("identity-hub-portal", "identity-hub-portal", "用户端", "oidc"));
        allowedIds.add("identity-hub-portal");
        when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.of(TARGET));

        mvc().perform(get("/api/portal/v1/applications/missing-app/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(redirectedUrl("/frontend/portal/#/?launchError=APP_NOT_FOUND"));
        mvc().perform(get("/api/portal/v1/applications/identity-hub-portal/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(redirectedUrl("/frontend/portal/#/?launchError=APP_NOT_FOUND"));
    }

    @Test
    void launchIsUnsupportedWhenPluginGivesNoTarget() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.empty());

        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(redirectedUrl("/frontend/portal/#/?launchError=LAUNCH_UNSUPPORTED"));
    }

    @Test
    void launchRejectsUnsafePluginTargets() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        List<String> unsafeTargets = List.of(
                "javascript:alert(1)",
                "//evil.example.com/phish",
                "https://user:pass@sp.example.com/login",
                "https://sp.example.com/\r\nSet-Cookie: a=b",
                "/\\evil.example.com/phish",
                "ftp://sp.example.com/login",
                "https://sp.example.com/has space");
        for (String badTarget : unsafeTargets) {
            when(oidcPlugin.portalLaunchUrl(any())).thenReturn(Optional.of(badTarget));
            assertThat(service.listApplications("E0002")).singleElement()
                    .satisfies(app -> assertThat(app.launchable()).isFalse());
            mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                            .cookie(new Cookie("ih_portal_session", "good-session")))
                    .andExpect(redirectedUrl("/frontend/portal/#/?launchError=LAUNCH_UNSUPPORTED"));
        }
    }

    @Test
    void launchAcceptsRelativeTargetAndTrimsPluginTarget() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        when(oidcPlugin.portalLaunchUrl(any()))
                .thenReturn(Optional.of("/application/saml/authorize?sp=sp-test"));
        assertThat(service.listApplications("E0002")).singleElement()
                .satisfies(app -> assertThat(app.launchable()).isTrue());
        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(redirectedUrl("/application/saml/authorize?sp=sp-test"));

        when(oidcPlugin.portalLaunchUrl(any()))
                .thenReturn(Optional.of("  https://sp.example.com/ok  "));
        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(redirectedUrl("https://sp.example.com/ok"));
    }

    @Test
    void launchInfrastructureFailureRedirectsToPortalWithGenericMark() throws Exception {
        register(instance("corp-oidc", "corp-oidc-key", "企业 OIDC 应用", "oidc"));
        allowedIds.add("corp-oidc");
        when(decisionService.canAccess(anyString(), eq("E0002")))
                .thenThrow(new IllegalStateException("SECRET-MARKER"));

        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/frontend/portal/#/?launchError=LAUNCH_FAILED"));
    }

    @Test
    void unauthenticatedLaunchRedirectsToPortalFrontend() throws Exception {
        mvc().perform(get("/api/portal/v1/applications/corp-oidc/launch"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/frontend/portal/"));
    }

    @Test
    void unauthenticatedNonLaunchRequestStillReturns401() throws Exception {
        mvc().perform(get("/api/portal/v1/applications"))
                .andExpect(status().isUnauthorized());
    }

    private void register(ApplicationPluginInstanceBo instance) {
        enabledById.put(instance.getApplicationPluginInstanceId(), instance);
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new PortalApplicationController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
    }

    private ApplicationPluginInstanceBo instance(String instanceId, String key, String name, String pluginId) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginInstanceKey(key);
        instance.setApplicationPluginId(pluginId);
        instance.setName(name);
        instance.setEnabled(true);
        instance.setApplicationPluginAttributes("{\"clientSecret\":\"SECRET-MARKER\"}");
        return instance;
    }
}
