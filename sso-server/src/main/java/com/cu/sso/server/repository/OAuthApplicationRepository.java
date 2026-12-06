package com.cu.sso.server.repository;

import com.cu.sso.server.model.OAuthApplication;

import java.util.Optional;

/**
 * OAuth2 应用仓储：oauth_application 表查询。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface OAuthApplicationRepository {

    /** 按客户端 ID 查询应用（token 端点校验客户端身份用）。 */
    Optional<OAuthApplication> findByClientId(String clientId);

    /** 按应用 ID 查询应用（SSO 发起时确定目标应用）。 */
    Optional<OAuthApplication> findByApplicationId(String applicationId);
}
