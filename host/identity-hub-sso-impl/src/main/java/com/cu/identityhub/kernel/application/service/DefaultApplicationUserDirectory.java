package com.cu.identityhub.kernel.application.service;

import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.UserManagement;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 应用插件的用户声明目录实现：把 user-directory 的用户详情映射为
 * 应用插件契约中的中立视图，不暴露口令散列和账号状态。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class DefaultApplicationUserDirectory implements ApplicationUserDirectory {

    /** 用户管理服务，用于同时取得资料和部门关系。 */
    private final UserManagement userManagement;

    public DefaultApplicationUserDirectory(UserManagement userManagement) {
        this.userManagement = userManagement;
    }

    /** 按用户数字 ID 查询账号并映射为插件中立视图。 */
    @Override
    public Optional<ApplicationUserView> findByUserId(long userId) {
        if (userId <= 0) {
            return Optional.empty();
        }
        try {
            return Optional.of(toView(userManagement.getUser(userId)));
        } catch (UserDirectoryException e) {
            if (UserErrors.USER_NOT_FOUND.code().equals(e.getCode())) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /** 只保留生成用户声明需要的身份字段和部门编码。 */
    private ApplicationUserView toView(UserDetail user) {
        List<DepartmentAssignment> departments = user.departments();
        String primaryDeptCode = departments.stream()
                .filter(DepartmentAssignment::primary)
                .map(DepartmentAssignment::deptCode)
                .findFirst()
                .orElse(null);
        List<String> deptCodes = departments.stream()
                .map(DepartmentAssignment::deptCode)
                .toList();
        return new ApplicationUserView(
                user.id(),
                user.employeeNo(),
                user.username(),
                user.displayName(),
                user.email(),
                user.phone(),
                primaryDeptCode,
                deptCodes);
    }
}
