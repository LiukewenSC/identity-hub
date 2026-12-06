package com.cu.sso.server.controller;

import com.cu.sso.server.controller.dto.ValidatePasswordRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.ApiResult;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.server.plugin.PluginViewMapper;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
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

    /** 认证插件实例仓储，按路径中的实例标识加载配置。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    /** 认证完成编排：轨迹核验、凭据校验与轨迹回填的事务边界都在宿主一侧。 */
    private final AuthenticationCompletionService completionService;

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  AuthenticationPluginInstanceRepository instanceRepository,
                                  AuthenticationCompletionService completionService) {
        this.pluginRegistry = pluginRegistry;
        this.instanceRepository = instanceRepository;
        this.completionService = completionService;
    }

    /**
     * 内联插件密码校验：按路径中的认证源找到插件，用请求体中的凭据认证。
     * 认证源以路径变量为准，body 中的 authenticationPluginInstanceId 未被读取。
     */
    @PostMapping("/{authenticationPluginInstanceId}/validate_password")
    public ApiResult<AuthResult> validatePassword(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody ValidatePasswordRequest request) {
        AuthenticationPluginInstance auth = instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!auth.isEnabled()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }

        // 认证插件实例配置通过 authenticationPluginId 映射到实际插件。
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
                PluginViewMapper.toAuthenticationPluginInstanceView(auth),
                request.getUsername(),
                request.getPassword(),
                request.getClientId()
        );

        // 轨迹核验、凭据校验与轨迹回填由宿主在同一事务内编排。
        AuthResult result = completionService.completeInline(inlinePlugin, auth, authRequest);
        if (!result.isSuccess()) {
            // 插件认证失败不抛异常，而是按统一响应结构返回错误码与消息。
            return ApiResult.error(result.getErrorCode(), result.getErrorMessage());
        }
        return ApiResult.ok(result);
    }
}
