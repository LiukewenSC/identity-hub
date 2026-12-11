package com.cu.identityhub.host.permission.internal.repository;

import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionGrantMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzMenuMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzPermissionSystemMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzRoleMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzUserRoleMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * permission-system 持久化装配：Mapper 扫描和仓储实现集中在本包，
 * 业务层只通过仓储接口访问数据。
 *
 * @author kewen
 * @since 2026-12-10
 */
@Configuration(proxyBeanMethods = false)
@MapperScan("com.cu.identityhub.host.permission.internal.mapper")
public class PermissionPersistenceConfiguration {

    /**
     * 创建操作目录编解码器。
     *
     * @param objectMapper JSON 处理器
     * @return 操作目录编解码器
     */
    @Bean
    @ConditionalOnMissingBean(OperationCatalogCodec.class)
    public OperationCatalogCodec operationCatalogCodec(ObjectMapper objectMapper) {
        return new OperationCatalogCodec(objectMapper);
    }

    /**
     * 创建授权仓储。
     *
     * @param systemMapper   权限系统 Mapper
     * @param roleMapper     角色 Mapper
     * @param userRoleMapper 用户角色 Mapper
     * @param functionMapper 功能 Mapper
     * @param grantMapper    授权 Mapper
     * @param menuMapper     菜单 Mapper
     * @param operationCodec 操作目录编解码器
     * @return 授权仓储
     */
    @Bean
    @ConditionalOnMissingBean(AuthzRepository.class)
    public AuthzRepository authzRepository(AuthzPermissionSystemMapper systemMapper,
                                           AuthzRoleMapper roleMapper,
                                           AuthzUserRoleMapper userRoleMapper,
                                           AuthzFunctionMapper functionMapper,
                                           AuthzFunctionGrantMapper grantMapper,
                                           AuthzMenuMapper menuMapper,
                                           OperationCatalogCodec operationCodec) {
        return new MybatisAuthzRepository(systemMapper, roleMapper, userRoleMapper, functionMapper,
                grantMapper, menuMapper, operationCodec);
    }
}
