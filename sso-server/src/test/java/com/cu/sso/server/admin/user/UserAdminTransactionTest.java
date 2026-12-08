package com.cu.sso.server.admin.user;

import com.cu.sso.server.repository.LoginSessionRepository;
import com.cu.sso.user.directory.CreateUserCommand;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserManagement;
import org.junit.jupiter.api.Test;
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

/**
 * 验证用户状态变更与会话删除处于同一事务：删除失败时状态更新回滚。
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
    LoginSessionRepository loginSessionRepository;

    @Test
    void disablingUserRollsBackWhenSessionDeletionFails() {
        UserDetail user = userManagement.createUser(new CreateUserCommand(
                "E9001", "txuser", "Transaction User", "TX", null, null, 1, true, null,
                0L, List.of()));
        doThrow(new IllegalStateException("session delete failed"))
                .when(loginSessionRepository).deleteByUserId(user.id());

        assertThatThrownBy(() -> userAdminService.setEnabled(user.id(), false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("session delete failed");

        assertThat(userManagement.getUser(user.id()).enabled()).isTrue();
    }
}
