package com.cu.identityhub.admin.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.admin.application.ApplicationPluginInstanceAdminController;
import com.cu.identityhub.admin.application.ApplicationPluginInstanceAdminService;
import com.cu.identityhub.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.authentication.AuthenticationSourceAdminController;
import com.cu.identityhub.admin.authentication.AuthenticationSourceAdminService;
import com.cu.identityhub.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.ApplicationIconBizType;
import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.domain.AuthenticationIconBizType;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserAvatarBizType;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;

/**
 * 验证管理端用户头像与应用图标的上传绑定、取流响应头和未登录拒绝。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AdminFileControllerTest {

    /** 用户管理模拟。 */
    private UserManagement userManagement;

    /** 应用实例管理模拟。 */
    private ApplicationInstanceManagementService applicationManagement;

    /** 文件服务模拟。 */
    private FileStorageService fileStorageService;

    /** 登录客户端模拟（会话校验）。 */
    private InternalAppLoginClient loginClient;

    /** 认证源管理模拟。 */
    private AuthenticationSourceManagementService authSourceManagement;

    /** 应用插件注册表模拟。 */
    private ApplicationPluginRegistry applicationPluginRegistry;

    /** 认证插件注册表模拟。 */
    private PluginRegistry authPluginRegistry;

    @BeforeEach
    void setUp() {
        userManagement = mock(UserManagement.class);
        applicationManagement = mock(ApplicationInstanceManagementService.class);
        fileStorageService = mock(FileStorageService.class);
        loginClient = mock(InternalAppLoginClient.class);
        authSourceManagement = mock(AuthenticationSourceManagementService.class);
        applicationPluginRegistry = mock(ApplicationPluginRegistry.class);
        when(applicationPluginRegistry.findByApplicationPluginId(anyString())).thenReturn(Optional.empty());
        authPluginRegistry = mock(PluginRegistry.class);
        when(authPluginRegistry.findByAuthenticationPluginId(anyString())).thenReturn(Optional.empty());
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0001");
        session.setName("Admin");
        session.setUserId(99L);
        when(loginClient.validateSession(eq(InternalAppEnd.ADMIN), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
    }

    @Test
    void unauthenticatedAvatarRequestIsRejected() throws Exception {
        mvc().perform(get("/api/admin/v1/users/7/avatar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void adminUploadAvatarStoresAndBindsAsAdministrator() throws Exception {
        when(fileStorageService.store(any(StoreFileCommand.class))).thenReturn(
                avatarView(555L, 99L));
        when(userManagement.bindAvatar(any(BindAvatarCommand.class)))
                .thenReturn(detailWithAvatar(555L));

        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2});
        mvc().perform(multipart("/api/admin/v1/users/7/avatar")
                        .file(file)
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatarFileId").value("555"));

        ArgumentCaptor<BindAvatarCommand> captor = ArgumentCaptor.forClass(BindAvatarCommand.class);
        verify(userManagement).bindAvatar(captor.capture());
        assertThat(captor.getValue().administrator()).isTrue();
        assertThat(captor.getValue().userId()).isEqualTo(7L);
    }

    @Test
    void adminAvatarStreamCarriesHeaders() throws Exception {
        when(userManagement.getUser(7L)).thenReturn(detailWithAvatar(555L));
        StoredFileView metadata = avatarView(555L, 7L);
        when(fileStorageService.getMetadata(555L)).thenReturn(Optional.of(metadata));
        org.mockito.Mockito.doAnswer(invocation -> {
            FileStreamConsumer consumer = invocation.getArgument(1);
            consumer.accept(metadata, new ByteArrayInputStream(new byte[]{5, 6}));
            return null;
        }).when(fileStorageService).read(eq(555L), any(FileStreamConsumer.class));

        var result = mvc().perform(get("/api/admin/v1/users/7/avatar")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andReturn();
        mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("ETag", "\"abc123\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new byte[]{5, 6}));
    }

    @Test
    void adminUploadIconStoresAndBinds() throws Exception {
        ApplicationPluginInstanceBo existing = instance("corp-app");
        when(applicationManagement.findByIdIncludingDisabled("corp-app")).thenReturn(Optional.of(existing));
        when(fileStorageService.store(any(StoreFileCommand.class))).thenReturn(iconView(777L));
        ApplicationPluginInstanceBo bound = instance("corp-app");
        bound.setIconFileId(777L);
        when(applicationManagement.setIconFileId("corp-app", 777L)).thenReturn(bound);

        MockMultipartFile file = new MockMultipartFile("file", "icon.png", "image/png", new byte[]{1});
        mvc().perform(multipart("/api/admin/v1/application-plugin-instances/corp-app/icon")
                        .file(file)
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.iconFileId").value("777"));
        verify(applicationManagement).setIconFileId("corp-app", 777L);
    }

    @Test
    void adminUploadIconToSystemApplicationIsRejectedBeforeStoring() throws Exception {
        when(applicationManagement.findByIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(instance("identity-hub-admin")));

        MockMultipartFile file = new MockMultipartFile("file", "icon.png", "image/png", new byte[]{1});
        mvc().perform(multipart("/api/admin/v1/application-plugin-instances/identity-hub-admin/icon")
                        .file(file)
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYSTEM_APPLICATION_PROTECTED"));
        // 系统应用在落盘前拦截：不应产生无人引用的孤儿文件。
        verify(fileStorageService, never()).store(any(StoreFileCommand.class));
    }

    @Test
    void adminIconWithoutIconReturnsNotFound() throws Exception {
        when(applicationManagement.findByIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app")));

        mvc().perform(get("/api/admin/v1/application-plugin-instances/corp-app/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test
    void adminClearIconDelegatesToDomainService() throws Exception {
        ApplicationPluginInstanceBo cleared = instance("corp-app");
        when(applicationManagement.setIconFileId("corp-app", null)).thenReturn(cleared);

        mvc().perform(delete("/api/admin/v1/application-plugin-instances/corp-app/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.iconFileId").doesNotExist());
        verify(applicationManagement).setIconFileId("corp-app", null);
    }

    @Test
    void adminUploadAuthSourceIconStoresAndBinds() throws Exception {
        when(authSourceManagement.findByIdIncludingDisabled("corp-oidc"))
                .thenReturn(Optional.of(authInstance("corp-oidc")));
        when(fileStorageService.store(any(StoreFileCommand.class))).thenReturn(authIconView(888L));
        AuthenticationPluginInstanceBo bound = authInstance("corp-oidc");
        bound.setIconFileId(888L);
        when(authSourceManagement.setIconFileId("corp-oidc", 888L)).thenReturn(bound);

        MockMultipartFile file = new MockMultipartFile("file", "icon.png", "image/png", new byte[]{1});
        mvc().perform(multipart("/api/admin/v1/authentication-sources/corp-oidc/icon")
                        .file(file)
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.iconFileId").value("888"));
        ArgumentCaptor<StoreFileCommand> captor = ArgumentCaptor.forClass(StoreFileCommand.class);
        verify(fileStorageService).store(captor.capture());
        assertThat(captor.getValue().bizType()).isEqualTo(AuthenticationIconBizType.AUTHENTICATION_ICON);
        verify(authSourceManagement).setIconFileId("corp-oidc", 888L);
    }

    @Test
    void adminClearAuthSourceIconDelegatesToDomainService() throws Exception {
        when(authSourceManagement.setIconFileId("corp-oidc", null))
                .thenReturn(authInstance("corp-oidc"));

        mvc().perform(delete("/api/admin/v1/authentication-sources/corp-oidc/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.iconFileId").doesNotExist());
        verify(authSourceManagement).setIconFileId("corp-oidc", null);
    }

    @Test
    void adminAuthSourceIconFallsBackToPluginDefault() throws Exception {
        when(authSourceManagement.findByIdIncludingDisabled("corp-password"))
                .thenReturn(Optional.of(authInstance("corp-password")));
        when(authPluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(authPluginStub()));
        byte[] expected = resourceBytes(
                "META-INF/authentication-plugin/system_plugin_password/default-icon.png");

        var result = mvc().perform(get("/api/admin/v1/authentication-sources/corp-password/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andReturn();
        mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(expected));
    }

    @Test
    void adminAuthSourceIconCustomPreferredOverPluginDefault() throws Exception {
        AuthenticationPluginInstanceBo existing = authInstance("corp-password");
        existing.setIconFileId(999L);
        when(authSourceManagement.findByIdIncludingDisabled("corp-password"))
                .thenReturn(Optional.of(existing));
        StoredFileView metadata = authIconView(999L);
        when(fileStorageService.getMetadata(999L)).thenReturn(Optional.of(metadata));
        org.mockito.Mockito.doAnswer(invocation -> {
            FileStreamConsumer consumer = invocation.getArgument(1);
            consumer.accept(metadata, new ByteArrayInputStream(new byte[]{9, 9}));
            return null;
        }).when(fileStorageService).read(eq(999L), any(FileStreamConsumer.class));
        when(authPluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(authPluginStub()));

        var result = mvc().perform(get("/api/admin/v1/authentication-sources/corp-password/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andReturn();
        mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[]{9, 9}));
        verify(fileStorageService).read(eq(999L), any(FileStreamConsumer.class));
    }

    @Test
    void adminAuthSourceIconWithoutCustomOrDefaultReturnsNotFound() throws Exception {
        when(authSourceManagement.findByIdIncludingDisabled("corp-oidc"))
                .thenReturn(Optional.of(authInstance("corp-oidc")));

        mvc().perform(get("/api/admin/v1/authentication-sources/corp-oidc/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test
    void unauthenticatedAuthSourceIconRequestIsRejected() throws Exception {
        mvc().perform(get("/api/admin/v1/authentication-sources/corp-oidc/icon"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
    }

    @Test
    void adminAppIconFallsBackToPluginDefault() throws Exception {
        when(applicationManagement.findByIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app")));
        when(applicationPluginRegistry.findByApplicationPluginId("oauth2"))
                .thenReturn(Optional.of(appPluginStub()));
        byte[] expected = resourceBytes("META-INF/application-plugin/oauth2/default-icon.png");

        var result = mvc().perform(get("/api/admin/v1/application-plugin-instances/corp-app/icon")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andReturn();
        mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(expected));
    }

    private MockMvc mvc() {
        UserAdminService userService = new UserAdminService(
                userManagement, mock(LoginSessionStore.class), mock(RoleService.class),
                mock(LoginFailureService.class), fileStorageService);
        ApplicationPluginRegistry pluginRegistry = applicationPluginRegistry;
        ApplicationPluginConfigSchemaCatalog catalog = mock(ApplicationPluginConfigSchemaCatalog.class);
        PluginConfigSchemaDescriptor descriptor = mock(PluginConfigSchemaDescriptor.class);
        when(descriptor.isAvailable()).thenReturn(false);
        when(catalog.find(anyString())).thenReturn(descriptor);
        ApplicationPluginInstanceAdminService applicationService = new ApplicationPluginInstanceAdminService(
                applicationManagement, pluginRegistry, catalog,
                mock(PluginConfigAttributesCodec.class), fileStorageService);
        PluginConfigSchemaCatalog authCatalog = mock(PluginConfigSchemaCatalog.class);
        com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor authDescriptor =
                mock(com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor.class);
        when(authDescriptor.isAvailable()).thenReturn(false);
        when(authCatalog.find(anyString())).thenReturn(authDescriptor);
        AuthenticationSourceAdminService authService = new AuthenticationSourceAdminService(
                authSourceManagement, authPluginRegistry, authCatalog,
                mock(PluginConfigAttributesCodec.class), fileStorageService);
        return MockMvcBuilders.standaloneSetup(
                        new UserAdminController(userService),
                        new ApplicationPluginInstanceAdminController(applicationService),
                        new AuthenticationSourceAdminController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new AdminSessionFilter(loginClient))
                .build();
    }

    private StoredFileView avatarView(long fileId, long uploadedBy) {
        return new StoredFileView(fileId, "a.png", "image/png", 2L,
                "abc123", UserAvatarBizType.USER_AVATAR, uploadedBy, "local", 1L);
    }

    private StoredFileView iconView(long fileId) {
        return new StoredFileView(fileId, "icon.png", "image/png", 1L,
                "def456", ApplicationIconBizType.APPLICATION_ICON, 99L, "local", 1L);
    }

    private UserDetail detailWithAvatar(long avatarFileId) {
        return new UserDetail(7L, "E0002", "user2", "User Two", null, "User Two",
                null, null, null, true, false, false, List.of(), false, true,
                null, null, 1L, 1L, avatarFileId, java.util.Map.of());
    }

    private StoredFileView authIconView(long fileId) {
        return new StoredFileView(fileId, "icon.png", "image/png", 1L,
                "auth888", AuthenticationIconBizType.AUTHENTICATION_ICON, 99L, "local", 1L);
    }

    private byte[] resourceBytes(String location) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + location)) {
            assertThat(input).as(location).isNotNull();
            return input.readAllBytes();
        }
    }

    /** 认证插件替身：默认图位置指向密码插件的真实 JAR 资源。 */
    private AuthenticationPlugin authPluginStub() {
        return new AuthenticationPlugin() {
            @Override
            public String authenticationPluginId() {
                return "system_plugin_password";
            }

            @Override
            public String displayName() {
                return "Password";
            }

            @Override
            public AuthType authType() {
                return AuthType.INLINE;
            }

            @Override
            public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
                return "";
            }

            @Override
            public String defaultIconLocation() {
                return "META-INF/authentication-plugin/system_plugin_password/default-icon.png";
            }
        };
    }

    /** 应用插件替身：默认图位置指向 OAuth2 插件的真实 JAR 资源。 */
    private ApplicationPlugin appPluginStub() {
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
                    ApplicationPluginInstanceView application, java.util.Map<String, String> parameters) {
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

    private AuthenticationPluginInstanceBo authInstance(String instanceId) {
        AuthenticationPluginInstanceBo bo = new AuthenticationPluginInstanceBo();
        bo.setAuthenticationPluginInstanceId(instanceId);
        bo.setAuthenticationPluginId("system_plugin_password");
        bo.setName("Corp");
        bo.setSecurityLevel(5);
        bo.setEnabled(true);
        bo.setDisplayOrder(1);
        bo.setAuthPluginAttributes("{}");
        bo.setUserFieldMapping("username");
        return bo;
    }

    private ApplicationPluginInstanceBo instance(String instanceId) {
        ApplicationPluginInstanceBo bo = new ApplicationPluginInstanceBo();
        bo.setApplicationPluginInstanceId(instanceId);
        bo.setApplicationPluginId("oauth2");
        bo.setApplicationPluginInstanceKey(instanceId);
        bo.setName("Corp");
        bo.setEnabled(true);
        bo.setApplicationPluginAttributes("{}");
        return bo;
    }
}
