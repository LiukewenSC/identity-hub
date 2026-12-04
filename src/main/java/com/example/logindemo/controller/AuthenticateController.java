package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.ValidatePasswordRequest;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.plugin.AuthRequest;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.InlineAuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import com.example.logindemo.repository.UdAccountRepository;
import com.example.logindemo.model.UdAccount;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

/**
 * 插件认证端点：内联插件（密码）校验与 Mock OIDC 登录回调，
 * 路径前缀 /api/bff/v2.0/public/authenticate。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/bff/v2.0/public/authenticate")
public class AuthenticateController {

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** 企业认证源仓储，按路径中的认证源标识加载配置。 */
    private final EnterpriseAuthRepository enterpriseAuthRepository;

    /** 认证轨迹仓储，Mock OIDC 回调时回写认证结果。 */
    private final AuthTraceRepository authTraceRepository;

    /** 用户账号仓储，Mock OIDC 回调时按用户名匹配账号。 */
    private final UdAccountRepository udAccountRepository;

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  EnterpriseAuthRepository enterpriseAuthRepository,
                                  AuthTraceRepository authTraceRepository,
                                  UdAccountRepository udAccountRepository) {
        this.pluginRegistry = pluginRegistry;
        this.enterpriseAuthRepository = enterpriseAuthRepository;
        this.authTraceRepository = authTraceRepository;
        this.udAccountRepository = udAccountRepository;
    }

    /**
     * 内联插件密码校验：按路径中的认证源找到插件，用请求体中的凭据认证。
     * 认证源以路径变量为准，body 中的 enterpriseAuthId 未被读取。
     */
    @PostMapping("/{enterpriseAuthId}/validate_password")
    public ApiResult<AuthResult> validatePassword(
            @PathVariable String enterpriseAuthId,
            @RequestBody ValidatePasswordRequest request) {
        EnterpriseAuth auth = enterpriseAuthRepository.findByEnterpriseAuthId(enterpriseAuthId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND,
                        "Enterprise auth not found: " + enterpriseAuthId));

        // 企业认证源配置通过 authId 映射到实际插件。
        AuthenticationPlugin plugin = pluginRegistry.findByAuthId(auth.getAuthId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthId()));

        // 该端点只接受内联认证插件，跳转型插件必须走各自的回调端点。
        if (!(plugin instanceof InlineAuthenticationPlugin inlinePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        // traceId 关联 begin_first_auth 创建的轨迹；clientId 原样交给插件处理。
        AuthRequest authRequest = new AuthRequest(
                request.getTraceId(),
                enterpriseAuthId,
                request.getUsername(),
                request.getPassword(),
                request.getClientId()
        );

        AuthResult result = inlinePlugin.authenticate(authRequest);
        if (!result.isSuccess()) {
            // 插件认证失败不抛异常，而是按统一响应结构返回错误码与消息。
            return ApiResult.error(result.getErrorCode(), result.getErrorMessage());
        }
        return ApiResult.ok(result);
    }

    /** Mock OIDC 回调：按用户名匹配账号并把 trace 标记为认证成功；仅用于演示跳转型认证。 */
    @PostMapping("/{enterpriseAuthId}/mock_oidc_login")
    public ApiResult<AuthResult> mockOidcLogin(
            @PathVariable String enterpriseAuthId,
            @RequestBody Map<String, String> request) {
        String username = request.get("username");
        String traceId = request.get("traceId");

        // Mock 回调只演示“身份 -> 轨迹”的衔接，不模拟真实 IdP 的授权码或签名校验。
        if (username == null || traceId == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "username and traceId are required");
        }

        Optional<UdAccount> accountOpt = udAccountRepository.findByUsername(username);
        if (accountOpt.isEmpty()) {
            return ApiResult.ok(AuthResult.failure(ErrorCode.USER_NOT_FOUND.getCode(), "User not found: " + username));
        }

        UdAccount account = accountOpt.get();

        // 只有 PENDING 且未过期的轨迹才能被回写；影响行数为 0 说明轨迹无效或已被处理。
        int updated = authTraceRepository.updateAuthResult(
                traceId, account.getUsername(), account.getUuid(), account.getDisplayName(), true);

        if (updated == 0) {
            return ApiResult.ok(AuthResult.failure("TRACE_NOT_FOUND", "Trace not found or already used"));
        }

        return ApiResult.ok(AuthResult.success(account.getUsername(), account.getUuid(), account.getDisplayName()));
    }
}
