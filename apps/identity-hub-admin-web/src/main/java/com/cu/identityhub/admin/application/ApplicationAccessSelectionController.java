package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.ApplicationOptionResp;
import com.cu.identityhub.admin.application.dto.DepartmentOptionResp;
import com.cu.identityhub.admin.application.dto.UserOptionResp;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.core.web.ApiResult;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应用准入页选择器接口：按准入管理操作判定，只返回最小投影选项，不暴露各域完整管理视图。
 * 选项投影由共用服务单点实现，本类只保留端点与功能判定。
 *
 * @author kewen
 * @since 2026-12-15
 */
@RestController
@RequestMapping("/api/admin/v1/application-access")
public class ApplicationAccessSelectionController {

    /** 选择器选项共用服务（数据来源，投影在该层收窄）。 */
    private final SelectionOptionsAdminService selectionOptions;

    /**
     * 构造选择器控制器。
     *
     * @param selectionOptions 选择器选项共用服务
     */
    public ApplicationAccessSelectionController(SelectionOptionsAdminService selectionOptions) {
        this.selectionOptions = selectionOptions;
    }

    /** 用户选项：排除已归档用户，关键字由用户查询服务匹配。 */
    @GetMapping("/user-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<UserOptionResp>> userOptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "200") int limit) {
        return ApiResult.ok(selectionOptions.userOptions(keyword, limit));
    }

    /** 部门选项：关键字按编码或名称过滤。 */
    @GetMapping("/department-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<DepartmentOptionResp>> departmentOptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResult.ok(selectionOptions.departmentOptions(keyword, includeArchived));
    }

    /** 应用选项：关键字按实例标识或名称过滤。 */
    @GetMapping("/application-options")
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<ApplicationOptionResp>> applicationOptions(
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(selectionOptions.applicationOptions(keyword));
    }
}
