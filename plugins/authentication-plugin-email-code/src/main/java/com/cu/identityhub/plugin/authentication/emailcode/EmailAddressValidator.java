package com.cu.identityhub.plugin.authentication.emailcode;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

/**
 * 邮箱地址校验：拒绝空值、换行注入与无法解析的地址。
 *
 * @author kewen
 * @since 2026-12-07
 */
final class EmailAddressValidator {

    private EmailAddressValidator() {
    }

    /** 判断地址是否为可用的邮箱格式；不查询域名是否存在。 */
    static boolean isValid(String value) {
        if (value == null || value.isBlank()
                || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            return false;
        }
        try {
            new InternetAddress(value, true);
            return true;
        } catch (AddressException e) {
            return false;
        }
    }
}
