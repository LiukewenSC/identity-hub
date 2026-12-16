package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;

/**
 * 认证源插件核心 SPI：所有认证方式（密码、OIDC、OTP 等）都实现该接口，
 * 主登录流程只通过该 SPI 与 traceId 同插件交互。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthenticationPlugin {

    /** 插件类型 ID，例如 system_plugin_password。 */
    String authenticationPluginId();

    /** 界面展示名称。 */
    String displayName();

    /** 交互类型：INLINE 在登录页内联渲染表单，REDIRECT 跳转外部 IdP。 */
    AuthType authType();

    /** 为 begin_auth 构造认证入口 URL。 */
    String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri);

    /** 是否支持第一步认证，默认支持。 */
    default boolean supportFirstAuth() {
        return true;
    }

    /** 是否支持第二步认证（2FA），默认不支持。 */
    default boolean supportSecondAuth() {
        return false;
    }

    /**
     * 插件配置 schema 的资源位置；默认按插件标识约定，插件可覆盖。
     * 返回空或资源不存在时，管理面将该插件的配置描述标记为不可用。
     */
    default String configSchemaLocation() {
        return "META-INF/authentication-plugin/" + authenticationPluginId() + "/schema.json";
    }

    /**
     * 插件默认图片的资源位置；默认按插件标识约定，插件可覆盖。
     * 返回空或资源不存在时，宿主将该插件视为无默认图片，实例无自定义图片时回退既有占位展示。
     */
    default String defaultIconLocation() {
        return "META-INF/authentication-plugin/" + authenticationPluginId() + "/default-icon.png";
    }

    /**
     * 宿主完成库表初始化后回调，供插件准备私有状态结构与读取宿主参数。
     * 默认不做任何事，无私有状态的插件无需覆盖。
     */
    default void initialize(PluginBootstrap bootstrap) {
    }
}
