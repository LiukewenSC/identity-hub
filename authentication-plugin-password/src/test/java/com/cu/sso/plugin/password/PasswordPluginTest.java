package com.cu.sso.plugin.password;

import com.cu.sso.core.exception.ErrorCategory;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.PasswordCredentialStore;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证密码插件自行完成用户查询、账号状态判断、凭据状态判断与密码比对。
 *
 * @author kewen
 * @since 2026-12-05
 */
class PasswordPluginTest {

    private static final long USER_ID = 1L;

    private static final String EMPLOYEE_NO = "E0001";

    private static final PasswordEncoder ENCODER = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    private static final String ADMIN_HASH = ENCODER.encode("admin123");

    private final UserDirectory userDirectory = mock(UserDirectory.class);

    private final PasswordCredentialStore credentialStore = mock(PasswordCredentialStore.class);

    private final PasswordPlugin plugin = new PasswordPlugin(
            userDirectory, credentialStore, ENCODER);

    @Test
    void authenticatesWhenUserIsActiveAndPasswordMatches() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(credentialStore.findByUserId(USER_ID))
                .thenReturn(Optional.of(new PasswordCredential(USER_ID, ADMIN_HASH, true)));

        AuthResult result = plugin.authenticate(request("admin", "admin123"), traceView());

        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getUserId()).isEqualTo(USER_ID);
        assertThat(result.getEmployeeNo()).isEqualTo(EMPLOYEE_NO);
        assertThat(result.getDisplayName()).isEqualTo("Administrator");
        assertThat(result.getTraceId()).isNull();
    }

    @Test
    void rejectsWrongPassword() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(credentialStore.findByUserId(USER_ID))
                .thenReturn(Optional.of(new PasswordCredential(USER_ID, ADMIN_HASH, true)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "wrong"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_ERROR_PASSWORD");
        assertThat(error.getCategory()).isEqualTo(ErrorCategory.AUTHENTICATION);
    }

    @Test
    void rejectsMissingUser() {
        when(userDirectory.findByUsername("missing")).thenReturn(Optional.empty());

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("missing", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_NOT_FOUND");
        verifyNoInteractions(credentialStore);
    }

    @Test
    void rejectsLockedAccountWithoutReadingCredential() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, true, false)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_LOCKED");
        verify(credentialStore, never()).findByUserId(USER_ID);
    }

    @Test
    void rejectsDisabledAccount() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(false, false, false)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_NOT_ENABLED");
    }

    @Test
    void rejectsArchivedAccount() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, false, true)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_ARCHIVED");
    }

    @Test
    void rejectsMissingCredential() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(credentialStore.findByUserId(USER_ID)).thenReturn(Optional.empty());

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_CREDENTIAL_DISABLED");
    }

    @Test
    void rejectsDisabledCredential() {
        when(userDirectory.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(credentialStore.findByUserId(USER_ID))
                .thenReturn(Optional.of(new PasswordCredential(USER_ID, ADMIN_HASH, false)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_CREDENTIAL_DISABLED");
    }

    @Test
    void exposesInlineEntryPoint() {
        assertThat(plugin.authenticationPluginId()).isEqualTo(PasswordPlugin.SYSTEM_PLUGIN_PASSWORD);
        assertThat(plugin.authType()).isEqualTo(AuthType.INLINE);
        assertThat(plugin.supportFirstAuth()).isTrue();
        assertThat(plugin.supportSecondAuth()).isFalse();
        assertThat(plugin.buildAuthUrl(instanceView(), "trace-1", null)).isEqualTo(
                "/frontend/login/#/password?traceId=trace-1&authenticationPluginInstanceId=password");
    }

    private UserView account(boolean enabled, boolean locked, boolean archived) {
        return new UserView(USER_ID, EMPLOYEE_NO, "admin", "Administrator",
                "admin@example.com", "13800000001", enabled, locked, archived);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("password", PasswordPlugin.SYSTEM_PLUGIN_PASSWORD, "Password Login", null);
    }

    private AuthRequest request(String username, String password) {
        return new AuthRequest("trace-1", instanceView(), username, password);
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "password",
                null, 0L, Long.MAX_VALUE);
    }
}
