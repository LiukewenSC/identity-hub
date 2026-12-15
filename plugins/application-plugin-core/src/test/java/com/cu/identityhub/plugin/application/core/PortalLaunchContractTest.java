package com.cu.identityhub.plugin.application.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 门户启动契约默认行为测试：未覆盖启动能力的插件默认不支持门户启动。
 *
 * @author kewen
 * @since 2026-12-15
 */
class PortalLaunchContractTest {

    @Test
    void defaultPortalLaunchUrlIsEmpty() {
        ApplicationPluginInstanceView application = new ApplicationPluginInstanceView(
                "corp-app", "corp-app-key", "oauth2", "企业应用", "{}");

        assertTrue(minimalPlugin().portalLaunchUrl(application).isEmpty());
    }

    @Test
    void overriddenPortalLaunchUrlReturnsTarget() {
        ApplicationPlugin plugin = new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "saml";
            }

            @Override
            public String displayName() {
                return "SAML";
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application) {
                return Optional.of("/application/saml/authorize?sp=corp-sp");
            }
        };

        ApplicationPluginInstanceView application = new ApplicationPluginInstanceView(
                "corp-saml", "corp-sp", "saml", "企业 SAML 应用", "{}");

        assertEquals(Optional.of("/application/saml/authorize?sp=corp-sp"),
                plugin.portalLaunchUrl(application));
    }

    /** 构造只实现抽象方法的最小插件替身，验证默认启动实现。 */
    private ApplicationPlugin minimalPlugin() {
        return new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "oauth2";
            }

            @Override
            public String displayName() {
                return "OAuth2";
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
