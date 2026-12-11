package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;

import java.util.regex.Pattern;

/**
 * 手机号规范化：当前只支持中国大陆 11 位手机号。输入可以带空格、连字符、
 * 括号以及 +86/86 国家码前缀，输出统一为用户目录存储的 11 位规范形式。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class PhoneNumberNormalizer {

    private static final String REGION_CN = "CN";
    private static final Pattern CN_MOBILE = Pattern.compile("^1[3-9]\\d{9}$");

    /**
     * 规范化手机号；格式非法时抛出契约异常，不调用发送通道。
     */
    public String normalize(String rawPhone, String region) {
        if (rawPhone == null || !REGION_CN.equals(region == null ? REGION_CN : region)) {
            throw invalidPhone();
        }

        String digits = rawPhone.replaceAll("[\\s\\-()]", "");
        if (digits.startsWith("+86")) {
            digits = digits.substring(3);
        } else if (digits.startsWith("0086")) {
            digits = digits.substring(4);
        } else if (digits.startsWith("86") && digits.length() == 13) {
            digits = digits.substring(2);
        }

        if (!CN_MOBILE.matcher(digits).matches()) {
            throw invalidPhone();
        }
        return digits;
    }

    /** 判断手机号是否可规范化；不抛出异常。 */
    public boolean isValid(String rawPhone, String region) {
        try {
            normalize(rawPhone, region);
            return true;
        } catch (AuthenticationException e) {
            return false;
        }
    }

    private AuthenticationException invalidPhone() {
        return AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_PHONE_NUMBER);
    }
}
