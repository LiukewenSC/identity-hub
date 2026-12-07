package com.cu.sso.server.controller;

import com.cu.sso.server.controller.dto.SendVerificationCodeRequest;
import com.cu.sso.server.controller.dto.SendVerificationCodeResponse;
import com.cu.sso.server.controller.dto.ValidatePasswordRequest;
import com.cu.sso.server.controller.dto.ValidateVerificationCodeRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.ApiResult;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.server.plugin.PluginParamsConverter;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
import org.springframework.web.bind.annotation.*;

/**
 * 插件认证端点：内联密码校验与验证码型认证的发送/校验，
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
     *
     * @throws BusinessException 认证源不存在/未启用，或插件不是内联认证插件时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/validate_password")
    public ApiResult<AuthResult> validatePassword(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody ValidatePasswordRequest request) {
        AuthenticationPluginInstance auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);

        // 该端点只接受内联认证插件，跳转型插件必须走各自的回调端点。
        if (!(plugin instanceof InlineAuthenticationPlugin inlinePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        // traceId 关联 begin_first_auth 创建的轨迹；clientId 原样交给插件处理。
        AuthRequest authRequest = new AuthRequest(
                request.getTraceId(),
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth),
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

    /**
     * 发送验证码：按路径中的认证源找到验证码插件，校验轨迹后由插件发送。
     * 该端点不消费轨迹，也不建立登录会话。
     *
     * @throws BusinessException 认证源不存在/未启用，或插件不是验证码插件时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/send_verification_code")
    public ApiResult<SendVerificationCodeResponse> sendVerificationCode(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody SendVerificationCodeRequest request) {
        AuthenticationPluginInstance auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof VerificationCodeAuthenticationPlugin verificationCodePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        int resendAfterSeconds = completionService.requestVerificationCode(
                verificationCodePlugin, auth, request.getTraceId(), request.getEmail());
        return ApiResult.ok(new SendVerificationCodeResponse(resendAfterSeconds));
    }

    /**
     * 校验验证码：宿主核验轨迹后交给插件校验，成功后回填轨迹。
     * 该端点只回填认证结果，登录会话仍由 finish_first_auth 建立。
     *
     * @throws BusinessException 认证源不存在/未启用，或插件不是验证码插件时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/validate_verification_code")
    public ApiResult<AuthResult> validateVerificationCode(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody ValidateVerificationCodeRequest request) {
        AuthenticationPluginInstance auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof VerificationCodeAuthenticationPlugin verificationCodePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        AuthResult result = completionService.completeVerificationCode(
                verificationCodePlugin, auth, request.getTraceId(), request.getEmail(), request.getCode());
        if (!result.isSuccess()) {
            return ApiResult.error(result.getErrorCode(), result.getErrorMessage());
        }
        return ApiResult.ok(result);
    }

    /** 按路径加载启用中的认证源实例。 */
    private AuthenticationPluginInstance loadEnabledInstance(String authenticationPluginInstanceId) {
        AuthenticationPluginInstance auth = instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!auth.isEnabled()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }
        return auth;
    }

    /** 按实例关联的插件标识查找已注册插件。 */
    private AuthenticationPlugin loadPlugin(AuthenticationPluginInstance auth) {
        return pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthenticationPluginId()));
    }
}
