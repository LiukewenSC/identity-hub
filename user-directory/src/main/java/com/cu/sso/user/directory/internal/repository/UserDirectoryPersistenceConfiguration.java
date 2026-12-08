package com.cu.sso.user.directory.internal.repository;

import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * user-directory 持久化装配：Mapper 扫描和仓储实现集中在本包，
 * 业务层只通过仓储接口访问数据。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Configuration(proxyBeanMethods = false)
@MapperScan("com.cu.sso.user.directory.internal.mapper")
public class UserDirectoryPersistenceConfiguration {

    @Bean
    public UdUserRepository udUserRepository(UdUserMapper userMapper) {
        return new MybatisUdUserRepository(userMapper);
    }

    @Bean
    public PasswordCredentialRepository passwordCredentialRepository(
            UdUserCredentialMapper credentialMapper, UdUserMapper userMapper) {
        return new MybatisPasswordCredentialRepository(credentialMapper, userMapper);
    }

    @Bean
    public UserManagementRepository userManagementRepository(
            UdUserMapper userMapper,
            UdUserCredentialMapper credentialMapper,
            UdUserDeptMapper userDeptMapper) {
        return new MybatisUserManagementRepository(userMapper, credentialMapper, userDeptMapper);
    }

    @Bean
    public OrganizationRepository organizationRepository(
            UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper) {
        return new MybatisOrganizationRepository(deptMapper, userDeptMapper);
    }
}
