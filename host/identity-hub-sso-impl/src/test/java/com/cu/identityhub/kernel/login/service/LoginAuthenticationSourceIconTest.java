package com.cu.identityhub.kernel.login.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.core.image.ImageContentSniffer;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.host.authentication.domain.AuthenticationIconBizType;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.kernel.application.service.ApplicationSessionViewFactory;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.api.LoginAuthController;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import java.io.ByteArrayInputStream;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

/**
 * 公开登录面认证源图标解析测试：自定义优先、插件默认兜底、禁用与缺失统一为空，
 * 且图片端点具备 ETag 条件请求与 404 语义。
 *
 * @author kewen
 * @since 2026-12-16
 */
class LoginAuthenticationSourceIconTest {

    private final AuthenticationSourceQueryService instanceQueryService =
            mock(AuthenticationSourceQueryService.class);
    private final PluginRegistry pluginRegistry = mock(PluginRegistry.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);

    private LoginServiceImpl loginService;

    @BeforeEach
    void setUp() {
        loginService = new LoginServiceImpl(
                mock(LoginStateStore.class),
                mock(AuthTraceStore.class),
                mock(LoginSessionStore.class),
                mock(ApplicationPluginRegistry.class),
                mock(UserDirectory.class),
                mock(ApplicationRegistry.class),
                mock(ApplicationSessionViewFactory.class),
                instanceQueryService,
                pluginRegistry,
                mock(SpCodeCipher.class),
                new SessionCookieManager(),
                mock(LoginStateBindingService.class),
                new ObjectMapper(),
                mock(AppProperties.class),
                mock(ApplicationAccessDecisionService.class),
                mock(ApplicationInstanceQueryService.class),
                mock(LoginFailureService.class),
                mock(AuditRecorder.class),
                fileStorageService);
    }

    @Test
    void returnsCustomIconWhenPresent() throws Exception {
        AuthenticationPluginInstanceBo instance = instance("password", true, 55L);
        when(instanceQueryService.findByIdIncludingDisabled("password")).thenReturn(Optional.of(instance));
        StoredFileView metadata = new StoredFileView(55L, "icon.png", "image/png", 2L,
                "customsha", AuthenticationIconBizType.AUTHENTICATION_ICON, 9L, "local", 1L);
        when(fileStorageService.getMetadata(55L)).thenReturn(Optional.of(metadata));
        org.mockito.Mockito.doAnswer(invocation -> {
            FileStreamConsumer consumer = invocation.getArgument(1);
            consumer.accept(metadata, new ByteArrayInputStream(new byte[]{1, 2}));
            return null;
        }).when(fileStorageService).read(eq(55L), any(FileStreamConsumer.class));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(passwordPluginStub()));

        Optional<AuthenticationSourceIconResult> result =
                loginService.resolveAuthenticationSourceIcon("password");

        assertThat(result).isPresent();
        assertThat(result.get().content()).containsExactly(1, 2);
        assertThat(result.get().contentType()).isEqualTo("image/png");
        assertThat(result.get().sha256Hex()).isEqualTo("customsha");
    }

    @Test
    void fallsBackToPluginDefaultWhenNoCustomIcon() throws Exception {
        when(instanceQueryService.findByIdIncludingDisabled("password"))
                .thenReturn(Optional.of(instance("password", true, null)));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(passwordPluginStub()));
        byte[] expected = resourceBytes(
                "META-INF/authentication-plugin/system_plugin_password/default-icon.png");

        Optional<AuthenticationSourceIconResult> result =
                loginService.resolveAuthenticationSourceIcon("password");

        assertThat(result).isPresent();
        assertThat(result.get().content()).isEqualTo(expected);
        assertThat(result.get().contentType()).isEqualTo("image/png");
        assertThat(result.get().sha256Hex()).isEqualTo(ImageContentSniffer.sha256Hex(expected));
    }

    @Test
    void returnsEmptyForDisabledInstanceAndMissingPlugin() {
        when(instanceQueryService.findByIdIncludingDisabled("password"))
                .thenReturn(Optional.of(instance("password", false, null)));
        assertThat(loginService.resolveAuthenticationSourceIcon("password")).isEmpty();

        when(instanceQueryService.findByIdIncludingDisabled("password"))
                .thenReturn(Optional.of(instance("password", true, null)));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.empty());
        assertThat(loginService.resolveAuthenticationSourceIcon("password")).isEmpty();
    }

    @Test
    void returnsEmptyWhenNoCustomAndPluginHasNoDefaultResource() {
        when(instanceQueryService.findByIdIncludingDisabled("password"))
                .thenReturn(Optional.of(instance("password", true, null)));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(passwordPluginStub("META-INF/authentication-plugin/nope/default-icon.png")));

        assertThat(loginService.resolveAuthenticationSourceIcon("password")).isEmpty();
    }

    @Test
    void iconEndpointReturnsImageWithEtagAndSupportsConditionalRequest() throws Exception {
        LoginService loginServiceMock = mock(LoginService.class);
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        when(loginServiceMock.resolveAuthenticationSourceIcon("password"))
                .thenReturn(Optional.of(new AuthenticationSourceIconResult(png, "image/png", "sha1")));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                new LoginAuthController(loginServiceMock, new ObjectMapper())).build();

        mvc.perform(get("/api/open/v2.0/public/login/authentication-source-icon/password"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("ETag", "\"sha1\""))
                .andExpect(content().bytes(png));
        mvc.perform(get("/api/open/v2.0/public/login/authentication-source-icon/password")
                        .header("If-None-Match", "\"sha1\""))
                .andExpect(status().isNotModified())
                .andExpect(header().string("ETag", "\"sha1\""));
    }

    @Test
    void iconEndpointReturnsNotFoundWhenNoImage() throws Exception {
        LoginService loginServiceMock = mock(LoginService.class);
        when(loginServiceMock.resolveAuthenticationSourceIcon("missing")).thenReturn(Optional.empty());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                new LoginAuthController(loginServiceMock, new ObjectMapper())).build();

        mvc.perform(get("/api/open/v2.0/public/login/authentication-source-icon/missing"))
                .andExpect(status().isNotFound());
    }

    private AuthenticationPluginInstanceBo instance(String instanceId, boolean enabled, Long iconFileId) {
        AuthenticationPluginInstanceBo bo = new AuthenticationPluginInstanceBo();
        bo.setAuthenticationPluginInstanceId(instanceId);
        bo.setAuthenticationPluginId("system_plugin_password");
        bo.setName("Password");
        bo.setEnabled(enabled);
        bo.setIconFileId(iconFileId);
        return bo;
    }

    private byte[] resourceBytes(String location) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + location)) {
            assertThat(input).as(location).isNotNull();
            return input.readAllBytes();
        }
    }

    private AuthenticationPlugin passwordPluginStub() {
        return passwordPluginStub(
                "META-INF/authentication-plugin/system_plugin_password/default-icon.png");
    }

    private AuthenticationPlugin passwordPluginStub(String location) {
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
                return location;
            }
        };
    }
}
