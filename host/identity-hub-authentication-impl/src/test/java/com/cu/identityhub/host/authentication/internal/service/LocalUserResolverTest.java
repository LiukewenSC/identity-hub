package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证协议主体到本地用户字段的白名单映射。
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
        UserView admin = account(1L, "E0001", "admin");
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(admin));
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(userDirectory.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(userDirectory.findByPhone("13800000001")).thenReturn(Optional.of(admin));

        assertThat(resolver.resolve("E0001", "employeeNo").getEmployeeNo()).isEqualTo("E0001");
        assertThat(resolver.resolve("admin", "username").getEmployeeNo()).isEqualTo("E0001");
        assertThat(resolver.resolve("admin@example.com", "email").getEmployeeNo()).isEqualTo("E0001");
        assertThat(resolver.resolve("13800000001", "phone").getEmployeeNo()).isEqualTo("E0001");
    }

    @Test
    void rejectsLegacyUuidAndIdMapping() {
        assertThatThrownBy(() -> resolver.resolve("usr_admin_001", "uuid"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG.code());
        assertThatThrownBy(() -> resolver.resolve("1", "id"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG.code());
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
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(AuthenticationPluginErrors.AUTHENTICATION_FAILED.code());
    }

    @Test
    void rejectsUnknownFieldWithoutQuery() {
        assertThatThrownBy(() -> resolver.resolve("admin", "password_hash"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG.code());
        verify(userDirectory, never()).findByUsername("admin");
    }

    private UserView account(long id, String employeeNo, String username) {
        return new UserView(id, employeeNo, username, username, null, null, true, false, false, null);
    }

    private AuthenticationPluginInstanceBo instance(String id, String userFieldMapping) {
        AuthenticationPluginInstanceBo instance = new AuthenticationPluginInstanceBo();
        instance.setAuthenticationPluginInstanceId(id);
        instance.setUserFieldMapping(userFieldMapping);
        return instance;
    }

    private AuthenticationPluginInstanceView instanceView(String id) {
        return new AuthenticationPluginInstanceView(id, "system_plugin_password", "Password Login", null);
    }
}
