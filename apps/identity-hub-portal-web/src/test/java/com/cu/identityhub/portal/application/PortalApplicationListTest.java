package com.cu.identityhub.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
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
        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        when(repository.listEnabled()).thenReturn(List.of(
                instance("identity-hub-admin", "管理端", "oidc", true),
                instance("identity-hub-portal", "用户端", "oidc", true),
                instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true),
                instance("corp-oidc", "企业 OIDC 应用", "oidc", true)));
        // 图标单项路径按 ID 取单个启用实例（缺失/禁用由查询服务返回空模拟）。
        when(repository.findEnabledByInstanceId("corp-oauth2"))
                .thenReturn(Optional.of(instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true)));
        when(repository.findEnabledByInstanceId("corp-oidc"))
                .thenReturn(Optional.of(instance("corp-oidc", "企业 OIDC 应用", "oidc", true)));

        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        ApplicationPlugin oauth2Plugin = mock(ApplicationPlugin.class);
        when(oauth2Plugin.displayName()).thenReturn("OAuth2");
        ApplicationPlugin oidcPlugin = mock(ApplicationPlugin.class);
        when(oidcPlugin.displayName()).thenReturn("OIDC");
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(oauth2Plugin));
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(oidcPlugin));

        ApplicationAccessDecisionService decisionService = mock(ApplicationAccessDecisionService.class);
        when(decisionService.evaluateAll(org.mockito.ArgumentMatchers.anyList(), eq("E0002")))
                .thenReturn(Map.of("corp-oauth2", true, "corp-oidc", false));
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(true);
        when(decisionService.canAccess("corp-oidc", "E0002")).thenReturn(false);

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
    void listExcludesSystemAndUnauthorizedApplications() {
        assertThat(service.listApplications("E0002"))
                .extracting(app -> app.applicationPluginInstanceId())
                .containsExactly("corp-oauth2");
        assertThat(service.listApplications("E0002").get(0).pluginDisplayName()).isEqualTo("OAuth2");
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
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("企业 OAuth 应用"))
                .andExpect(jsonPath("$.data[0].pluginDisplayName").value("OAuth2"));
    }

    @Test
    void iconStreamForAuthorizedApplication() throws Exception {
        FileStorageService fileStorageService = mock(FileStorageService.class);
        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        ApplicationPluginInstanceBo withIcon = instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true);
        withIcon.setIconFileId(777L);
        when(repository.findEnabledByInstanceId("corp-oauth2")).thenReturn(Optional.of(withIcon));
        ApplicationAccessDecisionService decisionService = mock(ApplicationAccessDecisionService.class);
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(true);
        StoredFileView metadata = new StoredFileView(777L, "icon.png", "image/png", 3L,
                "iconsha", "application-icon", 9L, "local", 1L);
        when(fileStorageService.getMetadata(777L)).thenReturn(Optional.of(metadata));
        org.mockito.Mockito.doAnswer(invocation -> {
            FileStreamConsumer consumer = invocation.getArgument(1);
            consumer.accept(metadata, new java.io.ByteArrayInputStream(new byte[]{1, 2, 3}));
            return null;
        }).when(fileStorageService).read(eq(777L), org.mockito.ArgumentMatchers.any(FileStreamConsumer.class));
        PortalApplicationService iconService = new PortalApplicationService(
                repository, mock(ApplicationPluginRegistry.class), decisionService, fileStorageService);

        MockMvc iconMvc = MockMvcBuilders.standaloneSetup(new PortalApplicationController(iconService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
        var result = iconMvc.perform(get("/api/portal/v1/applications/corp-oauth2/icon")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andReturn();
        iconMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("ETag", "\"iconsha\""))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().bytes(new byte[]{1, 2, 3}));
        // 图标走单项路径：只按 ID 查一次实例、只做一次单项准入判定，不触全量列表与批量判定。
        verify(repository, times(1)).findEnabledByInstanceId("corp-oauth2");
        verify(repository, never()).listEnabled();
        verify(decisionService, times(1)).canAccess("corp-oauth2", "E0002");
        verify(decisionService, never()).evaluateAll(
                org.mockito.ArgumentMatchers.anyList(), eq("E0002"));
    }

    @Test
    void iconForUnauthorizedOrMissingIconReturnsNotFound() throws Exception {
        // corp-oidc 在准入判定中为 false；corp-oauth2 已授权但未配置图标，两者统一 404。
        mvc().perform(get("/api/portal/v1/applications/corp-oidc/icon")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
        mvc().perform(get("/api/portal/v1/applications/corp-oauth2/icon")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test
    void iconFallsBackToPluginDefaultForAuthorizedWithoutCustom() throws Exception {
        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        when(repository.findEnabledByInstanceId("corp-oauth2")).thenReturn(
                Optional.of(instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true)));
        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(oauth2PluginStub()));
        ApplicationAccessDecisionService decisionService = mock(ApplicationAccessDecisionService.class);
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(true);
        PortalApplicationService fallbackService = new PortalApplicationService(
                repository, pluginRegistry, decisionService, mock(FileStorageService.class));
        MockMvc fallbackMvc = MockMvcBuilders.standaloneSetup(new PortalApplicationController(fallbackService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
        byte[] expected = resourceBytes("META-INF/application-plugin/oauth2/default-icon.png");

        var result = fallbackMvc.perform(get("/api/portal/v1/applications/corp-oauth2/icon")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andReturn();
        fallbackMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(expected));
    }

    @Test
    void iconForUnauthorizedReturnsNotFoundEvenWhenPluginDefaultExists() throws Exception {
        // corp-oauth2 在默认夹具的准入判定中为 true，这里改判 false：即便所属插件带默认图也不得泄漏。
        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        when(repository.findEnabledByInstanceId("corp-oauth2")).thenReturn(
                Optional.of(instance("corp-oauth2", "企业 OAuth 应用", "oauth2", true)));
        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(oauth2PluginStub()));
        ApplicationAccessDecisionService decisionService = mock(ApplicationAccessDecisionService.class);
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(false);
        PortalApplicationService deniedService = new PortalApplicationService(
                repository, pluginRegistry, decisionService, mock(FileStorageService.class));
        MockMvc deniedMvc = MockMvcBuilders.standaloneSetup(new PortalApplicationController(deniedService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();

        deniedMvc.perform(get("/api/portal/v1/applications/corp-oauth2/icon")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new PortalApplicationController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
    }

    private byte[] resourceBytes(String location) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + location)) {
            assertThat(input).as(location).isNotNull();
            return input.readAllBytes();
        }
    }

    /** OAuth2 插件替身：默认图位置指向真实 JAR 资源。 */
    private ApplicationPlugin oauth2PluginStub() {
        return new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "oauth2";
            }

            @Override
            public String displayName() {
                return "OAuth2";
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                return new ParsedAuthorizationRequest("/callback", "GET", List.of());
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                return new CrossSiteRedirectDirective(null, null, List.of(), List.of());
            }

            @Override
            public String defaultIconLocation() {
                return "META-INF/application-plugin/oauth2/default-icon.png";
            }
        };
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
