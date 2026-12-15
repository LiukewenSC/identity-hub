package com.cu.identityhub.host.userdirectory;

/**
 * 用户头像的业务类型标识：文件域按该值命中内置策略，用户域在绑定校验时用它核对归属。
 *
 * <p>业务类型字符串归拥有它的业务域定义，文件契约只把 bizType 当不透明字符串看待，
 * 新增业务类型在各自域增加常量并配置策略即可，不需要修改文件域。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class UserAvatarBizType {

    /** 用户头像文件的业务类型值。 */
    public static final String USER_AVATAR = "user-avatar";

    private UserAvatarBizType() {
    }
}
