package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.UpdateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.PermissionSystemService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 应用实例管理服务的域规则单测：唯一性、不可变、系统应用保护与绑定校验下沉后在此覆盖。
 *
 * @author kewen
 * @since 2026-12-11
 */
class DefaultApplicationInstanceManagementServiceTest {

    private final ApplicationPluginInstanceRepository repository = mock(ApplicationPluginInstanceRepository.class);
    private final PermissionSystemService permissionSystemService = mock(PermissionSystemService.class);
    private final ApplicationAccessGrantRepository accessGrantRepository = mock(ApplicationAccessGrantRepository.class);
    private final DefaultApplicationInstanceManagementService service =
            new DefaultApplicationInstanceManagementService(repository, permissionSystemService, accessGrantRepository);

    @Test
    void createRejectsDuplicateInstanceId() {
        when(repository.existsByApplicationPluginInstanceId("corp-app")).thenReturn(true);
        assertThatThrownBy(() -> service.create(command("corp-app", "oauth2", "client_a")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ALREADY_EXISTS");
    }

    @Test
    void createRejectsDuplicatePluginKey() {
        when(repository.existsByApplicationPluginIdAndKey("oauth2", "client_a")).thenReturn(true);
        assertThatThrownBy(() -> service.create(command("corp-app", "oauth2", "client_a")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("applicationPluginInstanceKey: ALREADY_EXISTS");
    }

    @Test
    void createRejectsInvalidInstanceId() {
        assertThatThrownBy(() -> service.create(command("Corp App!", "oauth2", "client_a")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("INVALID");
    }

    @Test
    void createChecksBindablePermissionSystem() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        service.create(new CreateApplicationInstanceCommand(
                "corp-app", "oauth2", "client_a", "Corp", true, false, "{}", 7L));
        verify(permissionSystemService).requireBindable(7L);
        verify(repository).insert(any());
    }

    @Test
    void createPersistsRequireSecondAuthFlag() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        service.create(new CreateApplicationInstanceCommand(
                "corp-app", "oauth2", "client_a", "Corp", true, true, "{}", null));
        ArgumentCaptor<ApplicationPluginInstanceBo> captor = ArgumentCaptor.forClass(ApplicationPluginInstanceBo.class);
        verify(repository).insert(captor.capture());
        assertThat(captor.getValue().isRequireSecondAuth()).isTrue();
    }

    @Test
    void updateRequireSecondAuthOnlyWhenPresent() {
        ApplicationPluginInstanceBo existing = instance("corp-app", "oauth2", "client_a", true);
        existing.setRequireSecondAuth(true);
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(existing));

        // 不携带该字段表示不变更：漏传不能静默关掉已开启应用的第二步要求。
        ApplicationPluginInstanceBo unchanged = service.update("corp-app",
                new UpdateApplicationInstanceCommand(null, null, null, null, null, null, null));
        assertThat(unchanged.isRequireSecondAuth()).isTrue();

        ApplicationPluginInstanceBo disabled = service.update("corp-app",
                new UpdateApplicationInstanceCommand(null, null, null, null, null, null, Boolean.FALSE));
        assertThat(disabled.isRequireSecondAuth()).isFalse();
    }

    @Test
    void updateRejectsImmutablePluginId() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        assertThatThrownBy(() -> service.update("corp-app",
                new UpdateApplicationInstanceCommand(null, "oidc", null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("IMMUTABLE");
    }

    @Test
    void setEnabledRejectsDisablingSystemApplication() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(instance("identity-hub-admin", "oidc", "identity-hub-admin", true)));
        assertThatThrownBy(() -> service.setEnabled("identity-hub-admin", false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
    }

    @Test
    void updateRejectsSystemApplication() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-portal"))
                .thenReturn(Optional.of(instance("identity-hub-portal", "oidc", "identity-hub-portal", true)));
        assertThatThrownBy(() -> service.update("identity-hub-portal",
                new UpdateApplicationInstanceCommand(null, null, null, "Renamed", null, "{}", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
        verify(repository, never()).update(any());
    }

    @Test
    void setSystemIdRejectsSystemApplication() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(instance("identity-hub-admin", "oidc", "identity-hub-admin", true)));
        assertThatThrownBy(() -> service.setSystemId("identity-hub-admin", 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
        verify(repository, never()).updateSystemId("identity-hub-admin", 9L);
    }

    @Test
    void deleteRejectsSystemApplication() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-portal"))
                .thenReturn(Optional.of(instance("identity-hub-portal", "oidc", "identity-hub-portal", true)));
        assertThatThrownBy(() -> service.delete("identity-hub-portal"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
    }

    @Test
    void setSystemIdChecksBindable() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        ApplicationPluginInstanceBo result = service.setSystemId("corp-app", 9L);
        verify(permissionSystemService).requireBindable(9L);
        assertThat(result.getSystemId()).isEqualTo(9L);
    }

    @Test
    void bindingChangeBlockedWhileRoleAccessRowsExist() {
        ApplicationPluginInstanceBo bound = instance("corp-app", "oauth2", "client_a", true);
        bound.setSystemId(5L);
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(bound));
        when(accessGrantRepository.countRoleRowsByInstanceId("corp-app")).thenReturn(1L);

        assertThatThrownBy(() -> service.setSystemId("corp-app", 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ROLE_GRANTS_EXIST");
        assertThatThrownBy(() -> service.setSystemId("corp-app", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ROLE_GRANTS_EXIST");
    }

    @Test
    void deleteCascadesAccessGrants() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));

        service.delete("corp-app");

        verify(accessGrantRepository).deleteByInstanceId("corp-app");
        verify(repository).deleteByInstanceId("corp-app");
    }

    private CreateApplicationInstanceCommand command(String instanceId, String pluginId, String key) {
        return new CreateApplicationInstanceCommand(instanceId, pluginId, key, "Corp", true, false, "{}", null);
    }

    private ApplicationPluginInstanceBo instance(String instanceId, String pluginId, String key, boolean enabled) {
        ApplicationPluginInstanceBo bo = new ApplicationPluginInstanceBo();
        bo.setApplicationPluginInstanceId(instanceId);
        bo.setApplicationPluginId(pluginId);
        bo.setApplicationPluginInstanceKey(key);
        bo.setName("Corp");
        bo.setEnabled(enabled);
        bo.setApplicationPluginAttributes("{}");
        return bo;
    }
}
