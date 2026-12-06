package com.cu.sso.server.service.impl;

import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.UdAccount;
import com.cu.sso.server.repository.UdAccountRepository;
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

    private final UdAccountRepository repository = mock(UdAccountRepository.class);
    private final com.cu.sso.server.repository.AuthenticationPluginInstanceRepository instanceRepository =
            mock(com.cu.sso.server.repository.AuthenticationPluginInstanceRepository.class);
    private final LocalUserResolver resolver = new LocalUserResolver(repository, instanceRepository);

    @Test
    void mapsAllWhitelistedFields() {
        when(repository.findByUsername("admin")).thenReturn(Optional.of(account("usr_admin_001", "admin")));
        when(repository.findByUuid("usr_admin_001")).thenReturn(Optional.of(account("usr_admin_001", "admin")));
        when(repository.findByEmail("admin@example.com")).thenReturn(Optional.of(account("usr_admin_001", "admin")));
        when(repository.findByPhone("13800000001")).thenReturn(Optional.of(account("usr_admin_001", "admin")));

        assertThat(resolver.resolve("admin", "username").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("usr_admin_001", "uuid").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("usr_admin_001", "id").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("admin@example.com", "email").getUuid()).isEqualTo("usr_admin_001");
        assertThat(resolver.resolve("13800000001", "phone").getUuid()).isEqualTo("usr_admin_001");
    }

    @Test
    void rejectsUnmappedLocalAccount() {
        when(repository.findByUsername("missing")).thenReturn(Optional.empty());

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
        verify(repository, never()).findByUsername("admin");
    }

    private UdAccount account(String uuid, String username) {
        UdAccount account = new UdAccount();
        account.setUuid(uuid);
        account.setUsername(username);
        return account;
    }
}
