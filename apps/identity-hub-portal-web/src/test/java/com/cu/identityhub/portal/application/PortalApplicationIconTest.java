package com.cu.identityhub.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 门户应用图标单项解析测试：只查单个实例 + 单项准入判定，
 * 缺失/禁用/系统应用/未准入统一为同一种不存在错误，不泄露存在性。
 *
 * @author kewen
 * @since 2026-12-16
 */
class PortalApplicationIconTest {

    private final ApplicationInstanceQueryService instanceQueryService = mock(ApplicationInstanceQueryService.class);
    private final ApplicationAccessDecisionService decisionService = mock(ApplicationAccessDecisionService.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final PortalApplicationService service = new PortalApplicationService(
            instanceQueryService, mock(ApplicationPluginRegistry.class), decisionService, fileStorageService);

    @Test
    void resolvesCustomIconThroughSingleItemLookupOnly() {
        ApplicationPluginInstanceBo instance = instance("corp-oauth2");
        instance.setIconFileId(777L);
        when(instanceQueryService.findEnabledByInstanceId("corp-oauth2")).thenReturn(Optional.of(instance));
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(true);
        when(fileStorageService.getMetadata(777L)).thenReturn(Optional.of(new StoredFileView(
                777L, "icon.png", "image/png", 3L, "iconsha", "application-icon", 9L, "local", 1L)));

        var resolved = service.resolveIcon("E0002", "corp-oauth2");

        assertThat(resolved.metadata().id()).isEqualTo(777L);
        assertThat(resolved.isPluginDefault()).isFalse();
        // 单项路径：按 ID 查一次 + 单项准入一次，绝不触全量列表与批量判定。
        verify(instanceQueryService, times(1)).findEnabledByInstanceId("corp-oauth2");
        verify(instanceQueryService, never()).listEnabled();
        verify(decisionService, times(1)).canAccess("corp-oauth2", "E0002");
        verify(decisionService, never()).evaluateAll(anyList(), anyString());
    }

    @Test
    void missingDisabledSystemAndUnauthorizedAreIndistinguishable() {
        // 缺失：公开查询返回空。
        when(instanceQueryService.findEnabledByInstanceId("missing-app")).thenReturn(Optional.empty());
        // 已禁用：公开查询只返回启用实例，禁用实例同样返回空（与缺失同路）。
        when(instanceQueryService.findEnabledByInstanceId("disabled-app")).thenReturn(Optional.empty());
        // 系统应用：即便准入判定会放行，也先按系统应用统一拒绝。
        when(instanceQueryService.findEnabledByInstanceId("identity-hub-admin"))
                .thenReturn(Optional.of(instance("identity-hub-admin")));
        when(decisionService.canAccess("identity-hub-admin", "E0002")).thenReturn(true);
        // 普通应用未准入。
        when(instanceQueryService.findEnabledByInstanceId("corp-oauth2"))
                .thenReturn(Optional.of(instance("corp-oauth2")));
        when(decisionService.canAccess("corp-oauth2", "E0002")).thenReturn(false);

        List<BusinessException> failures = new ArrayList<>();
        for (String instanceId : List.of("missing-app", "disabled-app", "identity-hub-admin", "corp-oauth2")) {
            failures.add(catchThrowableOfType(
                    () -> service.resolveIcon("E0002", instanceId), BusinessException.class));
        }

        assertThat(failures).hasSize(4).allSatisfy(failure -> {
            assertThat(failure).isNotNull();
            assertThat(failure.getCode()).isEqualTo(FileErrors.FILE_NOT_FOUND.code());
            assertThat(failure.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
            assertThat(failure.getDetail()).isEqualTo("file: NOT_FOUND");
            assertThat(failure.getMessage()).isEqualTo(failures.get(0).getMessage());
        });
        // 前三者在准入判定之前即被拒绝（不做单项判定、不查图片），仅未准入的普通应用走单项判定，
        // 且四种拒绝都统一为不存在错误，对外不可区分。
        verify(decisionService, never()).canAccess(eq("missing-app"), anyString());
        verify(decisionService, never()).canAccess(eq("disabled-app"), anyString());
        verify(decisionService, never()).canAccess(eq("identity-hub-admin"), anyString());
        verify(decisionService, times(1)).canAccess("corp-oauth2", "E0002");
        verify(instanceQueryService, never()).listEnabled();
        verify(decisionService, never()).evaluateAll(anyList(), anyString());
    }

    @Test
    void iconRejectionIsBusinessNotFoundForEveryReason() {
        when(instanceQueryService.findEnabledByInstanceId("missing-app")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveIcon("E0002", "missing-app"))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> {
                    BusinessException failure = (BusinessException) error;
                    assertThat(failure.getCode()).isEqualTo("FILE_NOT_FOUND");
                    assertThat(failure.getCategory()).isEqualTo(ErrorCategory.NOT_FOUND);
                });
    }

    private ApplicationPluginInstanceBo instance(String instanceId) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginInstanceKey(instanceId);
        instance.setApplicationPluginId("oauth2");
        instance.setName(instanceId);
        instance.setEnabled(true);
        instance.setApplicationPluginAttributes("{}");
        return instance;
    }
}
