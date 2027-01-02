package com.cu.identityhub.plugin.authentication.password;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.plugin.authentication.core.CredentialAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.InlineAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 内置密码认证插件：只接受经公钥加密的密码凭据信封，直接通过基础契约 {@link AsymmetricEncryptionService}
 * 解密并解析载荷，再经宿主回调完成账号查找与口令校验；插件不接触密码哈希与密钥材料。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class PasswordPlugin implements InlineAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_PASSWORD = "system_plugin_password";

    /** 账号密码登录凭据加密使用的逻辑密钥名。 */
    private static final String LOGIN_CREDENTIAL_KEY = "login-credential";

    /** 密码凭据中承载加密凭据信封的字段名。 */
    private static final String ENCRYPTED_CREDENTIAL_FIELD = "encryptedCredential";

    /** 本地账号查找回调。 */
    private final LocalAccountLookup accountLookup;

    /** 口令校验回调。 */
    private final PasswordVerifier passwordVerifier;

    /** 登录失败上报回调：口令不匹配且已定位用户时报告一次。 */
    private final AuthenticationFailureRecorder failureRecorder;

    /** 统一非对称解密契约：由 starter 装配的实现提供，插件不接触密钥材料。 */
    private final AsymmetricEncryptionService encryptionService;

    /** 信封载荷 JSON 解析器。 */
    private final ObjectMapper objectMapper;

    public PasswordPlugin(LocalAccountLookup accountLookup, PasswordVerifier passwordVerifier,
                          AuthenticationFailureRecorder failureRecorder,
                          AsymmetricEncryptionService encryptionService, ObjectMapper objectMapper) {
        this.accountLookup = accountLookup;
        this.passwordVerifier = passwordVerifier;
        this.failureRecorder = failureRecorder;
        this.encryptionService = encryptionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_PASSWORD;
    }

    @Override
    public String displayName() {
        return "Password Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        // 内联插件返回前端密码表单的地址；
        // 前端渲染密码表单后使用公钥加密凭据并 POST 到统一 authenticate 端点。
        return "/frontend/login/#/password?traceId=" + traceId
                + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
    }

    /**
     * 统一凭据认证入口：只接受带加密凭据信封的密码凭据，解密后校验轨迹绑定再进入账号与口令校验。
     *
     * @param request 统一凭据请求
     * @param trace   宿主已核验的认证轨迹只读视图
     * @return 认证结果
     * @throws AuthenticationException 凭据非法、解密失败、轨迹不绑定或账号/口令校验失败时抛出
     */
    @Override
    public AuthResult authenticate(AuthCredentialRequest request, AuthTraceView trace) {
        CredentialAuthenticationPlugin.requireType(request, AuthCredential.TYPE_PASSWORD);
        AuthCredential credential = request.credential();
        // 只接受单一 encryptedCredential 字段，拒绝携带明文账密的降级凭据或附加字段。
        if (credential.values().size() != 1
                || !credential.values().containsKey(ENCRYPTED_CREDENTIAL_FIELD)) {
            throw invalidCredential();
        }
        String encryptedCredential = CredentialAuthenticationPlugin.requiredValue(
                request, ENCRYPTED_CREDENTIAL_FIELD);
        DecryptedCredential decrypted = decryptCredential(encryptedCredential);
        if (decrypted == null) {
            throw invalidCredential();
        }
        // 轨迹绑定必须在验口令之前核：密文内 traceId 与当前轨迹不一致就是跨次重放的冻结信封，
        // 先验口令会让攻击者拿旧信封在任意新轨迹上反复试口令，先核绑定可保证一次信封只在一个轨迹内有效。
        if (trace == null || trace.traceId() == null || !trace.traceId().equals(decrypted.traceId())) {
            throw invalidCredential();
        }
        if (isBlank(decrypted.username()) || isBlank(decrypted.password())) {
            throw invalidCredential();
        }
        return authenticate(new AuthRequest(
                request.traceId(),
                request.authenticationPluginInstanceView(),
                decrypted.username(),
                decrypted.password()), trace);
    }

    /** 查用户、判状态、校验凭据；成功返回数字 ID 和工号。 */
    @Override
    public AuthResult authenticate(AuthRequest request, AuthTraceView trace) {
        // 账号状态门（锁定/停用/归档）放在口令校验之前：
        // 已锁定账号的尝试不进入口令比较，既不消耗失败锁定计数，也不向请求方泄露口令对错。
        LocalAccountView user = accountLookup.findByUsername(request.username()).orElse(null);
        if (user == null) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_NOT_FOUND);
        }
        if (user.locked() || user.temporarilyLocked()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_LOCKED);
        }
        if (!user.enabled()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_NOT_ENABLED);
        }
        if (user.archived()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_ARCHIVED);
        }

        PasswordVerificationOutcome outcome = passwordVerifier.verify(user.userId(), request.password());
        if (outcome == PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_CREDENTIAL_DISABLED);
        }
        if (outcome == PasswordVerificationOutcome.PASSWORD_EXPIRED) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.PASSWORD_EXPIRED);
        }
        if (outcome != PasswordVerificationOutcome.MATCHED) {
            // 只有已定位用户且口令不匹配才计入锁定计数；凭据缺失/过期不计。
            failureRecorder.recordFailure(user.userId());
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_ERROR_PASSWORD);
        }
        return AuthResult.success(user.username(), user.userId(), user.employeeNo(), user.displayName());
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        return false;
    }

    /** 解密信封并解析三个必需字段；任何失败都返回 null，由调用方归一为凭据非法。 */
    private DecryptedCredential decryptCredential(String encryptedCredential) {
        try {
            String json = encryptionService.decryptText(LOGIN_CREDENTIAL_KEY, encryptedCredential);
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                return null;
            }
            String traceId = textField(root, "traceId");
            String username = textField(root, "username");
            String password = textField(root, "password");
            if (traceId == null || username == null || password == null) {
                return null;
            }
            return new DecryptedCredential(traceId, username, password);
        } catch (Exception e) {
            // 解密、密钥缺失、信封篡改或 JSON 非法统一归一，防止密文、明文或底层错误细节外泄。
            return null;
        }
    }

    private String textField(JsonNode root, String fieldName) {
        JsonNode node = root.get(fieldName);
        if (node == null || !node.isString()) {
            return null;
        }
        return node.asString();
    }

    private AuthenticationException invalidCredential() {
        return AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 解密后的密码凭据字段：仅用于本次校验，不写入日志或持久状态。
     *
     * @param traceId  密文绑定的认证轨迹 ID
     * @param username 登录用户名
     * @param password 明文口令
     * @author kewen
     * @since 2026-12-31
     */
    private record DecryptedCredential(String traceId, String username, String password) {
    }
}
