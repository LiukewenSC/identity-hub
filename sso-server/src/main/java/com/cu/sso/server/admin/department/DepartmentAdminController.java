package com.cu.sso.server.admin.department;

import com.cu.sso.server.admin.department.dto.CreateDepartmentRequest;
import com.cu.sso.server.admin.department.dto.UpdateDepartmentRequest;
import com.cu.sso.server.web.api.ApiResult;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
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
 * 所有请求由 AdminTokenFilter 保护。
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
    public ApiResult<List<DepartmentNode>> tree(
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(adminService.tree(includeArchived));
    }

    /** 查询扁平部门列表，供用户表单选择。 */
    @GetMapping("/departments")
    public ApiResult<List<DepartmentSummary>> list(
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(adminService.list(includeArchived));
    }

    /** 查询部门详情。 */
    @GetMapping("/departments/{id}")
    public ApiResult<DepartmentDetail> get(@PathVariable long id) {
        return ApiResult.ok(adminService.get(id));
    }

    /** 创建部门；未指定父部门时挂在根部门下。 */
    @PostMapping("/departments")
    public ApiResult<DepartmentDetail> create(@RequestBody CreateDepartmentRequest request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 修改部门名称、父部门或排序；部门编码不可修改。 */
    @PutMapping("/departments/{id}")
    public ApiResult<DepartmentDetail> update(@PathVariable long id,
                                              @RequestBody UpdateDepartmentRequest request) {
        return ApiResult.ok(adminService.update(id, request));
    }

    /** 归档部门；不是物理删除。存在子部门或关联用户时拒绝。 */
    @DeleteMapping("/departments/{id}")
    public ApiResult<DepartmentDetail> archive(@PathVariable long id) {
        return ApiResult.ok(adminService.archive(id));
    }
}
