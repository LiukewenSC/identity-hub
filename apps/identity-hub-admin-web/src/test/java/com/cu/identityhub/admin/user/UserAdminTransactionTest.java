package com.cu.identityhub.admin.user;

import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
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
@SpringBootTest(classes = com.cu.identityhub.admin.IdentityHubServerApp.class)
class UserAdminTransactionTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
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
                0L, List.of(), null));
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
        UserAdminService service = new UserAdminService(management, store,
                mock(com.cu.identityhub.host.permission.RoleService.class),
                mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class),
                mock(com.cu.identityhub.host.file.FileStorageService.class));
        when(management.setEnabled(1L, false)).thenThrow(new IllegalStateException("update failed"));

        assertThatThrownBy(() -> service.setEnabled(1L, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("update failed");

        InOrder order = inOrder(store, management);
        order.verify(store).revokeAllForUser(1L);
        order.verify(management).setEnabled(1L, false);
    }
}
