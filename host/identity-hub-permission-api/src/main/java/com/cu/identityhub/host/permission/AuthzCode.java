package com.cu.identityhub.host.permission;

import java.util.regex.Pattern;

/**
 * 授权 code 的统一校验器：权限系统、角色、功能、菜单和操作码共用同一字符规则。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class AuthzCode {

    /** code 最大长度。 */
    public static final int MAX_LENGTH = 64;

    /** 首尾必须是字母或数字，中间允许点、下划线和短横线；不允许冒号。 */
    private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$");

    private AuthzCode() {
    }

    /**
     * 判断 code 是否合法。
     *
     * @param code 待校验 code
     * @return 合法返回 true
     */
    public static boolean isValid(String code) {
        return code != null && PATTERN.matcher(code).matches();
    }

    /**
     * 校验 code，非法时抛出字段级业务异常。
     *
     * @param code  待校验 code
     * @param field 出错字段
     * @return 原 code
     * @throws PermissionException code 为空或格式非法时抛出
     */
    public static String requireValid(String code, String field) {
        if (!isValid(code)) {
            throw new PermissionException(PermissionSystemErrors.INVALID_CODE, field,
                    field + ": INVALID_CODE");
        }
        return code;
    }
}
