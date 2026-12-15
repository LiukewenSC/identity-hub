package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.host.userdirectory.internal.repository.UdUserRepository;

import java.util.Optional;

/**
 * 用户身份目录的默认实现：把内部用户实体映射为只读身份视图。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class DefaultUserDirectory implements UserDirectory {

    /** 用户账号仓储。 */
    private final UdUserRepository repository;

    public DefaultUserDirectory(UdUserRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<UserView> findById(long id) {
        return repository.findById(id).map(this::toView);
    }

    @Override
    public Optional<UserView> findByEmployeeNo(String employeeNo) {
        return repository.findByEmployeeNo(employeeNo).map(this::toView);
    }

    @Override
    public Optional<UserView> findByUsername(String username) {
        return repository.findByUsername(username).map(this::toView);
    }

    @Override
    public Optional<UserView> findByEmail(String email) {
        return repository.findByEmail(email).map(this::toView);
    }

    @Override
    public Optional<UserView> findByPhone(String phone) {
        return repository.findByPhone(phone).map(this::toView);
    }

    private UserView toView(UdUser user) {
        return new UserView(
                user.getId(),
                user.getEmployeeNo(),
                user.getUsername(),
                user.getDisplayName(),
                user.getEmail(),
                user.getPhone(),
                user.isEnabled(),
                user.isLocked(),
                user.isArchived(),
                user.getAvatarFileId()
        );
    }
}
