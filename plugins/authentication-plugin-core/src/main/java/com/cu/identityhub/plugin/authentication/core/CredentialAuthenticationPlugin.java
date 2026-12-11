package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;

/**
 * 凭据型认证插件统一契约：宿主只负责轨迹核验、调用插件和回填身份，
 * 凭据类型、字段解释与必填校验全部由插件完成。新增凭据型插件时
 * 不需要修改宿主认证端点或完成编排。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface CredentialAuthenticationPlugin extends AuthenticationPlugin {

    /**
     * 用渠道无关凭据认证用户。插件只判定凭据是否有效并返回身份，
     * 认证轨迹的核验与回填由宿主完成。
     *
     * @param request 轨迹、实例视图与凭据
     * @param trace   宿主已核验通过的认证轨迹只读视图
     * @return 认证成功结果
     * @throws AuthenticationException 认证失败、凭据非法或配置非法时抛出
     */
    AuthResult authenticate(AuthCredentialRequest request, AuthTraceView trace);

    /**
     * 校验凭据类型；不匹配时抛出契约错误。
     *
     * @param request      统一凭据请求
     * @param expectedType 期望的凭据类型
     * @throws AuthenticationException 凭据缺失或类型不匹配时抛出
     */
    static void requireType(AuthCredentialRequest request, String expectedType) {
        if (request == null || request.credential() == null
                || !expectedType.equals(request.credential().type())) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL);
        }
    }

    /**
     * 读取必填凭据字段；缺失或空白时抛出契约错误。
     *
     * @param request 统一凭据请求
     * @param key     字段名
     * @return 字段值
     * @throws AuthenticationException 凭据或字段缺失时抛出
     */
    static String requiredValue(AuthCredentialRequest request, String key) {
        if (request == null || request.credential() == null) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL);
        }
        String value = request.credential().value(key);
        if (value == null || value.isBlank()) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL);
        }
        return value;
    }
}
