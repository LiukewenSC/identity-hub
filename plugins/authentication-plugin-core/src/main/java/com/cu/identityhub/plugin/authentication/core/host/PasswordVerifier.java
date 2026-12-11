package com.cu.identityhub.plugin.authentication.core.host;

import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;

/**
 * 宿主提供的口令校验回调：密码哈希只在宿主侧读取与比对，插件只得到校验结论，
 * 凭据缺失或未启用与口令不匹配分别表达，供插件映射既有错误码。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface PasswordVerifier {

    /**
     * 校验指定用户的口令。
     *
     * @param userId   本地用户数字 ID
     * @param password 明文口令（仅本次调用，不落日志）
     * @return 校验结论
     */
    PasswordVerificationOutcome verify(long userId, String password);
}
