package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.AddApplicationAccessGrantReq;
import com.cu.identityhub.admin.application.dto.ApplicationAccessGrantResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.application.AddApplicationAccessGrantCommand;
import com.cu.identityhub.host.application.ApplicationAccessGrantService;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 应用准入维护服务：请求映射、主体类型解析与展示名解析；准入业务规则由应用域服务承载。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Service
public class ApplicationAccessAdminService {

    /** 应用准入维护服务（域规则承载方）。 */
    private final ApplicationAccessGrantService grantService;

    /** 用户只读目录（展示名解析）。 */
    private final UserDirectory userDirectory;

    /** 组织机构只读目录（展示名解析）。 */
    private final OrganizationDirectory organizationDirectory;

    /** 权限系统服务（按 code 解析系统以取角色展示名）。 */
    private final PermissionSystemService permissionSystemService;

    /** 角色服务（展示名解析）。 */
    private final RoleService roleService;

    public ApplicationAccessAdminService(ApplicationAccessGrantService grantService,
                                         UserDirectory userDirectory,
                                         OrganizationDirectory organizationDirectory,
                                         PermissionSystemService permissionSystemService,
                                         RoleService roleService) {
        this.grantService = grantService;
        this.userDirectory = userDirectory;
        this.organizationDirectory = organizationDirectory;
        this.permissionSystemService = permissionSystemService;
        this.roleService = roleService;
    }

    /**
     * 列出应用准入行并解析展示名。
     *
     * @param instanceId 应用实例业务标识
     * @return 准入行响应列表
     */
    public List<ApplicationAccessGrantResp> list(String instanceId) {
        DisplayResolver resolver = new DisplayResolver();
        return grantService.list(instanceId).stream().map(resolver::toResp).toList();
    }

    /**
     * 新增准入行。
     *
     * @param instanceId 应用实例业务标识
     * @param request    新增请求（结构化主键选择）
     * @return 落库后的准入行响应
     * @throws BusinessException 主体类型非法或域规则拒绝时抛出
     */
    public ApplicationAccessGrantResp add(String instanceId, AddApplicationAccessGrantReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request: REQUIRED");
        }
        ApplicationAccessSubjectType type;
        try {
            type = ApplicationAccessSubjectType.valueOf(request.subjectType());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "subjectType: INVALID");
        }
        ApplicationAccessGrantBo grant = grantService.add(instanceId,
                new AddApplicationAccessGrantCommand(type, request.userId(), request.deptId(), request.roleId()));
        return new DisplayResolver().toResp(grant);
    }

    /**
     * 删除准入行。
     *
     * @param instanceId 应用实例业务标识
     * @param grantId    准入行主键
     */
    public void delete(String instanceId, long grantId) {
        grantService.delete(instanceId, grantId);
    }

    /** 展示名解析器：单次请求内缓存用户/部门/角色名称，避免逐行重复查询。 */
    private class DisplayResolver {

        /** 用户工号到展示名缓存。 */
        private final Map<String, String> userNames = new HashMap<>();

        /** 部门 code 到展示名缓存。 */
        private final Map<String, String> deptNames = new HashMap<>();

        /** 系统 code + 角色 code 到展示名缓存。 */
        private final Map<String, String> roleNames = new HashMap<>();

        ApplicationAccessGrantResp toResp(ApplicationAccessGrantBo grant) {
            PermissionSubject subject;
            try {
                subject = PermissionSubjectCodec.parse(grant.getSubject());
            } catch (PermissionException e) {
                // 损坏行原样回显表达式，不生成展示名（判定侧按不命中处理）。
                return new ApplicationAccessGrantResp(grant.getId(), null, grant.getSubject(), null, null);
            }
            return new ApplicationAccessGrantResp(grant.getId(), subject.type().name(), grant.getSubject(),
                    subject.systemCode(), displayName(subject));
        }

        private String displayName(PermissionSubject subject) {
            return switch (subject.type()) {
                case USER -> userName(subject.codes().get(0));
                case DEPT, RELATIONDEPT -> deptName(subject.codes().get(0));
                case ROLE -> roleName(subject.systemCode(), subject.codes().get(0));
                case DEPT_ROLE -> deptName(subject.codes().get(0)) + " · "
                        + roleName(subject.systemCode(), subject.codes().get(1));
            };
        }

        private String userName(String employeeNo) {
            return userNames.computeIfAbsent(employeeNo, code -> userDirectory.findByEmployeeNo(code)
                    .map(user -> user.getDisplayName() != null ? user.getDisplayName() : code)
                    .orElse(code));
        }

        private String deptName(String deptCode) {
            return deptNames.computeIfAbsent(deptCode, code -> organizationDirectory.findByCode(code)
                    .map(dept -> dept.name())
                    .orElse(code));
        }

        private String roleName(String systemCode, String roleCode) {
            String key = systemCode + ":" + roleCode;
            return roleNames.computeIfAbsent(key, ignored -> permissionSystemService.list().stream()
                    .filter(system -> system.code().equals(systemCode))
                    .findFirst()
                    .flatMap(system -> roleService.list(system.id()).stream()
                            .filter(role -> role.code().equals(roleCode))
                            .findFirst())
                    .map(role -> role.name())
                    .orElse(roleCode));
        }
    }
}
