package com.example.logindemo.repository;

import com.example.logindemo.model.EnterpriseAuth;

import java.util.List;
import java.util.Optional;

/**
 * 企业认证源仓储：enterprise_auth 表查询。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface EnterpriseAuthRepository {

    /** 返回所有启用的认证源，按 display_order 升序。 */
    List<EnterpriseAuth> findAll();

    /** 按认证源业务标识查询；不存在返回空 Optional。 */
    Optional<EnterpriseAuth> findByEnterpriseAuthId(String enterpriseAuthId);

    /** 按认证源 UUID 查询；不存在返回空 Optional。 */
    Optional<EnterpriseAuth> findByEnterpriseAuthUuid(String enterpriseAuthUuid);

    /** 更新认证源实例的插件属性。 */
    void updateAuthPluginAttributes(String enterpriseAuthId, String authPluginAttributes);
}
