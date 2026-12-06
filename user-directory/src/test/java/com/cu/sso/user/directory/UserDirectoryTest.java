package com.cu.sso.user.directory;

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
        UserAccountView view = new UserAccountView(
                "usr_admin_001", "admin", "Administrator", "admin@example.com", "13800000001",
                true, false, false);

        assertThat(view.getUuid()).isEqualTo("usr_admin_001");
        assertThat(view.getUsername()).isEqualTo("admin");
        assertThat(view.getDisplayName()).isEqualTo("Administrator");
        assertThat(view.getEmail()).isEqualTo("admin@example.com");
        assertThat(view.getPhone()).isEqualTo("13800000001");
        assertThat(view.isEnabled()).isTrue();
        assertThat(view.isLocked()).isFalse();
        assertThat(view.isArchived()).isFalse();
    }

    @Test
    void credentialContainsOnlyUserUuidAndPasswordHash() {
        PasswordCredential credential = new PasswordCredential("usr_admin_001", "$2a$10$hash");

        assertThat(credential.getUserUuid()).isEqualTo("usr_admin_001");
        assertThat(credential.getPasswordHash()).isEqualTo("$2a$10$hash");
    }

    @Test
    void directoryReturnsEmptyWhenUserIsMissing() {
        UserDirectory directory = new EmptyUserDirectory();

        assertThat(directory.findByUsername("missing")).isEmpty();
        assertThat(directory.findByUuid("missing")).isEmpty();
        assertThat(directory.findByEmail("missing")).isEmpty();
        assertThat(directory.findByPhone("missing")).isEmpty();
    }

    private static final class EmptyUserDirectory implements UserDirectory {

        @Override
        public Optional<UserAccountView> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public Optional<UserAccountView> findByUuid(String uuid) {
            return Optional.empty();
        }

        @Override
        public Optional<UserAccountView> findByEmail(String email) {
            return Optional.empty();
        }

        @Override
        public Optional<UserAccountView> findByPhone(String phone) {
            return Optional.empty();
        }
    }
}
