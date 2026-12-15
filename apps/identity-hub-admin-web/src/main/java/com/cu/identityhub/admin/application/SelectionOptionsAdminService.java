package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.ApplicationOptionResp;
import com.cu.identityhub.admin.application.dto.DepartmentOptionResp;
import com.cu.identityhub.admin.application.dto.UserOptionResp;
import com.cu.identityhub.admin.department.DepartmentAdminService;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.host.userdirectory.UserQuery;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 选择器选项共用服务：用户、部门与应用选项的最小投影单点实现，供应用准入页与权限详情页共用。
 * 各控制器的功能判定标注保留在端点上，本类只做数据查询与投影，不做授权判定。
 *
 * @author kewen
 * @since 2026-12-15
 */
@Service
public class SelectionOptionsAdminService {

    /** 用户管理面服务（数据来源，投影在本层收窄）。 */
    private final UserAdminService userAdminService;

    /** 组织管理面服务（数据来源，投影在本层收窄）。 */
    private final DepartmentAdminService departmentAdminService;

    /** 应用实例管理面服务（数据来源，投影在本层收窄）。 */
    private final ApplicationPluginInstanceAdminService applicationAdminService;

    /**
     * 构造选择器选项共用服务。
     *
     * @param userAdminService        用户管理面服务
     * @param departmentAdminService  组织管理面服务
     * @param applicationAdminService 应用实例管理面服务
     */
    public SelectionOptionsAdminService(UserAdminService userAdminService,
                                        DepartmentAdminService departmentAdminService,
                                        ApplicationPluginInstanceAdminService applicationAdminService) {
        this.userAdminService = userAdminService;
        this.departmentAdminService = departmentAdminService;
        this.applicationAdminService = applicationAdminService;
    }

    /**
     * 用户选项：排除已归档用户，关键字由用户查询服务匹配。
     *
     * @param keyword 关键字，可空表示不过滤
     * @param limit   返回上限（由查询服务做上限钳制）
     * @return 最小投影用户选项
     */
    public List<UserOptionResp> userOptions(String keyword, int limit) {
        return userAdminService.list(
                        new UserQuery(keyword, null, true, null, null, null, false, 1, limit))
                .items().stream()
                .map(u -> new UserOptionResp(u.id(), u.employeeNo(), u.username(), u.name(), u.displayName()))
                .toList();
    }

    /**
     * 部门选项：关键字在本层按编码或名称过滤。
     *
     * @param keyword        关键字，可空或空白表示不过滤
     * @param includeArchived 是否包含已归档部门
     * @return 最小投影部门选项
     */
    public List<DepartmentOptionResp> departmentOptions(String keyword, boolean includeArchived) {
        return departmentAdminService.list(includeArchived).stream()
                .filter(d -> keyword == null || keyword.isBlank()
                        || contains(d.deptCode(), keyword) || contains(d.name(), keyword))
                .map(d -> new DepartmentOptionResp(d.id(), d.deptCode(), d.name()))
                .toList();
    }

    /**
     * 应用选项：关键字在本层按实例标识或名称过滤。
     *
     * @param keyword 关键字，可空或空白表示不过滤
     * @return 最小投影应用选项
     */
    public List<ApplicationOptionResp> applicationOptions(String keyword) {
        return applicationAdminService.listInstances().stream()
                .filter(a -> keyword == null || keyword.isBlank()
                        || contains(a.applicationPluginInstanceId(), keyword) || contains(a.name(), keyword))
                .map(a -> new ApplicationOptionResp(
                        a.applicationPluginInstanceId(), a.name(), a.systemId()))
                .toList();
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }
}
