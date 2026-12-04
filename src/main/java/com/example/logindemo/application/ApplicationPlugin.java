package com.example.logindemo.application;

import com.example.logindemo.model.CrossSiteRedirectDirective;
import com.example.logindemo.model.LoginState;

/**
 * 应用侧插件 SPI：负责登录完成后如何把用户送回 SP。OAuth2 生成授权码跳转，
 * 其他协议（SAML/CAS）可扩展为不同的跨站跳转指令（CSRD）。
 *
 * @author kewen
 * @since 2026-11-26
 */
public interface ApplicationPlugin {

    /** 插件标识（如 oauth2），注册表按该值建立索引。 */
    String getPluginId();

    /** 是否支持生成响应式 CSRD；当前全仓无消费方，属预留能力声明。 */
    boolean supportResponseCsrd();

    /** 生成跨站跳转指令：携带授权码（或协议等价凭据）与 state 把浏览器送回 SP。 */
    CrossSiteRedirectDirective generateCsrd(LoginState loginState,
                                            String applicationUserUuid,
                                            String redirectUri,
                                            String state);
}
