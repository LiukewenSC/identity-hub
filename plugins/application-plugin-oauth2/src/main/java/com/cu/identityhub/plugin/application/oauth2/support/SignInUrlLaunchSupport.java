package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.net.URI;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 门户启动目标解析（OAuth2/OIDC 共用）：只读取实例私有配置中的 {@code signInUrl} 并做语法校验，
 * 返回登记原值供门户整页跳转，由 SP 自行发起后续授权。
 *
 * <p>故意不复用完整配置解析：门户启动可用性只能取决于这一个可选字段，实例其他配置的损坏
 * 不得连带关闭门户跳转，更不得影响 SP 发起的授权、token 与 userinfo 流程；因此本类对任何
 * 配置问题都只返回空、绝不抛异常，也不回显配置原文。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class SignInUrlLaunchSupport {

    /** 登记 SP 登录入口的配置字段名。 */
    public static final String SIGN_IN_URL_FIELD = "signInUrl";

    private SignInUrlLaunchSupport() {
    }

    /**
     * 解析门户启动目标。
     *
     * @param application 目标应用实例视图（其私有配置原文只在本类内短暂读取）
     * @param objectMapper JSON 解析器
     * @return 登记的合法 signInUrl 原值；缺失、类型不符或语法非法时返回空
     */
    public static Optional<String> resolveLaunchUrl(ApplicationPluginInstanceView application,
                                                    ObjectMapper objectMapper) {
        if (application == null || objectMapper == null
                || application.attributes() == null || application.attributes().isBlank()) {
            return Optional.empty();
        }
        final String raw;
        try {
            JsonNode root = objectMapper.readTree(application.attributes());
            JsonNode node = root == null ? null : root.get(SIGN_IN_URL_FIELD);
            raw = node != null && node.isString() ? node.asString() : null;
        } catch (JacksonException e) {
            // 配置原文损坏按“未登记启动目标”处理：只关门户跳转，不回显原文、不拖垮既有流程。
            return Optional.empty();
        }
        return validate(raw);
    }

    /**
     * 校验候选启动地址：必须是无 userinfo 的绝对 http/https 地址（带 host），
     * 避免把相对路径、危险协议或内嵌凭据的地址当作外跳目标。
     *
     * @param raw 配置中的原始值，可为空
     * @return 校验通过时返回去空白后的原值，否则返回空
     */
    public static Optional<String> validate(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String value = raw.trim();
        final URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null || uri.getUserInfo() != null) {
            return Optional.empty();
        }
        return Optional.of(value);
    }
}
