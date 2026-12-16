package com.cu.identityhub.host.permission.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.entity.AuthzFunctionEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzFunctionGrantEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzMenuEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzPermissionSystemEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzRoleEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzUserRoleEntity;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionGrantMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzMenuMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzPermissionSystemMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzRoleMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzUserRoleMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 授权仓储的 MyBatis-Plus 实现：实体只在本包内使用，向外返回公开视图。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class MybatisAuthzRepository implements AuthzRepository {

    /** 权限系统 Mapper。 */
    private final AuthzPermissionSystemMapper systemMapper;

    /** 角色 Mapper。 */
    private final AuthzRoleMapper roleMapper;

    /** 用户角色 Mapper。 */
    private final AuthzUserRoleMapper userRoleMapper;

    /** 功能 Mapper。 */
    private final AuthzFunctionMapper functionMapper;

    /** 授权 Mapper。 */
    private final AuthzFunctionGrantMapper grantMapper;

    /** 菜单 Mapper。 */
    private final AuthzMenuMapper menuMapper;

    /** 操作目录编解码器。 */
    private final OperationCatalogCodec operationCodec;

    public MybatisAuthzRepository(AuthzPermissionSystemMapper systemMapper,
                                  AuthzRoleMapper roleMapper,
                                  AuthzUserRoleMapper userRoleMapper,
                                  AuthzFunctionMapper functionMapper,
                                  AuthzFunctionGrantMapper grantMapper,
                                  AuthzMenuMapper menuMapper,
                                  OperationCatalogCodec operationCodec) {
        this.systemMapper = systemMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.functionMapper = functionMapper;
        this.grantMapper = grantMapper;
        this.menuMapper = menuMapper;
        this.operationCodec = operationCodec;
    }

    @Override
    public List<PermissionSystemView> listPermissionSystems() {
        return systemMapper.selectList(Wrappers.<AuthzPermissionSystemEntity>lambdaQuery()
                        .orderByDesc(AuthzPermissionSystemEntity::isBuiltin)
                        .orderByAsc(AuthzPermissionSystemEntity::getCode))
                .stream()
                .map(this::toView)
                .toList();
    }

    @Override
    public Optional<PermissionSystemView> findPermissionSystem(long systemId) {
        return Optional.ofNullable(systemMapper.selectById(systemId)).map(this::toView);
    }

    @Override
    public Optional<PermissionSystemView> findPermissionSystemByCode(String code) {
        return Optional.ofNullable(systemMapper.selectOne(Wrappers.<AuthzPermissionSystemEntity>lambdaQuery()
                        .eq(AuthzPermissionSystemEntity::getCode, code)))
                .map(this::toView);
    }

    @Override
    public Optional<PermissionSystemView> findBuiltinPermissionSystem() {
        return Optional.ofNullable(systemMapper.selectOne(Wrappers.<AuthzPermissionSystemEntity>lambdaQuery()
                        .eq(AuthzPermissionSystemEntity::isBuiltin, true)
                        .last("LIMIT 1")))
                .map(this::toView);
    }

    @Override
    public boolean existsPermissionSystemCode(String code) {
        return systemMapper.exists(Wrappers.<AuthzPermissionSystemEntity>lambdaQuery()
                .eq(AuthzPermissionSystemEntity::getCode, code));
    }

    @Override
    public PermissionSystemView insertPermissionSystem(CreatePermissionSystemCommand command) {
        long now = Instant.now().toEpochMilli();
        AuthzPermissionSystemEntity entity = new AuthzPermissionSystemEntity();
        entity.setCode(command.code());
        entity.setName(command.name());
        entity.setDescription(command.description());
        entity.setBuiltin(false);
        entity.setEnabled(true);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        systemMapper.insert(entity);
        return toView(entity);
    }

    @Override
    public void updatePermissionSystem(long systemId, String name, String description, boolean enabled) {
        systemMapper.update(null, Wrappers.<AuthzPermissionSystemEntity>lambdaUpdate()
                .eq(AuthzPermissionSystemEntity::getId, systemId)
                .set(AuthzPermissionSystemEntity::getName, name)
                .set(AuthzPermissionSystemEntity::getDescription, description)
                .set(AuthzPermissionSystemEntity::isEnabled, enabled)
                .set(AuthzPermissionSystemEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void deletePermissionSystem(long systemId) {
        systemMapper.deleteById(systemId);
    }

    @Override
    public List<RoleView> listRoles(long systemId) {
        return roleMapper.selectList(Wrappers.<AuthzRoleEntity>lambdaQuery()
                        .eq(AuthzRoleEntity::getSystemId, systemId)
                        .orderByAsc(AuthzRoleEntity::getCode))
                .stream()
                .map(this::toView)
                .toList();
    }

    @Override
    public Optional<RoleView> findRole(long systemId, long roleId) {
        return Optional.ofNullable(roleMapper.selectOne(Wrappers.<AuthzRoleEntity>lambdaQuery()
                        .eq(AuthzRoleEntity::getSystemId, systemId)
                        .eq(AuthzRoleEntity::getId, roleId)))
                .map(this::toView);
    }

    @Override
    public Optional<RoleView> findRoleByCode(long systemId, String code) {
        return Optional.ofNullable(roleMapper.selectOne(Wrappers.<AuthzRoleEntity>lambdaQuery()
                        .eq(AuthzRoleEntity::getSystemId, systemId)
                        .eq(AuthzRoleEntity::getCode, code)))
                .map(this::toView);
    }

    @Override
    public boolean existsRoleCode(long systemId, String code) {
        return roleMapper.exists(Wrappers.<AuthzRoleEntity>lambdaQuery()
                .eq(AuthzRoleEntity::getSystemId, systemId)
                .eq(AuthzRoleEntity::getCode, code));
    }

    @Override
    public RoleView insertRole(long systemId, CreateRoleCommand command) {
        long now = Instant.now().toEpochMilli();
        AuthzRoleEntity entity = new AuthzRoleEntity();
        entity.setSystemId(systemId);
        entity.setCode(command.code());
        entity.setName(command.name());
        entity.setDescription(command.description());
        entity.setEnabled(true);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        roleMapper.insert(entity);
        return toView(entity);
    }

    @Override
    public void updateRole(long systemId, long roleId, String name, String description, boolean enabled) {
        roleMapper.update(null, Wrappers.<AuthzRoleEntity>lambdaUpdate()
                .eq(AuthzRoleEntity::getSystemId, systemId)
                .eq(AuthzRoleEntity::getId, roleId)
                .set(AuthzRoleEntity::getName, name)
                .set(AuthzRoleEntity::getDescription, description)
                .set(AuthzRoleEntity::isEnabled, enabled)
                .set(AuthzRoleEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void deleteRole(long systemId, long roleId) {
        roleMapper.delete(Wrappers.<AuthzRoleEntity>lambdaQuery()
                .eq(AuthzRoleEntity::getSystemId, systemId)
                .eq(AuthzRoleEntity::getId, roleId));
    }

    @Override
    public List<RoleView> listUserRoles(long systemId, long userId) {
        List<Long> roleIds = userRoleMapper.selectList(Wrappers.<AuthzUserRoleEntity>lambdaQuery()
                        .eq(AuthzUserRoleEntity::getSystemId, systemId)
                        .eq(AuthzUserRoleEntity::getUserId, userId))
                .stream()
                .map(AuthzUserRoleEntity::getRoleId)
                .toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectBatchIds(roleIds).stream()
                .filter(role -> role.getSystemId().equals(systemId))
                .map(this::toView)
                .sorted((a, b) -> a.code().compareTo(b.code()))
                .toList();
    }

    @Override
    public List<Long> listUserIdsByRole(long systemId, long roleId) {
        return userRoleMapper.selectList(Wrappers.<AuthzUserRoleEntity>lambdaQuery()
                        .eq(AuthzUserRoleEntity::getSystemId, systemId)
                        .eq(AuthzUserRoleEntity::getRoleId, roleId))
                .stream()
                .map(AuthzUserRoleEntity::getUserId)
                .toList();
    }

    @Override
    public List<Long> listUserIdsByRoleForUpdate(long systemId, long roleId) {
        // 当前读（FOR UPDATE）：看到已提交最新状态并锁住关系行，守卫计数与后续写入串行一致。
        return userRoleMapper.selectList(Wrappers.<AuthzUserRoleEntity>lambdaQuery()
                        .eq(AuthzUserRoleEntity::getSystemId, systemId)
                        .eq(AuthzUserRoleEntity::getRoleId, roleId)
                        .last("FOR UPDATE"))
                .stream()
                .map(AuthzUserRoleEntity::getUserId)
                .toList();
    }

    @Override
    public void lockRoleRow(long roleId) {
        roleMapper.selectOne(Wrappers.<AuthzRoleEntity>lambdaQuery()
                .eq(AuthzRoleEntity::getId, roleId)
                .last("FOR UPDATE"));
    }

    @Override
    public void lockPermissionSystemRow(long systemId) {
        // 当前读锁定系统行：同系统菜单写串行在该行上，持锁后建立的快照读能看到上一个已提交事务的层级变更。
        systemMapper.selectOne(Wrappers.<AuthzPermissionSystemEntity>lambdaQuery()
                .eq(AuthzPermissionSystemEntity::getId, systemId)
                .last("FOR UPDATE"));
    }

    @Override
    public void deleteUserRoles(long systemId, long userId) {
        userRoleMapper.delete(Wrappers.<AuthzUserRoleEntity>lambdaQuery()
                .eq(AuthzUserRoleEntity::getSystemId, systemId)
                .eq(AuthzUserRoleEntity::getUserId, userId));
    }

    @Override
    public void deleteUserRolesByRole(long systemId, long roleId) {
        userRoleMapper.delete(Wrappers.<AuthzUserRoleEntity>lambdaQuery()
                .eq(AuthzUserRoleEntity::getSystemId, systemId)
                .eq(AuthzUserRoleEntity::getRoleId, roleId));
    }

    @Override
    public void insertUserRole(long systemId, long userId, long roleId) {
        long now = Instant.now().toEpochMilli();
        AuthzUserRoleEntity entity = new AuthzUserRoleEntity();
        entity.setSystemId(systemId);
        entity.setUserId(userId);
        entity.setRoleId(roleId);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        userRoleMapper.insert(entity);
    }

    @Override
    public List<FunctionView> listFunctions(long systemId, boolean includeDeleted) {
        LambdaQueryWrapper<AuthzFunctionEntity> query = Wrappers.<AuthzFunctionEntity>lambdaQuery()
                .eq(AuthzFunctionEntity::getSystemId, systemId)
                .orderByAsc(AuthzFunctionEntity::getCode);
        if (!includeDeleted) {
            query.eq(AuthzFunctionEntity::isDeleted, false);
        }
        return functionMapper.selectList(query).stream().map(this::toView).toList();
    }

    @Override
    public Optional<FunctionView> findFunction(long systemId, long functionId) {
        return Optional.ofNullable(functionMapper.selectOne(Wrappers.<AuthzFunctionEntity>lambdaQuery()
                        .eq(AuthzFunctionEntity::getSystemId, systemId)
                        .eq(AuthzFunctionEntity::getId, functionId)))
                .map(this::toView);
    }

    @Override
    public Optional<FunctionView> findFunctionByCode(long systemId, String code) {
        return Optional.ofNullable(functionMapper.selectOne(Wrappers.<AuthzFunctionEntity>lambdaQuery()
                        .eq(AuthzFunctionEntity::getSystemId, systemId)
                        .eq(AuthzFunctionEntity::getCode, code)))
                .map(this::toView);
    }

    @Override
    public boolean existsFunctionCode(long systemId, String code) {
        return functionMapper.exists(Wrappers.<AuthzFunctionEntity>lambdaQuery()
                .eq(AuthzFunctionEntity::getSystemId, systemId)
                .eq(AuthzFunctionEntity::getCode, code));
    }

    @Override
    public FunctionView insertFunction(long systemId, CreateFunctionCommand command, String operationsJson) {
        long now = Instant.now().toEpochMilli();
        AuthzFunctionEntity entity = new AuthzFunctionEntity();
        entity.setSystemId(systemId);
        entity.setCode(command.code());
        entity.setName(command.name());
        entity.setDescription(command.description());
        entity.setOperations(operationsJson);
        entity.setEnabled(true);
        entity.setDeleted(false);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        functionMapper.insert(entity);
        return toView(entity);
    }

    @Override
    public void updateFunction(long systemId, long functionId, String name, String description,
                               String operationsJson, boolean enabled) {
        functionMapper.update(null, Wrappers.<AuthzFunctionEntity>lambdaUpdate()
                .eq(AuthzFunctionEntity::getSystemId, systemId)
                .eq(AuthzFunctionEntity::getId, functionId)
                .set(AuthzFunctionEntity::getName, name)
                .set(AuthzFunctionEntity::getDescription, description)
                .set(AuthzFunctionEntity::getOperations, operationsJson)
                .set(AuthzFunctionEntity::isEnabled, enabled)
                .set(AuthzFunctionEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void setFunctionEnabled(long systemId, long functionId, boolean enabled) {
        functionMapper.update(null, Wrappers.<AuthzFunctionEntity>lambdaUpdate()
                .eq(AuthzFunctionEntity::getSystemId, systemId)
                .eq(AuthzFunctionEntity::getId, functionId)
                .set(AuthzFunctionEntity::isEnabled, enabled)
                .set(AuthzFunctionEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void softDeleteFunction(long systemId, long functionId) {
        functionMapper.update(null, Wrappers.<AuthzFunctionEntity>lambdaUpdate()
                .eq(AuthzFunctionEntity::getSystemId, systemId)
                .eq(AuthzFunctionEntity::getId, functionId)
                .set(AuthzFunctionEntity::isEnabled, false)
                .set(AuthzFunctionEntity::isDeleted, true)
                .set(AuthzFunctionEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public List<GrantView> listGrants(long systemId, Long functionId, Long roleId) {
        LambdaQueryWrapper<AuthzFunctionGrantEntity> query = Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .orderByAsc(AuthzFunctionGrantEntity::getFunctionId)
                .orderByAsc(AuthzFunctionGrantEntity::getOperationCode)
                .orderByAsc(AuthzFunctionGrantEntity::getSubject);
        if (functionId != null) {
            query.eq(AuthzFunctionGrantEntity::getFunctionId, functionId);
        }
        if (roleId != null) {
            String systemCode = systemCode(systemId);
            String roleCode = findRole(systemId, roleId).map(RoleView::code).orElse(null);
            if (roleCode == null) {
                return List.of();
            }
            query.eq(AuthzFunctionGrantEntity::getSubject, new PermissionSubject(
                    systemCode, PermissionSubjectType.ROLE, List.of(roleCode)).value());
        }
        Map<Long, String> functionCodes = functionCodes(systemId);
        return grantMapper.selectList(query).stream()
                .map(entity -> toView(entity, functionCodes.get(entity.getFunctionId())))
                .toList();
    }

    @Override
    public Optional<GrantView> findGrant(long systemId, long grantId) {
        AuthzFunctionGrantEntity entity = grantMapper.selectOne(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getId, grantId));
        if (entity == null) {
            return Optional.empty();
        }
        return Optional.of(toView(entity, functionCodes(systemId).get(entity.getFunctionId())));
    }

    @Override
    public boolean existsGrant(long systemId, long functionId, String operationCode, String subject) {
        return grantMapper.exists(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getFunctionId, functionId)
                .eq(AuthzFunctionGrantEntity::getOperationCode, operationCode)
                .eq(AuthzFunctionGrantEntity::getSubject, subject));
    }

    @Override
    public GrantView insertGrant(long systemId, long functionId, String operationCode,
                                 String subject, String description) {
        long now = Instant.now().toEpochMilli();
        AuthzFunctionGrantEntity entity = new AuthzFunctionGrantEntity();
        entity.setSystemId(systemId);
        entity.setFunctionId(functionId);
        entity.setOperationCode(operationCode);
        entity.setSubject(subject);
        entity.setDescription(description);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        grantMapper.insert(entity);
        return toView(entity, functionCodes(systemId).get(functionId));
    }

    @Override
    public void deleteGrant(long systemId, long grantId) {
        grantMapper.delete(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getId, grantId));
    }

    @Override
    public void deleteGrantsBySubject(long systemId, String subject) {
        grantMapper.delete(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getSubject, subject));
    }

    @Override
    public long countGrantsBySubject(long systemId, String subject) {
        return grantMapper.selectCount(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getSubject, subject));
    }

    @Override
    public long countGrantsByFunction(long systemId, long functionId) {
        return grantMapper.selectCount(Wrappers.<AuthzFunctionGrantEntity>lambdaQuery()
                .eq(AuthzFunctionGrantEntity::getSystemId, systemId)
                .eq(AuthzFunctionGrantEntity::getFunctionId, functionId));
    }

    @Override
    public List<MenuView> listMenus(long systemId, boolean includeDeleted) {
        LambdaQueryWrapper<AuthzMenuEntity> query = Wrappers.<AuthzMenuEntity>lambdaQuery()
                .eq(AuthzMenuEntity::getSystemId, systemId)
                .orderByAsc(AuthzMenuEntity::getSortOrder)
                .orderByAsc(AuthzMenuEntity::getId);
        if (!includeDeleted) {
            query.eq(AuthzMenuEntity::isDeleted, false);
        }
        return menuMapper.selectList(query).stream().map(this::toView).toList();
    }

    @Override
    public Optional<MenuView> findMenu(long systemId, long menuId) {
        return Optional.ofNullable(menuMapper.selectOne(Wrappers.<AuthzMenuEntity>lambdaQuery()
                        .eq(AuthzMenuEntity::getSystemId, systemId)
                        .eq(AuthzMenuEntity::getId, menuId)))
                .map(this::toView);
    }

    @Override
    public Optional<MenuView> findMenuByCode(long systemId, String code) {
        return Optional.ofNullable(menuMapper.selectOne(Wrappers.<AuthzMenuEntity>lambdaQuery()
                        .eq(AuthzMenuEntity::getSystemId, systemId)
                        .eq(AuthzMenuEntity::getCode, code)))
                .map(this::toView);
    }

    @Override
    public boolean existsMenuCode(long systemId, String code) {
        return menuMapper.exists(Wrappers.<AuthzMenuEntity>lambdaQuery()
                .eq(AuthzMenuEntity::getSystemId, systemId)
                .eq(AuthzMenuEntity::getCode, code));
    }

    @Override
    public boolean hasMenuChildren(long systemId, long menuId) {
        return menuMapper.exists(Wrappers.<AuthzMenuEntity>lambdaQuery()
                .eq(AuthzMenuEntity::getSystemId, systemId)
                .eq(AuthzMenuEntity::getParentId, menuId)
                .eq(AuthzMenuEntity::isDeleted, false));
    }

    @Override
    public MenuView insertMenu(MenuView view) {
        long now = Instant.now().toEpochMilli();
        AuthzMenuEntity entity = toEntity(view);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setDeleted(false);
        menuMapper.insert(entity);
        return toView(entity);
    }

    @Override
    public void updateMenu(MenuView view) {
        menuMapper.update(null, Wrappers.<AuthzMenuEntity>lambdaUpdate()
                .eq(AuthzMenuEntity::getSystemId, view.systemId())
                .eq(AuthzMenuEntity::getId, view.id())
                .set(AuthzMenuEntity::getParentId, view.parentId())
                .set(AuthzMenuEntity::getName, view.name())
                .set(AuthzMenuEntity::getType, view.type())
                .set(AuthzMenuEntity::getPath, view.path())
                .set(AuthzMenuEntity::getRedirect, view.redirect())
                .set(AuthzMenuEntity::getComponent, view.component())
                .set(AuthzMenuEntity::getIcon, view.icon())
                .set(AuthzMenuEntity::getSortOrder, view.sortOrder())
                .set(AuthzMenuEntity::isHidden, view.hidden())
                .set(AuthzMenuEntity::getMeta, view.meta())
                .set(AuthzMenuEntity::getFunctionId, view.functionId())
                .set(AuthzMenuEntity::getOperationCode, view.operationCode())
                .set(AuthzMenuEntity::getDescription, view.description())
                .set(AuthzMenuEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void softDeleteMenu(long systemId, long menuId) {
        menuMapper.update(null, Wrappers.<AuthzMenuEntity>lambdaUpdate()
                .eq(AuthzMenuEntity::getSystemId, systemId)
                .eq(AuthzMenuEntity::getId, menuId)
                .set(AuthzMenuEntity::isDeleted, true)
                .set(AuthzMenuEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    private String systemCode(long systemId) {
        return findPermissionSystem(systemId)
                .map(PermissionSystemView::code)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                        "systemId", "systemId: NOT_FOUND"));
    }

    private Map<Long, String> functionCodes(long systemId) {
        Map<Long, String> codes = new HashMap<>();
        for (AuthzFunctionEntity entity : functionMapper.selectList(Wrappers.<AuthzFunctionEntity>lambdaQuery()
                .eq(AuthzFunctionEntity::getSystemId, systemId))) {
            codes.put(entity.getId(), entity.getCode());
        }
        return codes;
    }

    private PermissionSystemView toView(AuthzPermissionSystemEntity entity) {
        return new PermissionSystemView(entity.getId(), entity.getCode(), entity.getName(),
                entity.getDescription(), entity.isBuiltin(), entity.isEnabled(),
                entity.getCreateTime(), entity.getUpdateTime());
    }

    private RoleView toView(AuthzRoleEntity entity) {
        return new RoleView(entity.getId(), entity.getSystemId(), entity.getCode(), entity.getName(),
                entity.getDescription(), entity.isEnabled(), entity.getCreateTime(), entity.getUpdateTime());
    }

    private FunctionView toView(AuthzFunctionEntity entity) {
        return new FunctionView(entity.getId(), entity.getSystemId(), entity.getCode(), entity.getName(),
                entity.getDescription(), operationCodec.parse(entity.getOperations()), entity.isEnabled(),
                entity.isDeleted(), entity.getCreateTime(), entity.getUpdateTime());
    }

    private GrantView toView(AuthzFunctionGrantEntity entity, String functionCode) {
        return new GrantView(entity.getId(), entity.getSystemId(), entity.getFunctionId(), functionCode,
                entity.getOperationCode(), entity.getSubject(), entity.getDescription(),
                entity.getCreateTime(), entity.getUpdateTime());
    }

    private MenuView toView(AuthzMenuEntity entity) {
        return new MenuView(entity.getId(), entity.getSystemId(), entity.getParentId(), entity.getCode(),
                entity.getName(), entity.getType(), entity.getPath(), entity.getRedirect(), entity.getComponent(),
                entity.getIcon(), entity.getSortOrder(), entity.isHidden(), entity.getMeta(), entity.getFunctionId(),
                entity.getOperationCode(), entity.getDescription(), entity.isDeleted(),
                entity.getCreateTime(), entity.getUpdateTime());
    }

    private AuthzMenuEntity toEntity(MenuView view) {
        AuthzMenuEntity entity = new AuthzMenuEntity();
        entity.setId(view.id() == 0 ? null : view.id());
        entity.setSystemId(view.systemId());
        entity.setParentId(view.parentId() == null ? 0L : view.parentId());
        entity.setCode(view.code());
        entity.setName(view.name());
        entity.setType(view.type());
        entity.setPath(view.path());
        entity.setRedirect(view.redirect());
        entity.setComponent(view.component());
        entity.setIcon(view.icon());
        entity.setSortOrder(view.sortOrder());
        entity.setHidden(view.hidden());
        entity.setMeta(view.meta());
        entity.setFunctionId(view.functionId());
        entity.setOperationCode(view.operationCode());
        entity.setDescription(view.description());
        entity.setDeleted(view.deleted());
        entity.setCreateTime(view.createdAt());
        entity.setUpdateTime(view.updatedAt());
        return entity;
    }
}
