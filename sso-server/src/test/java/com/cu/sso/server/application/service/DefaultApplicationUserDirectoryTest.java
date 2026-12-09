package com.cu.sso.server.application.service;

import com.cu.sso.application.core.model.ApplicationUserView;
import com.cu.sso.user.directory.DepartmentAssignment;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserDirectoryException;
import com.cu.sso.user.directory.UserManagement;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.cu.sso.user.directory.UserErrors;

/**
 * 验证应用插件用户视图只包含声明所需字段和部门编码。
 */
class DefaultApplicationUserDirectoryTest {

    @Test
    void mapsUserDetailToApplicationUserView() {
        UserManagement userManagement = mock(UserManagement.class);
        when(userManagement.getUser(1L)).thenReturn(new UserDetail(
                1L, "E0001", "admin", "Administrator", "Admin", "Admin",
                "admin@example.com", "13800000001", 1, true, false, false,
                List.of(new DepartmentAssignment(10L, "D001", "研发部", true),
                        new DepartmentAssignment(11L, "D002", "运维部", false)),
                true, true, null, null, 1, 1));
        DefaultApplicationUserDirectory directory = new DefaultApplicationUserDirectory(userManagement);

        ApplicationUserView user = directory.findByUserId(1L).orElseThrow();

        assertThat(user.getId()).isEqualTo(1L);
        assertThat(user.getEmployeeNo()).isEqualTo("E0001");
        assertThat(user.getUsername()).isEqualTo("admin");
        assertThat(user.getDisplayName()).isEqualTo("Admin");
        assertThat(user.getEmail()).isEqualTo("admin@example.com");
        assertThat(user.getPhone()).isEqualTo("13800000001");
        assertThat(user.getPrimaryDeptCode()).isEqualTo("D001");
        assertThat(user.getDeptCodes()).containsExactly("D001", "D002");
    }

    @Test
    void returnsEmptyForUnknownOrInvalidId() {
        UserManagement userManagement = mock(UserManagement.class);
        when(userManagement.getUser(999L)).thenThrow(new UserDirectoryException(
                UserErrors.USER_NOT_FOUND, "id", "user not found"));
        DefaultApplicationUserDirectory directory = new DefaultApplicationUserDirectory(userManagement);

        assertThat(directory.findByUserId(999L)).isEmpty();
        assertThat(directory.findByUserId(0L)).isEmpty();
        assertThat(directory.findByUserId(-1L)).isEmpty();
    }
}
