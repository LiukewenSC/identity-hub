package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import java.util.Optional;

/**
 * 本地账号查找回调适配器：把用户目录视图映射为插件可见的中立账号视图（不含口令材料）。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class LocalAccountLookupAdapter implements LocalAccountLookup {

    /** 用户身份目录。 */
    private final UserDirectory userDirectory;

    /** 登录失败服务，提供临时锁定布尔标记。 */
    private final LoginFailureService loginFailureService;

    /**
     * 构造适配器。
     *
     * @param userDirectory       用户身份目录
     * @param loginFailureService 登录失败服务
     */
    public LocalAccountLookupAdapter(UserDirectory userDirectory, LoginFailureService loginFailureService) {
        this.userDirectory = userDirectory;
        this.loginFailureService = loginFailureService;
    }

    @Override
    public Optional<LocalAccountView> findByUsername(String username) {
        return userDirectory.findByUsername(username).map(this::toView);
    }

    @Override
    public Optional<LocalAccountView> findByEmail(String email) {
        return userDirectory.findByEmail(email).map(this::toView);
    }

    @Override
    public Optional<LocalAccountView> findByPhone(String phone) {
        return userDirectory.findByPhone(phone).map(this::toView);
    }

    @Override
    public Optional<LocalAccountView> findById(long userId) {
        // 第二步插件按预期身份取绑定地址：这里复用同一视图映射，
        // 保证按 ID 与按地址拿到的账号材料口径一致且都不含口令散列。
        return userDirectory.findById(userId).map(this::toView);
    }

    /** 把用户目录视图映射为插件回调视图；临时锁定只交付布尔标记，不交付截止时间。 */
    private LocalAccountView toView(UserView user) {
        return new LocalAccountView(user.getId(), user.getEmployeeNo(), user.getUsername(), user.getDisplayName(),
                user.getEmail(), user.getPhone(), user.isEnabled(), user.isLocked(), user.isArchived(),
                loginFailureService.isTemporarilyLocked(user.getId()));
    }
}
