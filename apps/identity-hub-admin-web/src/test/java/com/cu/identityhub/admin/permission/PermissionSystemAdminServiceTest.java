package com.cu.identityhub.admin.permission;

import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证权限系统删除前的应用实例绑定检查。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSystemAdminServiceTest {

    @Test
    void rejectsDeletionWhenApplicationsAreBound() {
        PermissionSystemService management = mock(PermissionSystemService.class);
        ApplicationInstanceManagementService applications = mock(ApplicationInstanceManagementService.class);
        when(applications.countBySystemId(1L)).thenReturn(1L);
        PermissionSystemAdminService service = new PermissionSystemAdminService(management, applications);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(PermissionException.class)
                .extracting("code").isEqualTo("PERMISSION_SYSTEM_HAS_REFERENCES");
        verify(management, never()).delete(1L);
    }

    @Test
    void deletesWhenNoApplicationIsBound() {
        PermissionSystemService management = mock(PermissionSystemService.class);
        ApplicationInstanceManagementService applications = mock(ApplicationInstanceManagementService.class);
        when(applications.countBySystemId(1L)).thenReturn(0L);
        PermissionSystemAdminService service = new PermissionSystemAdminService(management, applications);

        service.delete(1L);

        verify(management).delete(1L);
    }
}
