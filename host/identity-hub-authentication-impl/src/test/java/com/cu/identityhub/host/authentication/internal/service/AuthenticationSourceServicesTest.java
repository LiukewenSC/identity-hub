package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.CreateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.UpdateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.domain.AuthenticationIconBizType;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证源管理服务与回调适配器单测：域规则下沉后在此覆盖，适配器只做类型映射。
 *
 * @author kewen
 * @since 2026-12-11
 */
class AuthenticationSourceServicesTest {

    private final AuthenticationPluginInstanceRepository repository =
            mock(AuthenticationPluginInstanceRepository.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final DefaultAuthenticationSourceManagementService management =
            new DefaultAuthenticationSourceManagementService(repository, fileStorageService);

    @Test
    void createRejectsDuplicateInstanceId() {
        when(repository.existsByInstanceId("corp-oidc")).thenReturn(true);
        assertThatThrownBy(() -> management.create(
                new CreateAuthenticationSourceCommand("corp-oidc", "system_plugin_oidc", "Corp",
                        5, 1, true, "username", "{}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ALREADY_EXISTS");
    }

    @Test
    void createRejectsUnsupportedUserFieldMapping() {
        assertThatThrownBy(() -> management.create(
                new CreateAuthenticationSourceCommand("corp-oidc", "system_plugin_oidc", "Corp",
                        5, 1, true, "phoneNumber", "{}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("UNSUPPORTED");
    }

    @Test
    void updateRejectsImmutablePluginId() {
        when(repository.findByAuthenticationPluginInstanceId("corp-oidc"))
                .thenReturn(Optional.of(instance("corp-oidc", "system_plugin_oidc")));
        assertThatThrownBy(() -> management.update("corp-oidc",
                new UpdateAuthenticationSourceCommand(null, "system_plugin_saml", null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("IMMUTABLE");
    }

    @Test
    void setIconFileIdValidatesAndClearDeletesOldFile() {
        AuthenticationPluginInstanceBo existing = instance("corp-oidc", "system_plugin_oidc");
        when(repository.findByAuthenticationPluginInstanceId("corp-oidc"))
                .thenReturn(Optional.of(existing));
        when(fileStorageService.getMetadata(55L)).thenReturn(Optional.of(iconView(55L)));

        AuthenticationPluginInstanceBo bound = management.setIconFileId("corp-oidc", 55L);
        assertThat(bound.getIconFileId()).isEqualTo(55L);
        verify(repository).updateIconFileId("corp-oidc", 55L);

        management.setIconFileId("corp-oidc", null);
        verify(repository).updateIconFileId("corp-oidc", null);
        verify(fileStorageService).delete(55L);
    }

    @Test
    void setIconFileIdRejectsWrongBizTypeAndMissingFile() {
        when(repository.findByAuthenticationPluginInstanceId("corp-oidc"))
                .thenReturn(Optional.of(instance("corp-oidc", "system_plugin_oidc")));
        when(fileStorageService.getMetadata(56L)).thenReturn(Optional.of(avatarView(56L)));
        assertThatThrownBy(() -> management.setIconFileId("corp-oidc", 56L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ICON_FILE_INVALID"));
        verify(repository, never()).updateIconFileId(any(), any());

        when(fileStorageService.getMetadata(57L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> management.setIconFileId("corp-oidc", 57L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ICON_FILE_INVALID"));
        verify(repository, never()).updateIconFileId(any(), any());
    }

    @Test
    void lookupAdapterMapsUserViewWithoutPasswordMaterial() {
        UserDirectory userDirectory = mock(UserDirectory.class);
        UserView user = new UserView(10L, "E0001", "user1", "User One",
                "u@example.com", "13800000000", true, false, false, null);
        when(userDirectory.findByEmail("u@example.com")).thenReturn(Optional.of(user));
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
        when(userDirectory.findById(999L)).thenReturn(Optional.empty());
        com.cu.identityhub.host.userdirectory.LoginFailureService failureService =
                mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class);
        when(failureService.isTemporarilyLocked(10L)).thenReturn(true);
        LocalAccountLookupAdapter adapter = new LocalAccountLookupAdapter(userDirectory, failureService);
        assertThat(adapter.findByEmail("u@example.com"))
                .get()
                .satisfies(view -> {
                    assertThat(view.userId()).isEqualTo(10L);
                    assertThat(view.employeeNo()).isEqualTo("E0001");
                    assertThat(view.enabled()).isTrue();
                    assertThat(view.temporarilyLocked()).isTrue();
                });
        // 第二步按预期身份取绑定地址依赖这个映射：按 ID 命中必须带回手机号与邮箱且不含口令材料。
        assertThat(adapter.findById(10L))
                .get()
                .satisfies(view -> {
                    assertThat(view.userId()).isEqualTo(10L);
                    assertThat(view.phone()).isEqualTo("13800000000");
                    assertThat(view.email()).isEqualTo("u@example.com");
                });
        assertThat(adapter.findById(999L)).isEmpty();
        assertThat(adapter.findByUsername("missing")).isEmpty();
    }

    @Test
    void failureRecorderAdapterForwardsAndSwallowsExceptions() {
        com.cu.identityhub.host.userdirectory.LoginFailureService failureService =
                mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class);
        AuthenticationFailureRecorderAdapter adapter = new AuthenticationFailureRecorderAdapter(failureService, null);

        adapter.recordFailure(42L);
        org.mockito.Mockito.verify(failureService).recordFailure(42L);

        org.mockito.Mockito.doThrow(new IllegalStateException("cache down"))
                .when(failureService).recordFailure(43L);
        adapter.recordFailure(43L);
    }

    @Test
    void passwordVerifierAdapterMapsAllOutcomes() {
        PasswordCredentialManager manager = mock(PasswordCredentialManager.class);
        when(manager.verifyPassword(1L, "ok")).thenReturn(PasswordVerificationResult.MATCHED);
        when(manager.verifyPassword(1L, "bad")).thenReturn(PasswordVerificationResult.MISMATCHED);
        when(manager.verifyPassword(2L, "ok")).thenReturn(PasswordVerificationResult.CREDENTIAL_UNAVAILABLE);
        when(manager.verifyPassword(3L, "ok")).thenReturn(PasswordVerificationResult.PASSWORD_EXPIRED);
        PasswordVerifierAdapter adapter = new PasswordVerifierAdapter(manager);
        assertThat(adapter.verify(1L, "ok")).isEqualTo(PasswordVerificationOutcome.MATCHED);
        assertThat(adapter.verify(1L, "bad")).isEqualTo(PasswordVerificationOutcome.MISMATCHED);
        assertThat(adapter.verify(2L, "ok")).isEqualTo(PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE);
        assertThat(adapter.verify(3L, "ok")).isEqualTo(PasswordVerificationOutcome.PASSWORD_EXPIRED);
    }

    private StoredFileView iconView(long fileId) {
        return new StoredFileView(fileId, "icon.png", "image/png", 10L,
                "0".repeat(64), AuthenticationIconBizType.AUTHENTICATION_ICON, 9L, "local", 1L);
    }

    private StoredFileView avatarView(long fileId) {
        return new StoredFileView(fileId, "a.png", "image/png", 10L,
                "0".repeat(64), "user-avatar", 9L, "local", 1L);
    }

    private AuthenticationPluginInstanceBo instance(String instanceId, String pluginId) {
        AuthenticationPluginInstanceBo bo = new AuthenticationPluginInstanceBo();
        bo.setAuthenticationPluginInstanceId(instanceId);
        bo.setAuthenticationPluginId(pluginId);
        bo.setName("Corp");
        bo.setSecurityLevel(5);
        bo.setEnabled(true);
        bo.setDisplayOrder(1);
        bo.setAuthPluginAttributes("{}");
        bo.setUserFieldMapping("username");
        return bo;
    }
}
