package com.cu.identityhub.admin.department;

import com.cu.identityhub.admin.department.dto.CreateDepartmentReq;
import com.cu.identityhub.admin.department.dto.DepartmentDetailResp;
import com.cu.identityhub.admin.department.dto.DepartmentNodeResp;
import com.cu.identityhub.admin.department.dto.DepartmentSummaryResp;
import com.cu.identityhub.admin.department.dto.UpdateDepartmentReq;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 组织机构管理接口：树、扁平列表、详情、创建、修改和归档。
 * 所有请求由 AdminSessionFilter 保护。
 *
 * @author kewen
 * @since 2026-12-08
 */
@RestController
@RequestMapping("/api/admin/v1")
public class DepartmentAdminController {

    private final DepartmentAdminService adminService;

    public DepartmentAdminController(DepartmentAdminService adminService) {
        this.adminService = adminService;
    }

    /** 查询部门树；默认排除已归档部门。 */
    @GetMapping("/departments/tree")
    @AdminFunction(function = "department", operation = "read")
    public ApiResult<List<DepartmentNodeResp>> tree(
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(adminService.tree(includeArchived));
    }

    /** 查询扁平部门列表，供用户表单选择。 */
    @GetMapping("/departments")
    @AdminFunction(function = "department", operation = "read")
    public ApiResult<List<DepartmentSummaryResp>> list(
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(adminService.list(includeArchived));
    }

    /** 查询部门详情。 */
    @GetMapping("/departments/{id}")
    @AdminFunction(function = "department", operation = "read")
    public ApiResult<DepartmentDetailResp> get(@PathVariable long id) {
        return ApiResult.ok(adminService.get(id));
    }

    /** 创建部门；未指定父部门时挂在根部门下。 */
    @PostMapping("/departments")
    @Audited(action = "admin.department.created", targetType = "DEPARTMENT")
    @AdminFunction(function = "department", operation = "create")
    public ApiResult<DepartmentDetailResp> create(@RequestBody CreateDepartmentReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 修改部门名称、父部门或排序；部门编码不可修改。 */
    @PutMapping("/departments/{id}")
    @Audited(action = "admin.department.updated", targetType = "DEPARTMENT")
    @AdminFunction(function = "department", operation = "update")
    public ApiResult<DepartmentDetailResp> update(@PathVariable long id,
                                              @RequestBody UpdateDepartmentReq request) {
        return ApiResult.ok(adminService.update(id, request));
    }

    /** 归档部门；不是物理删除。存在子部门或关联用户时拒绝。 */
    @DeleteMapping("/departments/{id}")
    @Audited(action = "admin.department.archived", targetType = "DEPARTMENT")
    @AdminFunction(function = "department", operation = "archive")
    public ApiResult<DepartmentDetailResp> archive(@PathVariable long id) {
        return ApiResult.ok(adminService.archive(id));
    }
}
