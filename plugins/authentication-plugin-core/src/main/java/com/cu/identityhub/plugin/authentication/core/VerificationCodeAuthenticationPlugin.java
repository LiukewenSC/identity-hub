package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;

/**
 * 验证码型内联认证插件扩展 SPI：邮箱、短信、通知等“先发送、再校验”的
 * 认证方式实现该接口。它继承 {@link CredentialAuthenticationPlugin}，
 * 通过默认方法把统一凭据转换为 {@link VerifyVerificationCodeRequest}，
 * 避免把验证码塞进密码字段而污染密码端点语义；发送与校验使用分离的请求类型，
 * 发送阶段不存在验证码字段，校验阶段验证码构造时必填。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface VerificationCodeAuthenticationPlugin extends CredentialAuthenticationPlugin {

    @Override
    default AuthType authType() {
        return AuthType.INLINE;
    }

    /**
     * 把渠道无关的验证码凭据转换为 {@link VerifyVerificationCodeRequest}
     * 并交给现有验证码校验逻辑。
     *
     * @param request 统一凭据请求
     * @param trace   宿主已核验通过的认证轨迹只读视图
     * @return 认证结果
     */
    @Override
    default AuthResult authenticate(AuthCredentialRequest request, AuthTraceView trace) {
        CredentialAuthenticationPlugin.requireType(request, AuthCredential.TYPE_VERIFICATION_CODE);
        // 第二步轨迹携带预期身份时，目标地址由插件按绑定账号现取，不再要求用户输入；
        // 第一步没有预期身份，地址仍是定位账号的唯一依据，必须保持必填，
        // 否则空白地址会绕过各插件既有的地址合法性校验。验证码在两步下都必须由用户提交。
        String destination = trace.expectedUserId() != null
                ? null
                : CredentialAuthenticationPlugin.requiredValue(request, "destination");
        String code = CredentialAuthenticationPlugin.requiredValue(request, "code");
        return verifyCode(new VerifyVerificationCodeRequest(
                request.authenticationPluginInstanceView(),
                destination,
                code), trace);
    }

    /**
     * 发送验证码。宿主已核验轨迹存在、未过期、未消费且插件与实例匹配，
     * 但不会消费轨迹或回填认证身份。
     *
     * @param request 目标地址等发送输入
     * @param trace   本次认证轨迹的只读视图
     * @return 本次发送后的重发冷却秒数，供前端倒计时
     */
    int sendCode(SendVerificationCodeRequest request, AuthTraceView trace);

    /**
     * 校验验证码。宿主已核验轨迹，插件只负责判定验证码是否有效并返回身份，
     * 认证轨迹的回填由宿主完成。
     *
     * @param request 目标地址与用户提交的验证码
     * @param trace   本次认证轨迹的只读视图
     * @return 认证结果
     */
    AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace);
}
