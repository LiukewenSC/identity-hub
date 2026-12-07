package com.cu.sso.server.application;

import com.cu.sso.application.core.model.ApplicationUserView;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用插件用户视图只包含声明所需字段。
 */
class DefaultApplicationUserDirectoryTest {

    @Test
    void mapsUserAccountViewToApplicationUserView() {
        UserDirectory userDirectory = new StubUserDirectory(
                new UserAccountView("usr_1", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false));
        DefaultApplicationUserDirectory directory = new DefaultApplicationUserDirectory(userDirectory);

        ApplicationUserView user = directory.findByUuid("usr_1").orElseThrow();

        assertThat(user.getUuid()).isEqualTo("usr_1");
        assertThat(user.getUsername()).isEqualTo("admin");
        assertThat(user.getDisplayName()).isEqualTo("Administrator");
        assertThat(user.getEmail()).isEqualTo("admin@example.com");
        assertThat(user.getPhone()).isEqualTo("13800000001");
    }

    @Test
    void returnsEmptyForUnknownOrBlankUuid() {
        DefaultApplicationUserDirectory directory = new DefaultApplicationUserDirectory(new StubUserDirectory(null));

        assertThat(directory.findByUuid("missing")).isEmpty();
        assertThat(directory.findByUuid(null)).isEmpty();
        assertThat(directory.findByUuid(" ")).isEmpty();
    }

    private static final class StubUserDirectory implements UserDirectory {

        private final UserAccountView account;

        private StubUserDirectory(UserAccountView account) {
            this.account = account;
        }

        @Override
        public Optional<UserAccountView> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public Optional<UserAccountView> findByUuid(String uuid) {
            return account != null && account.getUuid().equals(uuid) ? Optional.of(account) : Optional.empty();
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
