package com.cu.sso.application.core;

import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationPluginErrorCode;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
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

        ApplicationAuthorizeRequest request = new ApplicationAuthorizeRequest("/callback", "GET", parameters);
        parameters.add(new KeyValue("nonce", "n1"));

        assertEquals(1, request.getParameters().size());
        assertNotSame(parameters, request.getParameters());
    }

    @Test
    void sessionViewFindsFirstParameterValue() {
        ApplicationSessionView session = new ApplicationSessionView(
                new ApplicationPluginInstanceView("app", "client", "oidc", "App", "{}"),
                "LS_1", 1L, "E0001", "SS_1", "/callback", "GET",
                List.of(new KeyValue("state", "s1"), new KeyValue("nonce", "n1")));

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
                new com.cu.sso.application.core.model.ApplicationPluginException(
                        ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE).getErrorCode());
    }

    @Test
    void csrdSupportsGetAndPostShapes() {
        CrossSiteRedirectDirective get = new CrossSiteRedirectDirective();
        get.setAction("/callback");
        get.setMethod("GET");
        get.setParameters(List.of(new KeyValue("code", "c1")));
        get.setPostParameters(List.of());

        CrossSiteRedirectDirective post = new CrossSiteRedirectDirective();
        post.setAction("/acs");
        post.setMethod("POST");
        post.setParameters(List.of());
        post.setPostParameters(List.of(new KeyValue("SAMLResponse", "r1")));

        assertEquals("GET", get.getMethod());
        assertEquals("c1", get.getParameters().get(0).getValue());
        assertEquals("POST", post.getMethod());
        assertEquals("r1", post.getPostParameters().get(0).getValue());
    }

    private void assertFinalFields(Class<?> type) {
        for (Field field : type.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field.getName() + " must be final");
        }
    }
}
