package com.cu.identityhub.plugin.authentication.core.host;

import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import java.util.Optional;

/**
 * 宿主提供的外部主体解析能力：把协议主体（OIDC 的 sub、SAML 的 NameID）
 * 换取本地账号引用。
 *
 * <p>映射到本地账号的哪个字段由宿主按实例配置自行决定，属于宿主内部知识，
 * 不进入插件可见的实例视图，因此插件不会感知字段白名单，也无法拼出查询字段。</p>
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface ExternalIdentityResolver {

    /**
     * 按当前认证源实例配置的映射字段解析本地账号。
     *
     * @param instanceView       当前认证源实例
     * @param externalSubject  协议主体
     * @return 命中的本地账号引用；未命中返回空，宿主不自动建号
     */
    Optional<AuthenticatedPrincipal> resolve(AuthenticationPluginInstanceView instanceView, String externalSubject);
}
