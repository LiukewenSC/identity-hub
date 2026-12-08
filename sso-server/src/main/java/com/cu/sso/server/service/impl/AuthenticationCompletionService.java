package com.cu.sso.server.service.impl;

import com.cu.sso.core.cache.CacheEntry;
import com.cu.sso.plugin.core.CredentialAuthenticationPlugin;
import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthCredential;
import com.cu.sso.plugin.core.model.AuthCredentialRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.plugin.PluginParamsConverter;
import com.cu.sso.server.store.AuthTraceStore;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

/**
 * 认证完成编排：宿主独占认证轨迹的核验与回填。
 * 插件只回答"这次认证出了谁"；轨迹回填使用 revision CAS，是认证回调的唯一提交点。
 *
 * @author kewen
 * @since 2026-12-06
 */
@Service
public class AuthenticationCompletionService {

    /** 认证轨迹缓存 Store。 */
    private final AuthTraceStore authTraceStore;

    public AuthenticationCompletionService(AuthTraceStore authTraceStore) {
        this.authTraceStore = authTraceStore;
    }

    /**
     * 完成一次跳转型认证回调：插件解析轨迹标识 -> 宿主核验轨迹 -> 插件求值协议 -> 宿主 CAS 回填轨迹。
     * 轨迹校验先于协议求值，重放或失效的轨迹不会再向 IdP 交换令牌。
     */
    public AuthResult completeRedirect(RedirectAuthenticationPlugin plugin, AuthenticationPluginInstance auth,
                                       Map<String, String> parameters, Map<String, String> cookies) {
        RedirectCallbackRequest request = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), parameters, cookies);
        String traceId = plugin.resolveTraceId(request)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));
        CacheEntry<AuthTrace> entry = loadTraceEntry(traceId, plugin.authenticationPluginId(), auth);
        AuthTrace trace = entry.value();

        AuthResult result = plugin.evaluateCallback(request, PluginParamsConverter.toTraceView(trace));
        if (!result.isSuccess()) {
            return result;
        }
        recordAuthenticated(trace, entry.revision(), result);
        result.setTraceId(trace.getTraceId());
        result.setLoginStateId(trace.getLoginStateId());
        return result;
    }

    /**
     * 请求发送验证码：宿主核验轨迹后交给插件发送，不改变轨迹状态、不回填身份。
     * 该方法不包事务，避免 SMTP 慢调用长期持有数据库连接。
     */
    public int requestVerificationCode(VerificationCodeAuthenticationPlugin plugin,
                                       AuthenticationPluginInstance auth,
                                       String traceId, String destination) {
        AuthTrace trace = loadVerifiableTrace(traceId, plugin.authenticationPluginId(), auth);
        VerificationCodeRequest request = new VerificationCodeRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), destination, null);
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
    public AuthResult completeCredential(CredentialAuthenticationPlugin plugin,
                                         AuthenticationPluginInstance auth,
                                         String traceId, AuthCredential credential) {
        CacheEntry<AuthTrace> entry = loadTraceEntry(traceId, plugin.authenticationPluginId(), auth);
        AuthTrace trace = entry.value();
        AuthCredentialRequest request = new AuthCredentialRequest(
                traceId, PluginParamsConverter.toAuthenticationPluginInstanceView(auth), credential);
        AuthResult result = plugin.authenticate(request, PluginParamsConverter.toTraceView(trace));
        if (!result.isSuccess()) {
            return result;
        }
        recordAuthenticated(trace, entry.revision(), result);
        result.setTraceId(trace.getTraceId());
        result.setLoginStateId(trace.getLoginStateId());
        return result;
    }

    /**
     * 定位轨迹并完成归属核验，供只读的发送阶段使用。
     *
     * @throws BusinessException 轨迹不存在、已过期/已认证，或归属不匹配时抛出
     */
    public AuthTrace loadVerifiableTrace(String traceId, String authenticationPluginId,
                                         AuthenticationPluginInstance auth) {
        return loadTraceEntry(traceId, authenticationPluginId, auth).value();
    }

    /**
     * 定位轨迹并返回 revision，供后续 CAS 回填使用。
     *
     * @throws BusinessException 轨迹不存在、已过期/已认证，或归属不匹配时抛出
     */
    public CacheEntry<AuthTrace> loadTraceEntry(String traceId, String authenticationPluginId,
                                                AuthenticationPluginInstance auth) {
        CacheEntry<AuthTrace> entry = authTraceStore.findById(traceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));
        AuthTrace trace = entry.value();
        if (trace.getStatus() != TraceStatus.PENDING
                || trace.getExpiresAt() <= Instant.now().getEpochSecond()
                || !authenticationPluginId.equals(trace.getAuthenticationPluginId())
                || !auth.getAuthenticationPluginInstanceId().equals(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED);
        }
        return entry;
    }

    /**
     * 把插件返回的身份以 revision CAS 写入认证轨迹；CAS 失败视为认证失败。
     *
     * @throws BusinessException 轨迹已被其他请求修改时抛出
     */
    public void recordAuthenticated(AuthTrace trace, String revision, AuthResult result) {
        trace.setUsername(result.getUsername());
        trace.setUserId(result.getUserId());
        trace.setDisplayName(result.getDisplayName());
        trace.setOpenId(result.getExternalSubject());
        trace.setAuthSuccess(true);
        trace.setStatus(TraceStatus.AUTHENTICATED);
        if (!authTraceStore.replace(trace, revision)) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_FAILED);
        }
    }

    /** 契约异常按插件给出的对外错误码归一为宿主业务异常。 */
    public static BusinessException toBusinessException(AuthenticationPluginException e) {
        return new BusinessException(resolveErrorCode(e.getWireCode()), e.getMessage());
    }

    /** 按错误码字符串匹配既有 ErrorCode，未匹配时退化为通用认证失败。 */
    public static ErrorCode resolveErrorCode(String code) {
        Optional<ErrorCode> matched = Arrays.stream(ErrorCode.values())
                .filter(value -> value.getCode().equals(code))
                .findFirst();
        return matched.orElse(ErrorCode.AUTHENTICATION_FAILED);
    }
}
