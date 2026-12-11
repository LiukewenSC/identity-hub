package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;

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
    public Optional<DepartmentIdentity> findById(long deptId) {
        return repository.findIdentityById(deptId);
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
