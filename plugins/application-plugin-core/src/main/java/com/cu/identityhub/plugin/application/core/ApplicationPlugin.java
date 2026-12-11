package com.cu.identityhub.plugin.application.core;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginBootstrap;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import java.util.Map;
import java.util.Optional;

/**
 * 应用插件核心 SPI：应用侧协议（OAuth2、OIDC、SAML 等）通过该接口
 * 解析应用、解析授权请求并在登录完成时生成跨站跳转指令。
 *
 * <p>宿主只负责通用授权入口、登录状态机与登录态持久化；插件 MUST NOT
 * 承载宿主的登录流程编排，也 MUST NOT 引用主模块类型。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationPlugin {

    /** 应用协议类型标识，例如 oauth2、oidc、saml。 */
    String applicationPluginId();

    /** 界面展示名称。 */
    String displayName();

    /**
     * 插件配置 schema 的资源位置；默认按插件标识约定，插件可覆盖。
     * 返回空或资源不存在时，未来的应用管理面将该插件的配置描述标记为不可用。
     */
    default String configSchemaLocation() {
        return "META-INF/application-plugin/" + applicationPluginId() + "/schema.json";
    }

    /**
     * 宿主完成库表初始化后回调，供插件准备私有状态结构与读取宿主参数。
     * 默认不做任何事，无私有状态的插件无需覆盖。
     */
    default void initialize(ApplicationPluginBootstrap bootstrap) {
    }

    /**
     * 从授权请求参数中解析目标应用。默认按 {@link #applicationKeyParameterName()}
     * 取应用键，再交给宿主注册表按“插件标识 + 应用键”查询。
     */
    default Optional<ApplicationPluginInstanceView> resolveApplication(
            ApplicationRegistry registry, Map<String, String> parameters) {
        return registry.findByApplicationPluginIdAndKey(
                applicationPluginId(), parameters.get(applicationKeyParameterName()));
    }

    /** 授权请求中承载应用键的参数名；OAuth2/OIDC 默认为 client_id。 */
    default String applicationKeyParameterName() {
        return "client_id";
    }

    /**
     * 校验并解析授权请求。插件 MUST 校验协议必需参数与已登记回调地址，
     * 并把宿主在登录完成时需要的协议材料原样放入返回值的参数列表。
     */
    ParsedAuthorizationRequest parseAuthorizationRequest(
            ApplicationPluginInstanceView application, Map<String, String> parameters);

    /**
     * 登录完成时生成跨站跳转指令。插件在此签发授权码、id_token 或
     * SAMLResponse 等协议凭据，并决定 GET/POST 回跳方式。
     */
    CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session);
}
