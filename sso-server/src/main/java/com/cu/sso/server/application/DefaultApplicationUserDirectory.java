package com.cu.sso.server.application;

import com.cu.sso.application.core.host.ApplicationUserDirectory;
import com.cu.sso.application.core.model.ApplicationUserView;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 应用插件的用户声明目录实现：把 user-directory 的账号视图映射为
 * 应用插件契约中的中立视图，不暴露口令散列与账号状态。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class DefaultApplicationUserDirectory implements ApplicationUserDirectory {

    /** 用户身份目录。 */
    private final UserDirectory userDirectory;

    public DefaultApplicationUserDirectory(UserDirectory userDirectory) {
        this.userDirectory = userDirectory;
    }

    /** 按用户 UUID 查询账号并映射为插件中立视图。 */
    @Override
    public Optional<ApplicationUserView> findByUuid(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            return Optional.empty();
        }
        return userDirectory.findByUuid(uuid)
                .map(this::toView);
    }

    /** 只保留生成用户声明需要的身份字段，不暴露账号状态与凭据。 */
    private ApplicationUserView toView(UserAccountView account) {
        return new ApplicationUserView(
                account.getUuid(),
                account.getUsername(),
                account.getDisplayName(),
                account.getEmail(),
                account.getPhone());
    }
}
