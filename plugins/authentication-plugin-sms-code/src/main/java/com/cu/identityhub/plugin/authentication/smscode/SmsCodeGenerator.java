package com.cu.identityhub.plugin.authentication.smscode;

import java.security.SecureRandom;

/**
 * 使用 SecureRandom 生成数字验证码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmsCodeGenerator {

    private final SecureRandom secureRandom;

    public SmsCodeGenerator() {
        this(new SecureRandom());
    }

    SmsCodeGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    /**
     * 生成指定长度的数字验证码，允许前导零。
     *
     * @param length 验证码长度，必须为正数
     * @return 指定长度的数字验证码
     * @throws IllegalArgumentException 长度不大于零时抛出
     */
    public String generate(int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("Verification code length must be positive");
        }
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(secureRandom.nextInt(10));
        }
        return code.toString();
    }
}
