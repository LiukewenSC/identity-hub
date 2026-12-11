package com.cu.identityhub.host.authentication;

import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 认证源公开查询能力：供登录编排列出可用认证源与解析回调所属实例。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface AuthenticationSourceQueryService {

    /** 返回全部启用的认证源，按排序值升序。 */
    List<AuthenticationPluginInstanceBo> listEnabled();

    /** 按实例业务标识查询（含禁用），不存在时返回空。 */
    Optional<AuthenticationPluginInstanceBo> findByIdIncludingDisabled(String authenticationPluginInstanceId);
}
