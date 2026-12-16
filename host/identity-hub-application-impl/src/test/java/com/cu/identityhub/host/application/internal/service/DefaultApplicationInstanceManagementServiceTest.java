package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.UpdateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.domain.ApplicationIconBizType;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoredFileView;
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
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final DefaultApplicationInstanceManagementService service =
            new DefaultApplicationInstanceManagementService(repository, permissionSystemService,
                    accessGrantRepository, fileStorageService);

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
    void createDuplicateKeyOnInsertMapsToAlreadyExists() {
        org.mockito.Mockito.doThrow(new org.springframework.dao.DuplicateKeyException("duplicate"))
                .when(repository).insert(any());

        // 先查后插竞态下唯一键冲突映射既有已存在业务错误，并发重复提交不再 500。
        assertThatThrownBy(() -> service.create(command("corp-app", "oauth2", "client_a")))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS"));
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
                "corp-app", "oauth2", "client_a", "Corp", true, false, "{}", 7L, null));
        verify(permissionSystemService).requireBindable(7L);
        verify(repository).insert(any());
    }

    @Test
    void createPersistsRequireSecondAuthFlag() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        service.create(new CreateApplicationInstanceCommand(
                "corp-app", "oauth2", "client_a", "Corp", true, true, "{}", null, null));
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

    @Test
    void deleteRecyclesIconFile() {
        ApplicationPluginInstanceBo existing = instance("corp-app", "oauth2", "client_a", true);
        existing.setIconFileId(55L);
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(existing));

        service.delete("corp-app");

        verify(repository).deleteByInstanceId("corp-app");
        verify(fileStorageService).delete(55L);
    }

    @Test
    void setIconFileIdValidatesAndClearDeletesOldFile() {
        ApplicationPluginInstanceBo existing = instance("corp-app", "oauth2", "client_a", true);
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(existing));
        when(fileStorageService.getMetadata(55L)).thenReturn(Optional.of(iconView(55L)));

        ApplicationPluginInstanceBo bound = service.setIconFileId("corp-app", 55L);
        assertThat(bound.getIconFileId()).isEqualTo(55L);
        verify(repository).updateIconFileId("corp-app", 55L);

        service.setIconFileId("corp-app", null);
        verify(repository).updateIconFileId("corp-app", null);
        verify(fileStorageService).delete(55L);
    }

    @Test
    void setIconFileIdRejectsWrongBizTypeAndSystemApplication() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        when(fileStorageService.getMetadata(56L)).thenReturn(Optional.of(avatarView(56L)));
        assertThatThrownBy(() -> service.setIconFileId("corp-app", 56L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ICON_FILE_INVALID"));
        verify(repository, never()).updateIconFileId(any(), any());

        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(instance("identity-hub-admin", "oidc", "identity-hub-admin", true)));
        assertThatThrownBy(() -> service.setIconFileId("identity-hub-admin", 55L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
    }

    @Test
    void createWithIconValidatesAndPersists() {
        when(repository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(instance("corp-app", "oauth2", "client_a", true)));
        when(fileStorageService.getMetadata(55L)).thenReturn(Optional.of(iconView(55L)));

        service.create(new CreateApplicationInstanceCommand(
                "corp-app", "oauth2", "client_a", "Corp", true, false, "{}", null, 55L));
        ArgumentCaptor<ApplicationPluginInstanceBo> captor = ArgumentCaptor.forClass(ApplicationPluginInstanceBo.class);
        verify(repository).insert(captor.capture());
        assertThat(captor.getValue().getIconFileId()).isEqualTo(55L);
    }

    private StoredFileView iconView(long fileId) {
        return new StoredFileView(fileId, "icon.png", "image/png", 10L,
                "0".repeat(64), ApplicationIconBizType.APPLICATION_ICON, 9L, "local", 1L);
    }

    private StoredFileView avatarView(long fileId) {
        return new StoredFileView(fileId, "a.png", "image/png", 10L,
                "0".repeat(64), "user-avatar", 9L, "local", 1L);
    }

    private CreateApplicationInstanceCommand command(String instanceId, String pluginId, String key) {
        return new CreateApplicationInstanceCommand(instanceId, pluginId, key, "Corp", true, false, "{}", null, null);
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
