package com.cu.sso.server.authentication.api;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.CredentialAuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthCredential;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.server.authentication.api.dto.AuthenticateRequest;
import com.cu.sso.server.authentication.api.dto.AuthenticateResponse;
import com.cu.sso.server.authentication.api.dto.Credential;
import com.cu.sso.server.authentication.api.dto.SendVerificationCodeRequest;
import com.cu.sso.server.authentication.api.dto.SendVerificationCodeResponse;
import com.cu.sso.server.authentication.error.AuthenticationSourceErrors;
import com.cu.sso.server.error.BusinessException;
import com.cu.sso.server.web.api.ApiResult;
import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;
import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.authentication.service.AuthenticationCompletionService;
import org.springframework.web.bind.annotation.*;

/**
 * 插件认证端点：统一凭据提交与验证码发送。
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
     * 统一凭据提交：宿主只校验插件是否支持凭据认证，凭据类型与字段解释全部交给插件。
     *
     * @param authenticationPluginInstanceId 认证源实例标识
     * @param request 统一凭据请求
     * @return 认证结果
     * @throws BusinessException 认证源或插件不可用，或插件不是凭据型插件时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/authenticate")
    public ApiResult<AuthenticateResponse> authenticate(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody AuthenticateRequest request) {
        AuthenticationPluginInstance auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof CredentialAuthenticationPlugin credentialPlugin)) {
            throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
        }

        Credential dto = request.getCredential();
        AuthCredential credential = dto == null
                ? null
                : new AuthCredential(dto.getType(), dto.getValues());
        AuthResult result = completionService.completeCredential(
                credentialPlugin, auth, request.getTraceId(), credential);
        return ApiResult.ok(new AuthenticateResponse(
                result.getUsername(),
                result.getUserId(),
                result.getEmployeeNo(),
                result.getDisplayName(),
                result.getTraceId(),
                result.getLoginStateId()));
    }

    /**
     * 发送验证码：按路径中的认证源找到验证码插件，校验轨迹后由插件发送。
     * 该端点不消费轨迹，也不建立登录会话。
     *
     * @param authenticationPluginInstanceId 认证源实例标识
     * @param request 发送验证码请求
     * @return 重发冷却时间
     * @throws BusinessException 认证源不存在/未启用，或插件不是验证码插件时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/send_verification_code")
    public ApiResult<SendVerificationCodeResponse> sendVerificationCode(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody SendVerificationCodeRequest request) {
        AuthenticationPluginInstance auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof VerificationCodeAuthenticationPlugin verificationCodePlugin)) {
            throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
        }

        int resendAfterSeconds = completionService.requestVerificationCode(
                verificationCodePlugin, auth, request.getTraceId(), request.getDestination());
        return ApiResult.ok(new SendVerificationCodeResponse(resendAfterSeconds));
    }

    /** 按路径加载启用中的认证源实例。 */
    private AuthenticationPluginInstance loadEnabledInstance(String authenticationPluginInstanceId) {
        AuthenticationPluginInstance auth = instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!auth.isEnabled()) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }
        return auth;
    }

    /** 按实例关联的插件标识查找已注册插件。 */
    private AuthenticationPlugin loadPlugin(AuthenticationPluginInstance auth) {
        return pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthenticationPluginId()));
    }
}
