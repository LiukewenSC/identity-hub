package com.cu.sso.server.admin.user;

import com.cu.sso.server.login.store.LoginSessionStore;
import com.cu.sso.user.directory.CreateUserCommand;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserManagement;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证用户状态变更采用“撤销优先”：撤销失败不更新状态；状态更新失败时撤销保留。
 *
 * @author kewen
 * @since 2026-12-08
 */
@SpringBootTest
class UserAdminTransactionTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("user-admin-transaction", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @Autowired
    UserManagement userManagement;

    @Autowired
    UserAdminService userAdminService;

    @MockitoBean
    LoginSessionStore loginSessionStore;

    @Test
    void revocationFailureDoesNotUpdateUserStatus() {
        UserDetail user = userManagement.createUser(new CreateUserCommand(
                "E9001", "txuser", "Transaction User", "TX", null, null, 1, true, null,
                0L, List.of()));
        doThrow(new IllegalStateException("revoke failed"))
                .when(loginSessionStore).revokeAllForUser(user.id());

        assertThatThrownBy(() -> userAdminService.setEnabled(user.id(), false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("revoke failed");

        assertThat(userManagement.getUser(user.id()).enabled()).isTrue();
    }

    @Test
    void userStatusUpdateFailsAfterRevocation() {
        UserManagement management = mock(UserManagement.class);
        LoginSessionStore store = mock(LoginSessionStore.class);
        UserAdminService service = new UserAdminService(management, store);
        when(management.setEnabled(1L, false)).thenThrow(new IllegalStateException("update failed"));

        assertThatThrownBy(() -> service.setEnabled(1L, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("update failed");

        InOrder order = inOrder(store, management);
        order.verify(store).revokeAllForUser(1L);
        order.verify(management).setEnabled(1L, false);
    }
}
