package com.cu.identityhub.plugin.application.core.model;

import java.util.Objects;

/**
 * 插件校验登出请求后的处置结论（插件→宿主方向）：宿主据此先确认或终止会话，
 * 并在终止后按回跳指令把浏览器送回请求方。
 *
 * @param action               处置动作（必填）
 * @param redirectAfterLogout  终止后的回跳指令；为 null 时停在 OP 页面不跳转（插件只生成已校验的目标与参数，写出由宿主执行）
 * @author kewen
 * @since 2026-12-12
 */
public record ParsedLogoutRequest(LogoutAction action,
                                  CrossSiteRedirectDirective redirectAfterLogout) {

    /** 动作必填：缺失动作等于没有结论，宿主无法据此安全处置，尽早失败。 */
    public ParsedLogoutRequest {
        Objects.requireNonNull(action, "logout action must not be null");
    }
}
