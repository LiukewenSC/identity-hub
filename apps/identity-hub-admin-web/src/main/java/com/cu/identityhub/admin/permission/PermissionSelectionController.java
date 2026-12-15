package com.cu.identityhub.admin.permission;

import com.cu.identityhub.admin.application.SelectionOptionsAdminService;
import com.cu.identityhub.admin.application.dto.DepartmentOptionResp;
import com.cu.identityhub.admin.application.dto.UserOptionResp;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.permission.PermissionSystemService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限详情页选择器接口：按功能授权管理操作判定，只返回最小投影选项（授权对话框与预览共用）。
 * 路径中的 systemId 是详情页上下文、选项本身是全局池，但仍校验该系统存在，
 * 避免任意拼错的路径值静默返回选项、掩盖调用方问题。
 *
 * @author kewen
 * @since 2026-12-15
 */
@RestController
@RequestMapping("/api/admin/v1/permission-systems/{systemId}/selection")
public class PermissionSelectionController {

    /** 选择器选项共用服务（数据来源，投影在该层收窄）。 */
    private final SelectionOptionsAdminService selectionOptions;

    /** 权限系统服务（路径系统存在性校验）。 */
    private final PermissionSystemService systemService;

    /**
     * 构造选择器控制器。
     *
     * @param selectionOptions 选择器选项共用服务
     * @param systemService    权限系统服务
     */
    public PermissionSelectionController(SelectionOptionsAdminService selectionOptions,
                                         PermissionSystemService systemService) {
        this.selectionOptions = selectionOptions;
        this.systemService = systemService;
    }

    /** 用户选项：排除已归档用户，关键字由用户查询服务匹配。 */
    @GetMapping("/users")
    @AdminFunction(function = "authz-grant", operation = "read")
    public ApiResult<List<UserOptionResp>> userOptions(
            @PathVariable long systemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "200") int limit) {
        requireSystem(systemId);
        return ApiResult.ok(selectionOptions.userOptions(keyword, limit));
    }

    /** 部门选项：关键字按编码或名称过滤。 */
    @GetMapping("/departments")
    @AdminFunction(function = "authz-grant", operation = "read")
    public ApiResult<List<DepartmentOptionResp>> departmentOptions(
            @PathVariable long systemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        requireSystem(systemId);
        return ApiResult.ok(selectionOptions.departmentOptions(keyword, includeArchived));
    }

    /** 校验路径系统存在；不存在时由权限系统服务按 NOT_FOUND 拒绝，不返回任何选项。 */
    private void requireSystem(long systemId) {
        systemService.get(systemId);
    }
}
