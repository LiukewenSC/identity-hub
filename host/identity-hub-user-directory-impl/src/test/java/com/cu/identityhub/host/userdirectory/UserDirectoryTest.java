package com.cu.identityhub.host.userdirectory;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证用户目录公共契约的字段语义与空结果约定。
 *
 * @author kewen
 * @since 2026-12-06
 */
class UserDirectoryTest {

    @Test
    void viewExposesIdentityAndAccountStatus() {
        UserView view = new UserView(
                1L, "E0001", "admin", "Admin", "admin@example.com", "13800000001",
                true, false, false, null);

        assertThat(view.getId()).isEqualTo(1L);
        assertThat(view.getEmployeeNo()).isEqualTo("E0001");
        assertThat(view.getUsername()).isEqualTo("admin");
        assertThat(view.getDisplayName()).isEqualTo("Admin");
        assertThat(view.getEmail()).isEqualTo("admin@example.com");
        assertThat(view.getPhone()).isEqualTo("13800000001");
        assertThat(view.isEnabled()).isTrue();
        assertThat(view.isLocked()).isFalse();
        assertThat(view.isArchived()).isFalse();
    }

    @Test
    void credentialContainsOnlyUserIdPasswordHashAndEnabled() {
        PasswordCredential credential = new PasswordCredential(1L, "$2a$10$hash", true);

        assertThat(credential.getUserId()).isEqualTo(1L);
        assertThat(credential.getPasswordHash()).isEqualTo("$2a$10$hash");
        assertThat(credential.isEnabled()).isTrue();
    }

    @Test
    void directoryReturnsEmptyWhenUserIsMissing() {
        UserDirectory directory = new EmptyUserDirectory();

        assertThat(directory.findById(999L)).isEmpty();
        assertThat(directory.findByEmployeeNo("missing")).isEmpty();
        assertThat(directory.findByUsername("missing")).isEmpty();
        assertThat(directory.findByEmail("missing")).isEmpty();
        assertThat(directory.findByPhone("missing")).isEmpty();
    }

    private static final class EmptyUserDirectory implements UserDirectory {

        @Override
        public Optional<UserView> findById(long id) {
            return Optional.empty();
        }

        @Override
        public Optional<UserView> findByEmployeeNo(String employeeNo) {
            return Optional.empty();
        }

        @Override
        public Optional<UserView> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public Optional<UserView> findByEmail(String email) {
            return Optional.empty();
        }

        @Override
        public Optional<UserView> findByPhone(String phone) {
            return Optional.empty();
        }
    }
}
