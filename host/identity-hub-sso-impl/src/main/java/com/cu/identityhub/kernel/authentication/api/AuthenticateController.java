package com.cu.identityhub.kernel.authentication.api;

import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.CredentialAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.VerificationCodeAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.kernel.authentication.api.dto.AuthenticateReq;
import com.cu.identityhub.kernel.authentication.api.dto.AuthenticateResp;
import com.cu.identityhub.kernel.authentication.api.dto.CredentialReq;
import com.cu.identityhub.kernel.authentication.api.dto.SendVerificationCodeReq;
import com.cu.identityhub.kernel.authentication.api.dto.SendVerificationCodeResp;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationOutcome;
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
    private final AuthenticationSourceQueryService instanceQueryService;

    /** 认证完成编排：轨迹核验、凭据校验与轨迹回填的事务边界都在宿主一侧。 */
    private final AuthenticationCompletionService completionService;

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  AuthenticationSourceQueryService instanceQueryService,
                                  AuthenticationCompletionService completionService) {
        this.pluginRegistry = pluginRegistry;
        this.instanceQueryService = instanceQueryService;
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
    public ApiResult<AuthenticateResp> authenticate(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody AuthenticateReq request) {
        AuthenticationPluginInstanceBo auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof CredentialAuthenticationPlugin credentialPlugin)) {
            throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
        }

        CredentialReq dto = request.credential();
        AuthCredential credential = dto == null
                ? null
                : new AuthCredential(dto.type(), dto.values());
        AuthenticationOutcome outcome = completionService.completeCredential(
                credentialPlugin, auth, request.traceId(), credential);
        AuthResult result = outcome.result();
        return ApiResult.ok(new AuthenticateResp(
                result.principal().username(),
                result.principal().userId(),
                result.principal().employeeNo(),
                result.principal().displayName(),
                outcome.traceId(),
                outcome.loginStateId()));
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
    public ApiResult<SendVerificationCodeResp> sendVerificationCode(
            @PathVariable String authenticationPluginInstanceId,
            @RequestBody SendVerificationCodeReq request) {
        AuthenticationPluginInstanceBo auth = loadEnabledInstance(authenticationPluginInstanceId);
        AuthenticationPlugin plugin = loadPlugin(auth);
        if (!(plugin instanceof VerificationCodeAuthenticationPlugin verificationCodePlugin)) {
            throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
        }

        int resendAfterSeconds = completionService.requestVerificationCode(
                verificationCodePlugin, auth, request.traceId(), request.destination());
        return ApiResult.ok(new SendVerificationCodeResp(resendAfterSeconds));
    }

    /** 按路径加载启用中的认证源实例。 */
    private AuthenticationPluginInstanceBo loadEnabledInstance(String authenticationPluginInstanceId) {
        AuthenticationPluginInstanceBo auth = instanceQueryService.findByIdIncludingDisabled(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!auth.isEnabled()) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }
        return auth;
    }

    /** 按实例关联的插件标识查找已注册插件。 */
    private AuthenticationPlugin loadPlugin(AuthenticationPluginInstanceBo auth) {
        return pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthenticationPluginId()));
    }
}
