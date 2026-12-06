package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证协议主体到本地账号字段的白名单映射。
 *
 * @author kewen
 * @since 2026-12-05
 */
class LocalUserResolverTest {

    private final UserDirectory userDirectory = mock(UserDirectory.class);
    private final AuthenticationPluginInstanceRepository instanceRepository =
            mock(AuthenticationPluginInstanceRepository.class);
    private final LocalUserResolver resolver = new LocalUserResolver(userDirectory, instanceRepository);

    @Test
    void mapsAllWhitelistedFields() {
        UserAccountView admin = account("usr_admin_001", "admin");
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(userDirectory.findByUuid("usr_admin_001")).thenReturn(Optional.of(admin));
        when(userDirectory.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(userDirectory.findByPhone("13800000001")).thenReturn(Optional.of(admin));

        assertThat(resolver.resolve("admin", "username").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("usr_admin_001", "uuid").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("usr_admin_001", "id").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("admin@example.com", "email").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("13800000001", "phone").getUuid()).isEqualTo("usr_admin_001");
    }

    @Test
    void interfaceResolveReturnsEmptyWhenLocalAccountIsMissing() {
        when(instanceRepository.findByAuthenticationPluginInstanceId("password"))
                .thenReturn(Optional.of(instance("password", "username")));
        when(userDirectory.findByUsername("missing")).thenReturn(Optional.empty());

        assertThat(resolver.resolve(instanceView("password"), "missing")).isEmpty();
    }

    @Test
    void rejectsUnmappedLocalAccount() {
        when(userDirectory.findByUsername("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve("missing", "username"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AUTHENTICATION_FAILED);
    }

    @Test
    void rejectsUnknownFieldWithoutQuery() {
        assertThatThrownBy(() -> resolver.resolve("admin", "password_hash"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
        verify(userDirectory, never()).findByUsername("admin");
    }

    private UserAccountView account(String uuid, String username) {
        return new UserAccountView(uuid, username, username, null, null, true, false, false);
    }

    private AuthenticationPluginInstance instance(String id, String userFieldMapping) {
        AuthenticationPluginInstance instance = new AuthenticationPluginInstance();
        instance.setAuthenticationPluginInstanceId(id);
        instance.setUserFieldMapping(userFieldMapping);
        return instance;
    }

    private AuthenticationPluginInstanceView instanceView(String id) {
        return new AuthenticationPluginInstanceView(id, "system_plugin_password", "Password Login", null);
    }
}
