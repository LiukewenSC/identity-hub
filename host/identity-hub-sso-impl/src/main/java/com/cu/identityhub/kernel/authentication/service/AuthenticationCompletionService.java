package com.cu.identityhub.kernel.authentication.service;

import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.plugin.authentication.core.CredentialAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.VerificationCodeAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.authentication.error.AuthTraceErrors;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.kernel.authentication.support.PluginParamsConverter;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

/**
 * 认证完成编排：宿主独占认证轨迹的核验与回填。
 * 插件只回答"这次认证出了谁"；轨迹回填使用 revision CAS，是认证回调的唯一提交点。
 *
 * @author kewen
 * @since 2026-12-06
 */
@Service
public class AuthenticationCompletionService {

    /** 诊断日志；只记异常类名。 */
    private static final Logger log = LoggerFactory.getLogger(AuthenticationCompletionService.class);

    /** 认证轨迹缓存 Store。 */
    private final AuthTraceStore authTraceStore;

    /** 登录失败服务，认证成功后清空该用户窗口计数。 */
    private final LoginFailureService loginFailureService;

    public AuthenticationCompletionService(AuthTraceStore authTraceStore,
                                           LoginFailureService loginFailureService) {
        this.authTraceStore = authTraceStore;
        this.loginFailureService = loginFailureService;
    }

    /**
     * 完成一次跳转型认证回调：插件解析轨迹标识 -> 宿主核验轨迹 -> 插件求值协议 -> 宿主 CAS 回填轨迹。
     * 轨迹校验先于协议求值，重放或失效的轨迹不会再向 IdP 交换令牌。
     */
    public AuthenticationOutcome completeRedirect(RedirectAuthenticationPlugin plugin,
                                                  AuthenticationPluginInstanceBo auth,
                                                  Map<String, String> parameters, Map<String, String> cookies) {
        RedirectCallbackRequest request = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), parameters, cookies);
        String traceId = plugin.resolveTraceId(request)
                .orElseThrow(() -> new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED));
        CacheEntry<AuthTrace> entry = loadTraceEntry(traceId, plugin.authenticationPluginId(), auth);
        AuthTrace trace = entry.value();

        AuthResult result = plugin.evaluateCallback(request, PluginParamsConverter.toTraceView(trace));
        recordAuthenticated(trace, entry.revision(), result);
        clearFailuresAfterSuccess(result);
        return new AuthenticationOutcome(result, trace.getTraceId(), trace.getLoginStateId());
    }

    /**
     * 请求发送验证码：宿主核验轨迹后交给插件发送，不改变轨迹状态、不回填身份。
     * 该方法不包事务，避免 SMTP 慢调用长期持有数据库连接。
     */
    public int requestVerificationCode(VerificationCodeAuthenticationPlugin plugin,
                                       AuthenticationPluginInstanceBo auth,
                                       String traceId, String destination) {
        AuthTrace trace = loadVerifiableTrace(traceId, plugin.authenticationPluginId(), auth);
        SendVerificationCodeRequest request = new SendVerificationCodeRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), destination);
        return plugin.sendCode(request, PluginParamsConverter.toTraceView(trace));
    }

    /**
     * 完成一次统一凭据认证：宿主核验轨迹后把渠道无关凭据交给插件，
     * 插件自行解释凭据类型与字段；成功后以轨迹 CAS 回填。
     *
     * @param plugin 凭据型插件
     * @param auth   当前认证源实例
     * @param traceId 认证轨迹 ID
     * @param credential 渠道无关凭据
     * @return 认证结果
     */
    public AuthenticationOutcome completeCredential(CredentialAuthenticationPlugin plugin,
                                                    AuthenticationPluginInstanceBo auth,
                                                    String traceId, AuthCredential credential) {
        CacheEntry<AuthTrace> entry = loadTraceEntry(traceId, plugin.authenticationPluginId(), auth);
        AuthTrace trace = entry.value();
        AuthCredentialRequest request = new AuthCredentialRequest(
                traceId, PluginParamsConverter.toAuthenticationPluginInstanceView(auth), credential);
        AuthResult result = plugin.authenticate(request, PluginParamsConverter.toTraceView(trace));
        recordAuthenticated(trace, entry.revision(), result);
        clearFailuresAfterSuccess(result);
        return new AuthenticationOutcome(result, trace.getTraceId(), trace.getLoginStateId());
    }

    /**
     * 定位轨迹并完成归属核验，供只读的发送阶段使用。
     *
     * @throws BusinessException 轨迹不存在、已过期/已认证，或归属不匹配时抛出
     */
    public AuthTrace loadVerifiableTrace(String traceId, String authenticationPluginId,
                                         AuthenticationPluginInstanceBo auth) {
        return loadTraceEntry(traceId, authenticationPluginId, auth).value();
    }

    /**
     * 定位轨迹并返回 revision，供后续 CAS 回填使用。
     *
     * @throws BusinessException 轨迹不存在、已过期/已认证，或归属不匹配时抛出
     */
    public CacheEntry<AuthTrace> loadTraceEntry(String traceId, String authenticationPluginId,
                                                AuthenticationPluginInstanceBo auth) {
        CacheEntry<AuthTrace> entry = authTraceStore.findById(traceId)
                .orElseThrow(() -> new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED));
        AuthTrace trace = entry.value();
        if (trace.getStatus() != TraceStatus.PENDING
                || trace.getExpiresAt() <= Instant.now().getEpochSecond()
                || !authenticationPluginId.equals(trace.getAuthenticationPluginId())
                || !auth.getAuthenticationPluginInstanceId().equals(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED);
        }
        return entry;
    }

    /** 认证成功后清空该用户失败窗口计数；清零故障只记日志，不回滚已成功的认证与轨迹。 */
    private void clearFailuresAfterSuccess(AuthResult result) {
        try {
            loginFailureService.clearFailures(result.principal().userId());
        } catch (RuntimeException e) {
            log.warn("Failed to clear login failures after success: exception={}",
                    e.getClass().getSimpleName());
        }
    }

    /**
     * 把插件返回的身份以 revision CAS 写入认证轨迹；CAS 失败视为认证失败。
     *
     * @throws BusinessException 轨迹已被其他请求修改时抛出
     */
    public void recordAuthenticated(AuthTrace trace, String revision, AuthResult result) {
        trace.setUsername(result.principal().username());
        trace.setUserId(result.principal().userId());
        trace.setDisplayName(result.principal().displayName());
        trace.setOpenId(result.externalSubject());
        trace.setAuthSuccess(true);
        trace.setStatus(TraceStatus.AUTHENTICATED);
        if (!authTraceStore.replace(trace, revision)) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
        }
    }

}
