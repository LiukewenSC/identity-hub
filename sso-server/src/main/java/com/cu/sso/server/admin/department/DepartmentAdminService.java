package com.cu.sso.server.admin.department;

import com.cu.sso.server.admin.department.dto.CreateDepartmentRequest;
import com.cu.sso.server.admin.department.dto.UpdateDepartmentRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.CommonErrors;
import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.OrganizationManagement;
import com.cu.sso.user.directory.UpdateDepartmentCommand;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 组织机构管理服务：把管理端请求转换为 user-directory 命令。
 * user-directory 异常直接上抛，由 GlobalExceptionHandler 统一转换。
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
        return organizationManagement.getDepartment(id);
    }

    /**
     * 创建部门；未指定父部门时挂在根部门下。
     *
     * @throws BusinessException 请求体缺失时抛出
     */
    public DepartmentDetail create(CreateDepartmentRequest request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        return organizationManagement.createDepartment(new CreateDepartmentCommand(
                request.deptCode(), request.name(), request.parentId(), request.sortOrder()));
    }

    /**
     * 修改部门名称、父部门或排序；部门编码不可修改。
     *
     * @throws BusinessException 请求体缺失时抛出
     */
    public DepartmentDetail update(long id, UpdateDepartmentRequest request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        return organizationManagement.updateDepartment(id, new UpdateDepartmentCommand(
                request.name(), request.parentId(), request.sortOrder()));
    }

    /** 归档部门；存在子部门或关联用户时拒绝。 */
    public DepartmentDetail archive(long id) {
        return organizationManagement.archiveDepartment(id);
    }
}
