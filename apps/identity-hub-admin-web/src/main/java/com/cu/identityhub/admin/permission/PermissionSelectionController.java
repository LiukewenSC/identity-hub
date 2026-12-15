package com.cu.identityhub.admin.permission;

import com.cu.identityhub.admin.application.dto.DepartmentOptionResp;
import com.cu.identityhub.admin.application.dto.UserOptionResp;
import com.cu.identityhub.admin.department.DepartmentAdminService;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.userdirectory.UserQuery;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限详情页选择器接口：按功能授权管理操作判定，只返回最小投影选项（授权对话框与预览共用）。
 *
 * @author kewen
 * @since 2026-12-15
 */
@RestController
@RequestMapping("/api/admin/v1/permission-systems/{systemId}/selection")
public class PermissionSelectionController {

    /** 用户管理面服务（数据来源，投影在本层收窄）。 */
    private final UserAdminService userAdminService;

    /** 组织管理面服务（数据来源，投影在本层收窄）。 */
    private final DepartmentAdminService departmentAdminService;

    /**
     * 构造选择器控制器。
     *
     * @param userAdminService       用户管理面服务
     * @param departmentAdminService 组织管理面服务
     */
    public PermissionSelectionController(UserAdminService userAdminService,
                                         DepartmentAdminService departmentAdminService) {
        this.userAdminService = userAdminService;
        this.departmentAdminService = departmentAdminService;
    }

    /** 用户选项：排除已归档用户，关键字由用户查询服务匹配。 */
    @GetMapping("/users")
    @AdminFunction(function = "authz-grant", operation = "read")
    public ApiResult<List<UserOptionResp>> userOptions(
            @PathVariable long systemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "200") int limit) {
        return ApiResult.ok(userAdminService.list(
                        new UserQuery(keyword, null, true, null, null, null, false, 1, limit))
                .items().stream()
                .map(u -> new UserOptionResp(u.id(), u.employeeNo(), u.username(), u.name(), u.displayName()))
                .toList());
    }

    /** 部门选项：关键字在本层按编码或名称过滤。 */
    @GetMapping("/departments")
    @AdminFunction(function = "authz-grant", operation = "read")
    public ApiResult<List<DepartmentOptionResp>> departmentOptions(
            @PathVariable long systemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(departmentAdminService.list(includeArchived).stream()
                .filter(d -> keyword == null || keyword.isBlank()
                        || contains(d.deptCode(), keyword) || contains(d.name(), keyword))
                .map(d -> new DepartmentOptionResp(d.id(), d.deptCode(), d.name()))
                .toList());
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }
}
