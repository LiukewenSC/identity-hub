package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.model.AuthCredential;
import com.cu.sso.plugin.core.model.AuthCredentialRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;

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
     * @return 认证结果
     */
    AuthResult authenticate(AuthCredentialRequest request, AuthTraceView trace);

    /**
     * 校验凭据类型；不匹配时抛出契约错误。
     *
     * @param request      统一凭据请求
     * @param expectedType 期望的凭据类型
     * @throws AuthenticationPluginException 凭据缺失或类型不匹配时抛出
     */
    static void requireType(AuthCredentialRequest request, String expectedType) {
        if (request == null || request.getCredential() == null
                || !expectedType.equals(request.getCredential().getType())) {
            throw invalidCredential();
        }
    }

    /**
     * 读取必填凭据字段；缺失或空白时抛出契约错误。
     *
     * @param request 统一凭据请求
     * @param key     字段名
     * @return 字段值
     * @throws AuthenticationPluginException 凭据或字段缺失时抛出
     */
    static String requiredValue(AuthCredentialRequest request, String key) {
        if (request == null || request.getCredential() == null) {
            throw invalidCredential();
        }
        String value = request.getCredential().value(key);
        if (value == null || value.isBlank()) {
            throw invalidCredential();
        }
        return value;
    }

    /** 构造统一的凭据非法异常。 */
    private static AuthenticationPluginException invalidCredential() {
        return new AuthenticationPluginException(
                PluginErrorCode.INVALID_CREDENTIAL, "INVALID_CREDENTIAL");
    }
}
