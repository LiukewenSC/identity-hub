package com.cu.identityhub.plugin.application.core;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 跨边界视图、错误码与 CSRD 结构测试。
 */
class ApplicationPluginContractTest {

    @Test
    void applicationViewsAreImmutableValueObjects() {
        assertFinalFields(ApplicationPluginInstanceView.class);
        assertFinalFields(ApplicationSessionView.class);
    }

    @Test
    void authorizeRequestCopiesParameters() {
        List<KeyValue> parameters = new ArrayList<>();
        parameters.add(new KeyValue("state", "s1"));

        ParsedAuthorizationRequest request = new ParsedAuthorizationRequest("/callback", "GET", parameters);
        parameters.add(new KeyValue("nonce", "n1"));

        assertEquals(1, request.parameters().size());
        assertNotSame(parameters, request.parameters());
    }

    @Test
    void sessionViewFindsFirstParameterValue() {
        ApplicationSessionView session = new ApplicationSessionView(
                new ApplicationPluginInstanceView("app", "client", "oidc", "App", "{}"),
                "LS_1", 1L, "E0001", "SS_1",
                new ParsedAuthorizationRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"), new KeyValue("nonce", "n1"))));

        assertEquals("s1", session.parameter("state"));
        assertEquals("n1", session.parameter("nonce"));
        assertEquals(null, session.parameter("missing"));
    }

    @Test
    void errorCodesHaveStableDefaultWireCodes() {
        assertEquals("INVALID_AUTHORIZATION_REQUEST",
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST.getDefaultCode());
        assertEquals("INVALID_CLIENT", ApplicationPluginErrorCode.INVALID_CLIENT.getDefaultCode());
        assertEquals(ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                new com.cu.identityhub.plugin.application.core.model.ApplicationPluginException(
                        ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE).getErrorCode());
    }

    @Test
    void csrdSupportsGetAndPostShapes() {
        CrossSiteRedirectDirective get = new CrossSiteRedirectDirective(
                "/callback", "GET", List.of(new KeyValue("code", "c1")), List.of());

        CrossSiteRedirectDirective post = new CrossSiteRedirectDirective(
                "/acs", "POST", List.of(), List.of(new KeyValue("SAMLResponse", "r1")));

        assertEquals("GET", get.method());
        assertEquals("c1", get.parameters().get(0).value());
        assertEquals("POST", post.method());
        assertEquals("r1", post.postParameters().get(0).value());
    }

    private void assertFinalFields(Class<?> type) {
        for (Field field : type.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field.getName() + " must be final");
        }
    }
}
