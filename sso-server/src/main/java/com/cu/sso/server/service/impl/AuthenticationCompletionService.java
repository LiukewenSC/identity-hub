package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.plugin.PluginParamsConverter;
import com.cu.sso.server.repository.AuthTraceRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证完成编排：宿主独占认证轨迹的核验与回填。
 * 插件只回答"这次认证出了谁"，插件私有状态的写入因为复用宿主数据源而落在同一个事务里，
 * 任一步失败都会连同插件的上下文消费一起回滚。
 *
 * @author kewen
 * @since 2026-12-06
 */
@Service
public class AuthenticationCompletionService {

    /** 认证轨迹仓储，轨迹读写的唯一入口。 */
    private final AuthTraceRepository authTraceRepository;

    public AuthenticationCompletionService(AuthTraceRepository authTraceRepository) {
        this.authTraceRepository = authTraceRepository;
    }

    /**
     * 完成一次跳转型认证回调：插件解析轨迹标识 -> 宿主核验轨迹 -> 插件求值协议 -> 宿主回填轨迹。
     * 轨迹校验先于协议求值，重放或失效的轨迹不会再向 IdP 交换令牌。
     */
    @Transactional
    public AuthResult completeRedirect(RedirectAuthenticationPlugin plugin, AuthenticationPluginInstance auth,
                                       Map<String, String> parameters, Map<String, String> cookies) {
        RedirectCallbackRequest request = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), parameters, cookies);
        String traceId = plugin.resolveTraceId(request)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));
        AuthTrace trace = loadVerifiableTrace(traceId, plugin.authenticationPluginId(), auth);

        AuthResult result = plugin.evaluateCallback(request, PluginParamsConverter.toTraceView(trace));
        if (!result.isSuccess()) {
            return result;
        }
        recordAuthenticated(traceId, result);
        result.setTraceId(trace.getTraceId());
        result.setLoginStateId(trace.getLoginStateId());
        return result;
    }

    /**
     * 完成一次内联认证（如密码）：宿主核验轨迹后交给插件校验凭据，再由宿主回填轨迹。
     * 内联路径的 traceId 由前端直接携带，因此不需要插件解析阶段。
     */
    @Transactional
    public AuthResult completeInline(InlineAuthenticationPlugin plugin, AuthenticationPluginInstance auth,
                                     AuthRequest request) {
        AuthTrace trace = loadVerifiableTrace(request.getTraceId(), plugin.authenticationPluginId(), auth);
        AuthResult result = plugin.authenticate(request, PluginParamsConverter.toTraceView(trace));
        if (!result.isSuccess()) {
            return result;
        }
        recordAuthenticated(trace.getTraceId(), result);
        result.setTraceId(trace.getTraceId());
        result.setLoginStateId(trace.getLoginStateId());
        return result;
    }

    /**
     * 请求发送验证码：宿主核验轨迹后交给插件发送，不消费轨迹、不回填身份。
     * 该方法刻意不包事务，避免 SMTP 慢调用长期持有 SQLite 写事务。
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
     * 完成一次验证码校验：宿主核验轨迹后交给插件校验，成功后在同一事务内回填轨迹。
     * 插件私有挑战状态的消费因此与轨迹回填一起提交或回滚。
     */
    @Transactional
    public AuthResult completeVerificationCode(VerificationCodeAuthenticationPlugin plugin,
                                               AuthenticationPluginInstance auth,
                                               String traceId, String destination, String code) {
        AuthTrace trace = loadVerifiableTrace(traceId, plugin.authenticationPluginId(), auth);
        VerificationCodeRequest request = new VerificationCodeRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(auth), destination, code);
        AuthResult result = plugin.verifyCode(request, PluginParamsConverter.toTraceView(trace));
        if (!result.isSuccess()) {
            return result;
        }
        recordAuthenticated(trace.getTraceId(), result);
        result.setTraceId(trace.getTraceId());
        result.setLoginStateId(trace.getLoginStateId());
        return result;
    }

    /**
     * 定位轨迹并完成归属核验，供内联与跳转型认证共用。
     *
     * @throws BusinessException 轨迹不存在、已过期/已消费，或归属不匹配时抛出
     */
    public AuthTrace loadVerifiableTrace(String traceId, String authenticationPluginId,
                                         AuthenticationPluginInstance auth) {
        AuthTrace trace = authTraceRepository.findById(traceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));
        if (trace.getStatus() != TraceStatus.PENDING
                || trace.getExpiresAt() <= Instant.now().getEpochSecond()
                || !authenticationPluginId.equals(trace.getAuthenticationPluginId())
                || !auth.getAuthenticationPluginInstanceId().equals(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED);
        }
        return trace;
    }

    /**
     * 把插件返回的身份写入认证轨迹；写入失败视为认证失败。
     *
     * @throws BusinessException 轨迹回填未命中时抛出
     */
    public void recordAuthenticated(String traceId, AuthResult result) {
        int updated = authTraceRepository.updateAuthResult(traceId, result.getUsername(),
                result.getUserUuid(), result.getDisplayName(), result.getExternalSubject(), true);
        if (updated != 1) {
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
