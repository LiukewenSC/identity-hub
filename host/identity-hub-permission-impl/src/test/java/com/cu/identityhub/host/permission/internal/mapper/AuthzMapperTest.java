package com.cu.identityhub.host.permission.internal.mapper;

import com.cu.identityhub.host.permission.internal.entity.AuthzFunctionEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzFunctionGrantEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzMenuEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzPermissionSystemEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzRoleEntity;
import com.cu.identityhub.host.permission.internal.entity.AuthzUserRoleEntity;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证授权六表的 Mapper 映射、唯一键和 operations JSON 存取。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthzMapperTest {

    @Test
    void mappersPersistAuthzRowsAndEnforceUniqueKeys() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                AuthzPermissionSystemMapper.class, AuthzRoleMapper.class, AuthzUserRoleMapper.class,
                AuthzFunctionMapper.class, AuthzFunctionGrantMapper.class, AuthzMenuMapper.class);

        AuthzPermissionSystemMapper systemMapper = context.mapper(AuthzPermissionSystemMapper.class);
        AuthzPermissionSystemEntity system = new AuthzPermissionSystemEntity();
        system.setId(81001L);
        system.setCode("hr");
        system.setName("人力资源");
        system.setBuiltin(false);
        system.setEnabled(true);
        system.setCreateTime(1);
        system.setUpdateTime(1);
        systemMapper.insert(system);

        AuthzRoleMapper roleMapper = context.mapper(AuthzRoleMapper.class);
        AuthzRoleEntity role = new AuthzRoleEntity();
        role.setId(81002L);
        role.setSystemId(81001L);
        role.setCode("admin");
        role.setName("管理员");
        role.setEnabled(true);
        role.setCreateTime(1);
        role.setUpdateTime(1);
        roleMapper.insert(role);

        AuthzFunctionMapper functionMapper = context.mapper(AuthzFunctionMapper.class);
        AuthzFunctionEntity function = new AuthzFunctionEntity();
        function.setId(81003L);
        function.setSystemId(81001L);
        function.setCode("user");
        function.setName("用户管理");
        function.setOperations("[{\"code\":\"read\",\"name\":\"查看\"}]");
        function.setEnabled(true);
        function.setDeleted(false);
        function.setCreateTime(1);
        function.setUpdateTime(1);
        functionMapper.insert(function);
        assertThat(functionMapper.selectById(81003L).getOperations()).contains("\"read\"");

        AuthzFunctionGrantMapper grantMapper = context.mapper(AuthzFunctionGrantMapper.class);
        AuthzFunctionGrantEntity grant = new AuthzFunctionGrantEntity();
        grant.setId(81004L);
        grant.setSystemId(81001L);
        grant.setFunctionId(81003L);
        grant.setOperationCode("read");
        grant.setSubject("hr:ROLE:admin");
        grant.setCreateTime(1);
        grant.setUpdateTime(1);
        grantMapper.insert(grant);

        AuthzUserRoleMapper userRoleMapper = context.mapper(AuthzUserRoleMapper.class);
        AuthzUserRoleEntity userRole = new AuthzUserRoleEntity();
        userRole.setId(81005L);
        userRole.setSystemId(81001L);
        userRole.setUserId(30001L);
        userRole.setRoleId(81002L);
        userRole.setCreateTime(1);
        userRole.setUpdateTime(1);
        userRoleMapper.insert(userRole);

        AuthzMenuMapper menuMapper = context.mapper(AuthzMenuMapper.class);
        AuthzMenuEntity menu = new AuthzMenuEntity();
        menu.setId(81006L);
        menu.setSystemId(81001L);
        menu.setParentId(0L);
        menu.setCode("hr.employees");
        menu.setName("员工管理");
        menu.setType("MENU");
        menu.setPath("/hr/employees");
        menu.setSortOrder(1);
        menu.setCreateTime(1);
        menu.setUpdateTime(1);
        menuMapper.insert(menu);

        assertThat(grantMapper.selectById(81004L).getSubject()).isEqualTo("hr:ROLE:admin");
        assertThat(userRoleMapper.selectById(81005L).getRoleId()).isEqualTo(81002L);
        assertThat(menuMapper.selectById(81006L).getCode()).isEqualTo("hr.employees");

        AuthzRoleEntity duplicate = new AuthzRoleEntity();
        duplicate.setId(81007L);
        duplicate.setSystemId(81001L);
        duplicate.setCode("admin");
        duplicate.setName("重复管理员");
        duplicate.setEnabled(true);
        duplicate.setCreateTime(1);
        duplicate.setUpdateTime(1);
        assertThatThrownBy(() -> roleMapper.insert(duplicate))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);

        AuthzPermissionSystemEntity secondBuiltin = new AuthzPermissionSystemEntity();
        secondBuiltin.setId(81008L);
        secondBuiltin.setCode("identity-hub-2");
        secondBuiltin.setName("第二个内置系统");
        secondBuiltin.setBuiltin(true);
        secondBuiltin.setEnabled(true);
        secondBuiltin.setCreateTime(1);
        secondBuiltin.setUpdateTime(1);
        assertThatThrownBy(() -> systemMapper.insert(secondBuiltin))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
