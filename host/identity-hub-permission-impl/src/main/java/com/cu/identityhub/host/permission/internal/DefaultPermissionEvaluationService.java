package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionPreview;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 授权判定的默认实现：用户主体装载、操作判定和菜单过滤。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class DefaultPermissionEvaluationService implements PermissionEvaluationService {

    /** 服务日志：只记语法非法主体的跳过计数，不记主体 code 原值（可能含个人信息）。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultPermissionEvaluationService.class);

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 用户目录。 */
    private final UserDirectory userDirectory;

    /** 组织机构只读目录。 */
    private final OrganizationDirectory organizationDirectory;

    /** 操作目录编解码器。 */
    private final OperationCatalogCodec operationCodec;

    public DefaultPermissionEvaluationService(AuthzRepository repository,
                                       UserDirectory userDirectory,
                                       OrganizationDirectory organizationDirectory,
                                       OperationCatalogCodec operationCodec) {
        this.repository = repository;
        this.userDirectory = userDirectory;
        this.organizationDirectory = organizationDirectory;
        this.operationCodec = operationCodec;
    }

    @Override
    public List<String> listSubjects(long systemId, String employeeNo) {
        PermissionSystemView system = requireSystem(systemId);
        if (!system.enabled()) {
            return List.of();
        }
        return loadSubjects(system, employeeNo);
    }

    @Override
    public List<String> listSubjectsByUserId(long systemId, long userId) {
        // 先按主键解析工号再复用按工号装载，保证两种入口语义永远一致（与 previewByUserId 同径）。
        UserView user = userDirectory.findById(userId).orElse(null);
        if (user == null) {
            return List.of();
        }
        return listSubjects(systemId, user.getEmployeeNo());
    }

    @Override
    public boolean hasOperation(long systemId, String employeeNo, String functionCode, String operationCode) {
        if (functionCode == null || functionCode.isBlank() || operationCode == null || operationCode.isBlank()) {
            return false;
        }
        PermissionSystemView system = repository.findPermissionSystem(systemId).orElse(null);
        if (system == null || !system.enabled()) {
            return false;
        }
        FunctionView function = repository.findFunctionByCode(systemId, functionCode).orElse(null);
        if (function == null || function.deleted() || !function.enabled()) {
            return false;
        }
        if (!"*".equals(operationCode) && !operationCodec.containsOperation(function.operations(), operationCode)) {
            return false;
        }
        Set<String> subjects = new LinkedHashSet<>(loadSubjects(system, employeeNo));
        if (subjects.isEmpty()) {
            return false;
        }
        return repository.listGrants(systemId, function.id(), null).stream()
                .anyMatch(grant -> subjects.contains(grant.subject())
                        && ("*".equals(grant.operationCode()) || grant.operationCode().equals(operationCode)));
    }

    @Override
    public boolean hasOperationByUserId(long systemId, long userId, String functionCode, String operationCode) {
        // 先按主键解析工号再复用按工号判定，保证两种入口语义永远一致；
        // 主键命中的用户不可用时直接失败关闭，不再按工号重新装载（避免两次装载状态不一致）。
        UserView user = userDirectory.findById(userId).orElse(null);
        if (user == null || user.isArchived() || !user.isEnabled() || user.isLocked()) {
            return false;
        }
        return hasOperation(systemId, user.getEmployeeNo(), functionCode, operationCode);
    }

    @Override
    public List<AllowedOperation> listAllowedOperations(long systemId, String employeeNo) {
        PermissionSystemView system = repository.findPermissionSystem(systemId).orElse(null);
        if (system == null || !system.enabled()) {
            return List.of();
        }
        Set<String> subjects = new LinkedHashSet<>(loadSubjects(system, employeeNo));
        if (subjects.isEmpty()) {
            return List.of();
        }
        Map<Long, List<GrantView>> grantsByFunction = grantsByFunction(systemId);
        List<AllowedOperation> allowed = new ArrayList<>();
        for (FunctionView function : repository.listFunctions(systemId, false)) {
            if (!function.enabled()) {
                continue;
            }
            List<GrantView> grants = grantsByFunction.getOrDefault(function.id(), List.of()).stream()
                    .filter(grant -> subjects.contains(grant.subject()))
                    .toList();
            if (grants.isEmpty()) {
                continue;
            }
            boolean all = grants.stream().anyMatch(grant -> "*".equals(grant.operationCode()));
            if (all) {
                if (function.operations().isEmpty()) {
                    allowed.add(new AllowedOperation(function.code(), "*"));
                } else {
                    for (FunctionOperation operation : function.operations()) {
                        allowed.add(new AllowedOperation(function.code(), operation.code()));
                    }
                }
            } else {
                for (GrantView grant : grants) {
                    if (operationCodec.containsOperation(function.operations(), grant.operationCode())) {
                        allowed.add(new AllowedOperation(function.code(), grant.operationCode()));
                    }
                }
            }
        }
        return allowed.stream()
                .distinct()
                .sorted(Comparator.comparing(AllowedOperation::functionCode)
                        .thenComparing(AllowedOperation::operationCode))
                .toList();
    }

    @Override
    public PermissionPreview preview(long systemId, String employeeNo) {
        List<String> subjects = listSubjects(systemId, employeeNo);
        List<AllowedOperation> operations = listAllowedOperations(systemId, employeeNo);
        List<MenuNode> menus = filterMenus(systemId, employeeNo);
        return new PermissionPreview(systemId, employeeNo, subjects, operations, menus);
    }

    @Override
    public PermissionPreview previewByUserId(long systemId, long userId) {
        UserView user = userDirectory.findById(userId).orElse(null);
        if (user == null) {
            return new PermissionPreview(systemId, null, List.of(), List.of(), List.of());
        }
        return preview(systemId, user.getEmployeeNo());
    }

    @Override
    public List<MenuNode> filterMenus(long systemId, String employeeNo) {
        PermissionSystemView system = repository.findPermissionSystem(systemId).orElse(null);
        if (system == null || !system.enabled()) {
            return List.of();
        }
        Set<String> subjects = new LinkedHashSet<>(loadSubjects(system, employeeNo));
        if (subjects.isEmpty()) {
            return List.of();
        }
        List<MenuView> menus = repository.listMenus(systemId, false);
        Map<Long, FunctionView> functions = new HashMap<>();
        for (FunctionView function : repository.listFunctions(systemId, false)) {
            functions.put(function.id(), function);
        }
        Map<Long, List<GrantView>> grantsByFunction = grantsByFunction(systemId);
        Map<Long, List<MenuView>> childrenByParent = new LinkedHashMap<>();
        for (MenuView menu : menus) {
            long parentId = menu.parentId() == null ? 0L : menu.parentId();
            childrenByParent.computeIfAbsent(parentId, key -> new ArrayList<>()).add(menu);
        }
        List<MenuNode> result = new ArrayList<>();
        for (MenuView menu : menus) {
            long parentId = menu.parentId() == null ? 0L : menu.parentId();
            if (parentId == 0L) {
                MenuNode node = filterNode(menu, childrenByParent, functions, grantsByFunction, subjects);
                if (node != null) {
                    result.add(node);
                }
            }
        }
        return result;
    }

    private MenuNode filterNode(MenuView menu, Map<Long, List<MenuView>> childrenByParent,
                                Map<Long, FunctionView> functions,
                                Map<Long, List<GrantView>> grantsByFunction,
                                Set<String> subjects) {
        if (menu.deleted()) {
            return null;
        }
        if (menu.functionId() != null) {
            FunctionView function = functions.get(menu.functionId());
            if (function == null || function.deleted() || !function.enabled()) {
                return null;
            }
            if (!hasGrant(function, menu.operationCode(), grantsByFunction.getOrDefault(function.id(), List.of()),
                    subjects)) {
                return null;
            }
        } else if (!"DIRECTORY".equals(menu.type())) {
            // 无功能绑定的页面/按钮/外链节点没有判定依据，一律失败关闭；仅目录可无功能存在（须有可见后代）。
            return null;
        } else {
            List<MenuNode> children = filteredChildren(menu, childrenByParent, functions, grantsByFunction, subjects);
            if (children.isEmpty()) {
                return null;
            }
            return toNode(menu, children);
        }
        List<MenuNode> children = filteredChildren(menu, childrenByParent, functions, grantsByFunction, subjects);
        return toNode(menu, children);
    }

    private List<MenuNode> filteredChildren(MenuView menu, Map<Long, List<MenuView>> childrenByParent,
                                            Map<Long, FunctionView> functions,
                                            Map<Long, List<GrantView>> grantsByFunction,
                                            Set<String> subjects) {
        List<MenuNode> children = new ArrayList<>();
        for (MenuView child : childrenByParent.getOrDefault(menu.id(), List.of())) {
            MenuNode node = filterNode(child, childrenByParent, functions, grantsByFunction, subjects);
            if (node != null) {
                children.add(node);
            }
        }
        return children;
    }

    private boolean hasGrant(FunctionView function, String operationCode,
                             List<GrantView> grants, Set<String> subjects) {
        if (operationCode != null && !"*".equals(operationCode)
                && !operationCodec.containsOperation(function.operations(), operationCode)) {
            return false;
        }
        for (GrantView grant : grants) {
            if (!subjects.contains(grant.subject())) {
                continue;
            }
            if (operationCode == null || "*".equals(operationCode) || "*".equals(grant.operationCode())
                    || operationCode.equals(grant.operationCode())) {
                return true;
            }
        }
        return false;
    }

    private Map<Long, List<GrantView>> grantsByFunction(long systemId) {
        Map<Long, List<GrantView>> result = new HashMap<>();
        for (GrantView grant : repository.listGrants(systemId, null, null)) {
            result.computeIfAbsent(grant.functionId(), key -> new ArrayList<>()).add(grant);
        }
        return result;
    }

    private List<String> loadSubjects(PermissionSystemView system, String employeeNo) {
        if (employeeNo == null || employeeNo.isBlank()) {
            return List.of();
        }
        UserView user = userDirectory.findByEmployeeNo(employeeNo).orElse(null);
        if (user == null || user.isArchived() || !user.isEnabled() || user.isLocked()) {
            return List.of();
        }
        Set<String> subjects = new LinkedHashSet<>();
        String prefix = system.code();
        int skipped = 0;
        // 逐主体失败关闭：任一 code 语法非法（存量脏数据）只跳过该主体，不得让整次装载抛错。
        if (!tryAddSubject(subjects, null, PermissionSubjectType.USER, user.getEmployeeNo())) {
            skipped++;
        }
        List<RoleView> roles = repository.listUserRoles(system.id(), user.getId()).stream()
                .filter(RoleView::enabled)
                .toList();
        for (RoleView role : roles) {
            if (!tryAddSubject(subjects, prefix, PermissionSubjectType.ROLE, role.code())) {
                skipped++;
            }
        }
        List<DepartmentIdentity> depts = organizationDirectory.listUserDepartments(user.getId());
        for (DepartmentIdentity dept : depts) {
            if (!tryAddSubject(subjects, null, PermissionSubjectType.DEPT, dept.deptCode())) {
                skipped++;
            }
            for (DepartmentIdentity ancestor : organizationDirectory.listAncestors(dept.id())) {
                if (!tryAddSubject(subjects, null, PermissionSubjectType.RELATIONDEPT, ancestor.deptCode())) {
                    skipped++;
                }
            }
            for (RoleView role : roles) {
                if (!tryAddSubject(subjects, prefix, PermissionSubjectType.DEPT_ROLE, dept.deptCode(), role.code())) {
                    skipped++;
                }
            }
        }
        if (skipped > 0) {
            // 只记计数与系统主键：employeeNo/deptCode 原值可能含个人信息，禁止进日志。
            log.warn("loadSubjects skipped {} syntactically invalid subjects for systemId={}", skipped, system.id());
        }
        return List.copyOf(subjects);
    }

    /**
     * 尝试按标准语法装载一个主体：系统 code 与各业务 code 须全部通过 {@link AuthzCode} 语法，
     * 否则跳过该主体并返回 false（调用方汇总计数后只记计数日志）。
     */
    private static boolean tryAddSubject(Set<String> subjects, String systemCode,
                                         PermissionSubjectType type, String... codes) {
        if (systemCode != null && !AuthzCode.isValid(systemCode)) {
            return false;
        }
        for (String code : codes) {
            if (!AuthzCode.isValid(code)) {
                return false;
            }
        }
        subjects.add(formatSubject(systemCode, type, codes));
        return true;
    }

    /** 按标准语法格式化主体（类型打头），禁止在装载处手工拼串。 */
    private static String formatSubject(String systemCode, PermissionSubjectType type, String... codes) {
        return PermissionSubjectCodec.format(new PermissionSubject(systemCode, type, List.of(codes)));
    }

    private PermissionSystemView requireSystem(long systemId) {
        return repository.findPermissionSystem(systemId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                        "systemId", "systemId: NOT_FOUND"));
    }

    private MenuNode toNode(MenuView menu, List<MenuNode> children) {
        return new MenuNode(menu.id(), menu.systemId(), menu.parentId(), menu.code(), menu.name(), menu.type(),
                menu.path(), menu.redirect(), menu.component(), menu.icon(), menu.sortOrder(), menu.hidden(),
                menu.meta(), menu.functionId(), menu.operationCode(), menu.description(), menu.deleted(),
                menu.createdAt(), menu.updatedAt(), children);
    }
}
