package com.cu.sso.server.admin.department;

import com.cu.sso.server.admin.department.dto.CreateDepartmentRequest;
import com.cu.sso.server.admin.department.dto.UpdateDepartmentRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.OrganizationManagement;
import com.cu.sso.user.directory.UpdateDepartmentCommand;
import com.cu.sso.user.directory.UserDirectoryException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 组织机构管理服务：把管理端请求转换为 user-directory 命令，并统一映射错误码。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Service
public class DepartmentAdminService {

    private final OrganizationManagement organizationManagement;

    public DepartmentAdminService(OrganizationManagement organizationManagement) {
        this.organizationManagement = organizationManagement;
    }

    /** 查询部门树。 */
    public List<DepartmentNode> tree(boolean includeArchived) {
        return organizationManagement.tree(includeArchived);
    }

    /** 查询扁平部门列表。 */
    public List<DepartmentSummary> list(boolean includeArchived) {
        return organizationManagement.list(includeArchived);
    }

    /** 查询部门详情。 */
    public DepartmentDetail get(long id) {
        try {
            return organizationManagement.getDepartment(id);
        } catch (UserDirectoryException e) {
            throw map(e);
        }
    }

    /**
     * 创建部门；未指定父部门时挂在根部门下。
     *
     * @throws BusinessException 请求体缺失、编码冲突或父部门非法时抛出
     */
    public DepartmentDetail create(CreateDepartmentRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "request body: REQUIRED");
        }
        try {
            return organizationManagement.createDepartment(new CreateDepartmentCommand(
                    request.deptCode(), request.name(), request.parentId(), request.sortOrder()));
        } catch (UserDirectoryException e) {
            throw map(e);
        }
    }

    /**
     * 修改部门名称、父部门或排序；部门编码不可修改。
     *
     * @throws BusinessException 请求体缺失、父部门非法或移动成环时抛出
     */
    public DepartmentDetail update(long id, UpdateDepartmentRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "request body: REQUIRED");
        }
        try {
            return organizationManagement.updateDepartment(id, new UpdateDepartmentCommand(
                    request.name(), request.parentId(), request.sortOrder()));
        } catch (UserDirectoryException e) {
            throw map(e);
        }
    }

    /** 归档部门；存在子部门或关联用户时拒绝。 */
    public DepartmentDetail archive(long id) {
        try {
            return organizationManagement.archiveDepartment(id);
        } catch (UserDirectoryException e) {
            throw map(e);
        }
    }

    private BusinessException map(UserDirectoryException e) {
        ErrorCode code = switch (e.getCode()) {
            case DEPARTMENT_NOT_FOUND -> ErrorCode.DEPARTMENT_NOT_FOUND;
            case DEPARTMENT_ALREADY_EXISTS -> ErrorCode.DEPARTMENT_ALREADY_EXISTS;
            case DEPARTMENT_HAS_CHILDREN -> ErrorCode.DEPARTMENT_HAS_CHILDREN;
            case DEPARTMENT_HAS_USERS -> ErrorCode.DEPARTMENT_HAS_USERS;
            case DEPARTMENT_CYCLE -> ErrorCode.DEPARTMENT_CYCLE;
            case ROOT_DEPARTMENT_IMMUTABLE -> ErrorCode.ROOT_DEPARTMENT_IMMUTABLE;
            case INVALID_FIELD -> ErrorCode.INVALID_DEPARTMENT_FIELD;
            default -> ErrorCode.INVALID_DEPARTMENT_FIELD;
        };
        String detail = e.getField() == null ? e.getMessage() : e.getField() + ": " + e.getMessage();
        return new BusinessException(code, detail);
    }
}
