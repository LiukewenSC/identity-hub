package com.cu.identityhub.admin.department;

import com.cu.identityhub.admin.department.dto.CreateDepartmentReq;
import com.cu.identityhub.admin.department.dto.DepartmentDetailResp;
import com.cu.identityhub.admin.department.dto.DepartmentNodeResp;
import com.cu.identityhub.admin.department.dto.DepartmentSummaryResp;
import com.cu.identityhub.admin.department.dto.UpdateDepartmentReq;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.UpdateDepartmentCommand;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 组织机构管理服务：把管理端请求转换为 user-directory 命令；
 * 库读模型在此映射为宿主 Resp，线格式归宿主所有。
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
    public List<DepartmentNodeResp> tree(boolean includeArchived) {
        return organizationManagement.tree(includeArchived).stream()
                .map(DepartmentAdminService::toNodeResp)
                .toList();
    }

    /** 查询扁平部门列表。 */
    public List<DepartmentSummaryResp> list(boolean includeArchived) {
        return organizationManagement.list(includeArchived).stream()
                .map(DepartmentAdminService::toSummaryResp)
                .toList();
    }

    /** 查询部门详情。 */
    public DepartmentDetailResp get(long id) {
        return toDetailResp(organizationManagement.getDepartment(id));
    }

    /**
     * 创建部门；未指定父部门时挂在根部门下。
     *
     * @throws BusinessException 请求体缺失时抛出
     */
    public DepartmentDetailResp create(CreateDepartmentReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        return toDetailResp(organizationManagement.createDepartment(new CreateDepartmentCommand(
                request.deptCode(), request.name(), request.parentId(), request.sortOrder(),
                request.dicts())));
    }

    /**
     * 修改部门名称、父部门或排序；部门编码不可修改。
     *
     * @throws BusinessException 请求体缺失时抛出
     */
    public DepartmentDetailResp update(long id, UpdateDepartmentReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        return toDetailResp(organizationManagement.updateDepartment(id, new UpdateDepartmentCommand(
                request.name(), request.parentId(), request.sortOrder(), request.dicts())));
    }

    /** 归档部门；存在子部门或关联用户时拒绝。 */
    public DepartmentDetailResp archive(long id) {
        return toDetailResp(organizationManagement.archiveDepartment(id));
    }

    // 库读模型在此转为宿主 Resp：字段一一对应、雪花 ID 注解随 Resp 保留，保证线格式不变。
    private static DepartmentDetailResp toDetailResp(DepartmentDetail detail) {
        return new DepartmentDetailResp(
                detail.id(), detail.deptCode(), detail.name(), detail.parentId(), detail.sortOrder(),
                detail.archived(), detail.userCount(), detail.primaryUserCount(),
                detail.subtreePrimaryUserCount(), detail.createdAt(), detail.updatedAt(),
                detail.dicts() == null ? Map.of() : detail.dicts());
    }

    private static DepartmentSummaryResp toSummaryResp(DepartmentSummary summary) {
        return new DepartmentSummaryResp(
                summary.id(), summary.deptCode(), summary.name(), summary.parentId(), summary.sortOrder(),
                summary.archived(), summary.userCount(), summary.primaryUserCount(),
                summary.subtreePrimaryUserCount());
    }

    private static DepartmentNodeResp toNodeResp(DepartmentNode node) {
        List<DepartmentNodeResp> children = node.children() == null
                ? List.of()
                : node.children().stream().map(DepartmentAdminService::toNodeResp).toList();
        return new DepartmentNodeResp(
                node.id(), node.deptCode(), node.name(), node.parentId(), node.sortOrder(),
                node.archived(), node.userCount(), node.primaryUserCount(),
                node.subtreePrimaryUserCount(), children);
    }
}
