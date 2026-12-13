package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.host.userdirectory.internal.mapper.UdDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdSettingMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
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
@MapperScan("com.cu.identityhub.host.userdirectory.internal.mapper")
public class UserDirectoryPersistenceConfiguration {

    /**
     * 创建用户账号仓储。
     *
     * @param userMapper 用户 Mapper
     * @return 用户账号仓储
     */
    @Bean
    public UdUserRepository udUserRepository(UdUserMapper userMapper) {
        return new MybatisUdUserRepository(userMapper);
    }

    /**
     * 创建密码凭据仓储。
     *
     * @param credentialMapper 凭据 Mapper
     * @param userMapper       用户 Mapper，用于存在性校验
     * @return 密码凭据仓储
     */
    @Bean
    public PasswordCredentialRepository passwordCredentialRepository(
            UdUserCredentialMapper credentialMapper, UdUserMapper userMapper) {
        return new MybatisPasswordCredentialRepository(credentialMapper, userMapper);
    }

    /**
     * 创建用户管理仓储。
     *
     * @param userMapper       用户 Mapper
     * @param credentialMapper 凭据 Mapper
     * @param userDeptMapper   用户部门关系 Mapper
     * @return 用户管理仓储
     */
    @Bean
    public UserManagementRepository userManagementRepository(
            UdUserMapper userMapper,
            UdUserCredentialMapper credentialMapper,
            UdUserDeptMapper userDeptMapper) {
        return new MybatisUserManagementRepository(userMapper, credentialMapper, userDeptMapper);
    }

    /**
     * 创建通用配置仓储。
     *
     * @param settingMapper 设置 Mapper
     * @return 通用配置仓储
     */
    @Bean
    public UdSettingRepository udSettingRepository(UdSettingMapper settingMapper) {
        return new MybatisUdSettingRepository(settingMapper);
    }

    /**
     * 创建组织机构仓储。
     *
     * @param deptMapper     部门 Mapper
     * @param userDeptMapper 用户部门关系 Mapper
     * @return 组织机构仓储
     */
    @Bean
    public OrganizationRepository organizationRepository(
            UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper) {
        return new MybatisOrganizationRepository(deptMapper, userDeptMapper);
    }
}
