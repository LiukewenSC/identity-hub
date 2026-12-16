package com.cu.identityhub.plugin.application.core;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginBootstrap;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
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
     * 插件默认图片的资源位置；默认按插件标识约定，插件可覆盖。
     * 返回空或资源不存在时，宿主将该插件视为无默认图片，实例无自定义图片时回退既有文字展示。
     */
    default String defaultIconLocation() {
        return "META-INF/application-plugin/" + applicationPluginId() + "/default-icon.png";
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

    /**
     * 解析用户门户中该应用的启动目标地址：插件按自身协议与配置决定点击后应跳转到哪里，
     * 宿主与门户只整页跳转到返回值，不解释实例键含义，也不解析插件私有配置。
     *
     * <p>默认实现表示不支持门户启动。覆盖实现须在无法启动（未配置启动信息、配置非法）时
     * 返回空，不得因此抛异常、不得回显私有配置原文；返回的目标若含查询参数，实现须自行完成
     * 参数编码。返回值可是同源相对路径，也可以是绝对地址。宿主只按传输形状拒绝明显不安全
     * 的目标（控制字符与反斜杠、非 http(s) 协议、缺少 host、含内嵌凭据、以 {@code //} 开头），
     * 拒绝时按不支持启动处理；插件仍须自行校验自身目标的合法性，不得依赖宿主兜底。</p>
     *
     * @param application 目标应用实例视图（含插件私有配置原文，宿主不解释）
     * @return 门户启动目标地址；不支持或不可用时返回空
     */
    default Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application) {
        return Optional.empty();
    }

    /**
     * 校验登出请求并返回处置结论：插件内部完成目标应用识别（如按 hint 的 aud 或
     * LogoutRequest 的 Issuer 查注册表）、协议参数校验与会话归属判定；会话的实际终止、
     * 确认页呈现与回跳写出由宿主执行，插件不得接触会话存储与 Cookie。
     * 默认实现表示本插件不支持登出，覆盖实现不得因登出参数非法而泄漏协议材料。
     *
     * @param registry   宿主应用注册表（只返回已启用的实例）
     * @param parameters 登出请求的 query/form 参数（同名取第一个）
     * @param session    宿主会话事实视图（当前用户/会话、issuer、请求方法、是否已确认）
     * @return 处置结论（立即终止或先确认，可附终止后回跳指令）
     * @throws ApplicationPluginException 本插件不支持登出，或请求本身不合法且不可进入确认流程时抛出
     */
    default ParsedLogoutRequest parseLogoutRequest(ApplicationRegistry registry,
                                                     Map<String, String> parameters,
                                                     LogoutSessionView session) {
        // 默认不支持：无登出语义的插件（如 OAuth2）无需实现本方法，统一入口据此归一化拒绝且不终止会话。
        throw new ApplicationPluginException(
                ApplicationPluginErrorCode.UNSUPPORTED_LOGOUT,
                "unsupported_logout",
                "Logout is not supported by this plugin");
    }
}
