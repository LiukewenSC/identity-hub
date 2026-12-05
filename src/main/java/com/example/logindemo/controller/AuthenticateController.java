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
import com.example.logindemo.repository.EnterpriseAuthRepository;
import org.springframework.web.bind.annotation.*;

/**
 * 插件认证端点：内联插件（密码）校验，路径前缀 /api/bff/v2.0/public/authenticate。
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

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  EnterpriseAuthRepository enterpriseAuthRepository) {
        this.pluginRegistry = pluginRegistry;
        this.enterpriseAuthRepository = enterpriseAuthRepository;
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
        if (!auth.isEnabled()) {
            throw new BusinessException(ErrorCode.AUTH_SOURCE_DISABLED);
        }

        // 企业认证源配置通过 authenticationPluginId 映射到实际插件。
        AuthenticationPlugin plugin = pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthenticationPluginId()));

        // 该端点只接受内联认证插件，跳转型插件必须走各自的回调端点。
        if (!(plugin instanceof InlineAuthenticationPlugin inlinePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        // traceId 关联 begin_first_auth 创建的轨迹；clientId 原样交给插件处理。
        AuthRequest authRequest = new AuthRequest(
                request.getTraceId(),
                auth,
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
}
