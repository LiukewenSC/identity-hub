package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;

/**
 * 验证码型内联认证插件扩展 SPI：邮箱、短信、通知等“先发送、再校验”的
 * 认证方式实现该接口。它刻意不继承 {@link InlineAuthenticationPlugin}，
 * 避免把验证码塞进密码字段而污染密码端点语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface VerificationCodeAuthenticationPlugin extends AuthenticationPlugin {

    @Override
    default AuthType authType() {
        return AuthType.INLINE;
    }

    /**
     * 发送验证码。宿主已核验轨迹存在、未过期、未消费且插件与实例匹配，
     * 但不会消费轨迹或回填认证身份。
     *
     * @param request 目标地址等发送输入
     * @param trace   本次认证轨迹的只读视图
     * @return 本次发送后的重发冷却秒数，供前端倒计时
     */
    int sendCode(VerificationCodeRequest request, AuthTraceView trace);

    /**
     * 校验验证码。宿主已核验轨迹，插件只负责判定验证码是否有效并返回身份，
     * 认证轨迹的回填由宿主完成。
     *
     * @param request 目标地址与用户提交的验证码
     * @param trace   本次认证轨迹的只读视图
     * @return 认证结果
     */
    AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace);
}
