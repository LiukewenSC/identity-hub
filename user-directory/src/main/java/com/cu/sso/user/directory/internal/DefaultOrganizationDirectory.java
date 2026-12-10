package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.DepartmentIdentity;
import com.cu.sso.user.directory.OrganizationDirectory;
import com.cu.sso.user.directory.internal.repository.OrganizationRepository;

import java.util.List;
import java.util.Optional;

/**
 * 组织机构只读目录的默认实现：只做查询委托，不包含写操作。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class DefaultOrganizationDirectory implements OrganizationDirectory {

    /** 组织机构仓储。 */
    private final OrganizationRepository repository;

    public DefaultOrganizationDirectory(OrganizationRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<DepartmentIdentity> findByCode(String deptCode) {
        return repository.findIdentityByCode(deptCode);
    }

    @Override
    public List<DepartmentIdentity> listUserDepartments(long userId) {
        return repository.listUserDepartments(userId);
    }

    @Override
    public List<DepartmentIdentity> listAncestors(long deptId) {
        return repository.listAncestors(deptId);
    }
}
