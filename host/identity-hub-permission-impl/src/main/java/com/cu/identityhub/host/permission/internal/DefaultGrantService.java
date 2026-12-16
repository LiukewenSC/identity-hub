package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AddGrantCommand;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantItem;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 功能授权管理的默认实现：主体解析、系统一致性、操作目录和角色批量替换。
 *
 * @author kewen
 * @since 2026-12-10
 */
public class DefaultGrantService implements GrantService {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 用户目录。 */
    private final UserDirectory userDirectory;

    /** 组织机构只读目录。 */
    private final OrganizationDirectory organizationDirectory;

    /** 操作目录编解码器。 */
    private final OperationCatalogCodec operationCodec;

    /** 内置系统管理员保护校验点（种子通配授权不可删/不可整表替换）。 */
    private final PlatformAdminProtection platformAdminProtection;

    public DefaultGrantService(AuthzRepository repository,
                                  UserDirectory userDirectory,
                                  OrganizationDirectory organizationDirectory,
                                  OperationCatalogCodec operationCodec) {
        this.repository = repository;
        this.userDirectory = userDirectory;
        this.organizationDirectory = organizationDirectory;
        this.operationCodec = operationCodec;
        this.platformAdminProtection = new PlatformAdminProtection(repository, userDirectory);
    }

    @Override
    public List<GrantView> list(long systemId, Long functionId, Long roleId) {
        requireSystem(systemId);
        return repository.listGrants(systemId, functionId, roleId);
    }

    @Override
    public GrantView add(long systemId, AddGrantCommand command) {
        PermissionSystemView system = requireSystem(systemId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        long functionId = Validation.requireId(command.functionId(), "functionId");
        FunctionView function = requireGrantableFunction(systemId, functionId);
        String operationCode = requireOperation(function, command.operationCode());
        String subject = validateAndCanonicalizeSubject(system, command.subject());
        if (repository.existsGrant(systemId, functionId, operationCode, subject)) {
            throw new PermissionException(PermissionSystemErrors.GRANT_ALREADY_EXISTS,
                    "grant", "grant: ALREADY_EXISTS");
        }
        try {
            return repository.insertGrant(systemId, functionId, operationCode, subject,
                    Validation.optionalText(command.description(), "description", 255));
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new PermissionException(PermissionSystemErrors.GRANT_ALREADY_EXISTS,
                    "grant", "grant: ALREADY_EXISTS");
        }
    }

    @Override
    public void delete(long systemId, long grantId) {
        PermissionSystemView system = requireSystem(systemId);
        GrantView grant = repository.findGrant(systemId, grantId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.GRANT_NOT_FOUND,
                        "grantId", "grantId: NOT_FOUND"));
        platformAdminProtection.assertGrantDeletable(system, grant);
        repository.deleteGrant(systemId, grantId);
    }

    @Override
    @Transactional
    public List<GrantView> replaceRoleGrants(long systemId, long roleId, List<GrantItem> grants) {
        PermissionSystemView system = requireSystem(systemId);
        RoleView role = repository.findRole(systemId, roleId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.ROLE_NOT_FOUND,
                        "roleId", "roleId: NOT_FOUND"));
        platformAdminProtection.assertRoleGrantsReplaceable(system, role);
        if (!role.enabled()) {
            throw new PermissionException(PermissionSystemErrors.SUBJECT_UNAVAILABLE,
                    "roleId", "roleId: DISABLED");
        }
        String subject = PermissionSubjectCodec.format(new PermissionSubject(
                system.code(), PermissionSubjectType.ROLE, List.of(role.code())));
        List<GrantItem> normalized = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        if (grants != null) {
            for (GrantItem item : grants) {
                if (item == null) {
                    throw invalid("grants", "NULL_ITEM");
                }
                long functionId = Validation.requireId(item.functionId(), "functionId");
                FunctionView function = requireGrantableFunction(systemId, functionId);
                String operationCode = requireOperation(function, item.operationCode());
                String key = functionId + "\n" + operationCode;
                if (!keys.add(key)) {
                    throw new PermissionException(PermissionSystemErrors.GRANT_ALREADY_EXISTS,
                            "grants", "grants: DUPLICATE");
                }
                normalized.add(new GrantItem(functionId, operationCode, subject,
                        Validation.optionalText(item.description(), "description", 255)));
            }
        }
        repository.deleteGrantsBySubject(systemId, subject);
        for (GrantItem item : normalized) {
            repository.insertGrant(systemId, item.functionId(), item.operationCode(), subject, item.description());
        }
        return repository.listGrants(systemId, null, roleId);
    }

    private PermissionSystemView requireSystem(long systemId) {
        return repository.findPermissionSystem(systemId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                        "systemId", "systemId: NOT_FOUND"));
    }

    private FunctionView requireGrantableFunction(long systemId, long functionId) {
        FunctionView function = repository.findFunction(systemId, functionId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.FUNCTION_NOT_FOUND,
                        "functionId", "functionId: NOT_FOUND"));
        if (function.deleted()) {
            throw new PermissionException(PermissionSystemErrors.FUNCTION_NOT_FOUND,
                    "functionId", "functionId: DELETED");
        }
        if (!function.enabled()) {
            throw new PermissionException(PermissionSystemErrors.FUNCTION_DISABLED,
                    "functionId", "functionId: DISABLED");
        }
        return function;
    }

    private String requireOperation(FunctionView function, String operationCode) {
        if ("*".equals(operationCode)) {
            return "*";
        }
        AuthzCode.requireValid(operationCode, "operationCode");
        if (!operationCodec.containsOperation(function.operations(), operationCode)) {
            throw new PermissionException(PermissionSystemErrors.INVALID_OPERATION,
                    "operationCode", "operationCode: NOT_IN_CATALOG");
        }
        return operationCode;
    }

    private String validateAndCanonicalizeSubject(PermissionSystemView system, String value) {
        PermissionSubject subject = PermissionSubjectCodec.parse(value);
        // 仅角色型携带系统段，须与授权行所在系统一致；用户与部门型无系统段，按行系统隔离校验。
        if (subject.systemCode() != null && !subject.systemCode().equals(system.code())) {
            throw new PermissionException(PermissionSystemErrors.CROSS_SYSTEM_REFERENCE,
                    "subject", "subject.systemCode: SYSTEM_MISMATCH");
        }
        switch (subject.type()) {
            case USER -> validateUser(subject.codes().get(0));
            case ROLE -> validateRole(system.id(), subject.codes().get(0));
            case DEPT, RELATIONDEPT -> validateDepartment(subject.codes().get(0));
            case DEPT_ROLE -> {
                validateDepartment(subject.codes().get(0));
                validateRole(system.id(), subject.codes().get(1));
            }
            default -> throw new PermissionException(PermissionSystemErrors.INVALID_SUBJECT,
                    "subject.type", "subject.type: UNKNOWN");
        }
        return PermissionSubjectCodec.format(subject);
    }

    private void validateUser(String employeeNo) {
        UserView user = userDirectory.findByEmployeeNo(employeeNo)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.SUBJECT_NOT_FOUND,
                        "subject", "subject.user: NOT_FOUND"));
        if (user.isArchived()) {
            throw new PermissionException(PermissionSystemErrors.SUBJECT_UNAVAILABLE,
                    "subject", "subject.user: ARCHIVED");
        }
    }

    private void validateDepartment(String deptCode) {
        DepartmentIdentity dept = organizationDirectory.findByCode(deptCode)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.SUBJECT_NOT_FOUND,
                        "subject", "subject.dept: NOT_FOUND"));
        if (dept.archived()) {
            throw new PermissionException(PermissionSystemErrors.SUBJECT_UNAVAILABLE,
                    "subject", "subject.dept: ARCHIVED");
        }
    }

    private void validateRole(long systemId, String roleCode) {
        RoleView role = repository.findRoleByCode(systemId, roleCode)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.SUBJECT_NOT_FOUND,
                        "subject", "subject.role: NOT_FOUND"));
        if (!role.enabled()) {
            throw new PermissionException(PermissionSystemErrors.SUBJECT_UNAVAILABLE,
                    "subject", "subject.role: DISABLED");
        }
    }

    private PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_FIELD, field,
                field + ": " + error);
    }
}
