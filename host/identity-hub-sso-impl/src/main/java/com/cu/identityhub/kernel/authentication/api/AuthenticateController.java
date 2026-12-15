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
import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.IdentityHubException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.kernel.audit.AuditRequestContexts;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationOutcome;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    /** 诊断日志；审计构造失败只记异常类，不改变认证结果。 */
    private static final Logger log = LoggerFactory.getLogger(AuthenticateController.class);

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** 认证插件实例仓储，按路径中的实例标识加载配置。 */
    private final AuthenticationSourceQueryService instanceQueryService;

    /** 认证完成编排：轨迹核验、凭据校验与轨迹回填的事务边界都在宿主一侧。 */
    private final AuthenticationCompletionService completionService;

    /** 审计记录入口。 */
    private final AuditRecorder auditRecorder;

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  AuthenticationSourceQueryService instanceQueryService,
                                  AuthenticationCompletionService completionService,
                                  AuditRecorder auditRecorder) {
        this.pluginRegistry = pluginRegistry;
        this.instanceQueryService = instanceQueryService;
        this.completionService = completionService;
        this.auditRecorder = auditRecorder;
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
            @RequestBody AuthenticateReq request,
            HttpServletRequest httpRequest) {
        // 装载与类型校验一并纳入审计范围：禁用/不存在/类型不符的尝试同样要留痕，
        // 失败事件的来源回落到路径标识，实例尚未加载成功时也不丢失。
        AuthenticationPluginInstanceBo auth = null;
        try {
            auth = loadEnabledInstance(authenticationPluginInstanceId);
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
            record(AuditActions.AUTHN_CREDENTIAL_SUCCEEDED, AuditOutcome.SUCCESS, auth,
                    authenticationPluginInstanceId,
                    outcome.traceId(), outcome.loginStateId(),
                    result.principal().userId(), httpRequest, null);
            return ApiResult.ok(new AuthenticateResp(
                    result.principal().username(),
                    result.principal().userId(),
                    result.principal().employeeNo(),
                    result.principal().displayName(),
                    outcome.traceId(),
                    outcome.loginStateId()));
        } catch (IdentityHubException e) {
            record(AuditActions.AUTHN_CREDENTIAL_FAILED, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    request.traceId(), null, null, httpRequest, e.getCode());
            throw e;
        } catch (RuntimeException e) {
            record(AuditActions.AUTHN_CREDENTIAL_FAILED, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    request.traceId(), null, null, httpRequest, "INTERNAL_ERROR");
            throw e;
        }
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
            @RequestBody SendVerificationCodeReq request,
            HttpServletRequest httpRequest) {
        // 与凭据端点同口径：装载失败留痕，非业务 RuntimeException 同样记兜底失败事件。
        AuthenticationPluginInstanceBo auth = null;
        try {
            auth = loadEnabledInstance(authenticationPluginInstanceId);
            AuthenticationPlugin plugin = loadPlugin(auth);
            if (!(plugin instanceof VerificationCodeAuthenticationPlugin verificationCodePlugin)) {
                throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
            }
            int resendAfterSeconds = completionService.requestVerificationCode(
                    verificationCodePlugin, auth, request.traceId(), request.destination());
            record(AuditActions.AUTHN_CODE_SENT, AuditOutcome.SUCCESS, auth,
                    authenticationPluginInstanceId,
                    request.traceId(), null, null, httpRequest, null);
            return ApiResult.ok(new SendVerificationCodeResp(resendAfterSeconds));
        } catch (IdentityHubException e) {
            record(AuditActions.AUTHN_CODE_SENT, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    request.traceId(), null, null, httpRequest, e.getCode());
            throw e;
        } catch (RuntimeException e) {
            record(AuditActions.AUTHN_CODE_SENT, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    request.traceId(), null, null, httpRequest, "INTERNAL_ERROR");
            throw e;
        }
    }

    /** 记录凭据/验证码事件；整体兜底，审计失败不影响认证结果。 */
    private void record(String action, AuditOutcome outcome, AuthenticationPluginInstanceBo auth,
                        String fallbackAuthnSourceInstanceId,
                        String traceId, String loginStateId, Long userId,
                        HttpServletRequest request, String resultCode) {
        try {
            if (auditRecorder == null) {
                return;
            }
            String userIdText = userId == null ? null : String.valueOf(userId);
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(AuditCategory.AUTHN)
                    .action(action)
                    .outcome(outcome)
                    .actor(userId == null ? AuditActorType.ANONYMOUS : AuditActorType.USER, userIdText, null)
                    .target("USER", userIdText, null)
                    .authnSourceInstanceId(auth == null ? fallbackAuthnSourceInstanceId
                            : auth.getAuthenticationPluginInstanceId())
                    .loginStateId(loginStateId)
                    .traceId(traceId)
                    .resultCode(resultCode);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit event ignored: action={}, exception={}", action, e.getClass().getSimpleName());
        }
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
