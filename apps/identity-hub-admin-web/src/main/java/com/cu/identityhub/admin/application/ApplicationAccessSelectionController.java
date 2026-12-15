package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.ApplicationOptionResp;
import com.cu.identityhub.admin.application.dto.DepartmentOptionResp;
import com.cu.identityhub.admin.application.dto.UserOptionResp;
import com.cu.identityhub.admin.department.DepartmentAdminService;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.userdirectory.UserQuery;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应用准入页选择器接口：按准入管理操作判定，只返回最小投影选项，不暴露各域完整管理视图。
 *
 * @author kewen
 * @since 2026-12-15
 */
@RestController
@RequestMapping("/api/admin/v1/application-access")
public class ApplicationAccessSelectionController {

    /** 用户管理面服务（数据来源，投影在本层收窄）。 */
    private final UserAdminService userAdminService;

    /** 组织管理面服务（数据来源，投影在本层收窄）。 */
    private final DepartmentAdminService departmentAdminService;

    /** 应用实例管理面服务（数据来源，投影在本层收窄）。 */
    private final ApplicationPluginInstanceAdminService applicationAdminService;

    /**
     * 构造选择器控制器。
     *
     * @param userAdminService        用户管理面服务
     * @param departmentAdminService  组织管理面服务
     * @param applicationAdminService 应用实例管理面服务
     */
    public ApplicationAccessSelectionController(UserAdminService userAdminService,
                                                DepartmentAdminService departmentAdminService,
                                                ApplicationPluginInstanceAdminService applicationAdminService) {
        this.userAdminService = userAdminService;
        this.departmentAdminService = departmentAdminService;
        this.applicationAdminService = applicationAdminService;
    }

    /** 用户选项：排除已归档用户，关键字由用户查询服务匹配。 */
    @GetMapping("/user-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<UserOptionResp>> userOptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "200") int limit) {
        return ApiResult.ok(userAdminService.list(
                        new UserQuery(keyword, null, true, null, null, null, false, 1, limit))
                .items().stream()
                .map(u -> new UserOptionResp(u.id(), u.employeeNo(), u.username(), u.name(), u.displayName()))
                .toList());
    }

    /** 部门选项：关键字在本层按编码或名称过滤。 */
    @GetMapping("/department-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<DepartmentOptionResp>> departmentOptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(departmentAdminService.list(includeArchived).stream()
                .filter(d -> keyword == null || keyword.isBlank()
                        || contains(d.deptCode(), keyword) || contains(d.name(), keyword))
                .map(d -> new DepartmentOptionResp(d.id(), d.deptCode(), d.name()))
                .toList());
    }

    /** 应用选项：关键字在本层按实例标识或名称过滤。 */
    @GetMapping("/application-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<ApplicationOptionResp>> applicationOptions(
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(applicationAdminService.listInstances().stream()
                .filter(a -> keyword == null || keyword.isBlank()
                        || contains(a.applicationPluginInstanceId(), keyword) || contains(a.name(), keyword))
                .map(a -> new ApplicationOptionResp(
                        a.applicationPluginInstanceId(), a.name(), a.systemId()))
                .toList());
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }
}
