package com.example.logindemo.service.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.model.ExternalIdentity;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.ExternalIdentityRepository;
import com.example.logindemo.repository.UdAccountRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证外部身份显式绑定解析与未绑定拒绝。
 *
 * @author kewen
 * @since 2026-12-05
 */
class ExternalIdentityResolverTest {

    private final ExternalIdentityRepository identityRepository = mock(ExternalIdentityRepository.class);
    private final UdAccountRepository accountRepository = mock(UdAccountRepository.class);
    private final ExternalIdentityResolver resolver = new ExternalIdentityResolver(
            identityRepository, accountRepository);

    @Test
    void resolvesBoundIdentityToLocalAccount() {
        ExternalIdentity identity = new ExternalIdentity();
        identity.setUserUuid("usr_admin_001");
        UdAccount account = new UdAccount();
        account.setUuid("usr_admin_001");
        account.setUsername("admin");
        when(identityRepository.findByAuthIdAndIssuerAndSub(
                "system_plugin_oidc", "http://localhost:9010", "admin"))
                .thenReturn(Optional.of(identity));
        when(accountRepository.findByUuid("usr_admin_001")).thenReturn(Optional.of(account));

        assertThat(resolver.resolve("system_plugin_oidc", "http://localhost:9010", "admin"))
                .isSameAs(account);
    }

    @Test
    void rejectsUnboundIdentityEvenWhenUsernameMatchesLocalAccount() {
        when(identityRepository.findByAuthIdAndIssuerAndSub(
                "system_plugin_oidc", "http://localhost:9011", "admin"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve(
                "system_plugin_oidc", "http://localhost:9011", "admin"))
                .isInstanceOf(BusinessException.class);
    }
}
