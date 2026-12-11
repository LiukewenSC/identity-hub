package com.cu.identityhub.plugin.authentication.emailcode;

import java.security.SecureRandom;

/**
 * 使用 SecureRandom 生成数字验证码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailCodeGenerator {

    private final SecureRandom secureRandom;

    public EmailCodeGenerator() {
        this(new SecureRandom());
    }

    EmailCodeGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    /**
     * 生成指定长度的数字验证码，允许前导零。
     *
     * @throws IllegalArgumentException 长度不是正数时抛出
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
