package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.Assertion;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SamlIdentityExtractorTest {

    private static SamlTestSupport.TestIdentity idp;
    private final SamlIdentityExtractor extractor = new SamlIdentityExtractor();
    private final AuthenticationPluginInstanceView instanceView = new AuthenticationPluginInstanceView(
            "saml", SamlPlugin.SYSTEM_PLUGIN_SAML, "SAML Login", "{}");

    @BeforeAll
    static void setUpIdentity() throws Exception {
        idp = SamlTestSupport.identity("idp-identity-test");
    }

    @Test
    void extractsNameIdAndConfiguredAttribute() {
        Assertion assertion = assertion(true);

        assertThat(extractor.extractNameId(assertion)).isEqualTo("admin");
        assertThat(extractor.extractAttribute(assertion, "displayName")).isEqualTo("Administrator");
        assertThat(extractor.extractAttribute(assertion, "missing")).isNull();
    }

    @Test
    void rejectsMissingNameId() {
        Assertion assertion = assertion(false);

        assertThatThrownBy(() -> extractor.extractNameId(assertion))
                .isInstanceOf(AuthenticationException.class);
    }

    @Test
    void resolvesLocalUserThroughHostCallback() {
        ExternalIdentityResolver resolver = mock(ExternalIdentityResolver.class);
        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator");
        when(resolver.resolve(instanceView, "admin")).thenReturn(Optional.of(principal));

        assertThat(extractor.resolveLocalUser(instanceView, "admin", resolver)).isEqualTo(principal);
    }

    @Test
    void rejectsUnmappedLocalUser() {
        ExternalIdentityResolver resolver = mock(ExternalIdentityResolver.class);
        when(resolver.resolve(instanceView, "missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extractor.resolveLocalUser(instanceView, "missing", resolver))
                .isInstanceOf(AuthenticationException.class);
    }

    private Assertion assertion(boolean includeNameId) {
        SamlTestSupport.ResponseOptions options = new SamlTestSupport.ResponseOptions(idp);
        options.signAssertion = false;
        options.includeNameId = includeNameId;
        return new SamlResponseParser().parse(SamlTestSupport.buildResponse(options))
                .getAssertions().get(0);
    }
}
