package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 scope 子集校验、协议数据 scope 读取回退与声明映射的统一口径。
 *
 * @author kewen
 * @since 2026-12-16
 */
class OAuth2ScopeSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void grantedScopeDefaultsToAllowlistWhenRequestedBlank() {
        assertThat(OAuth2ScopeSupport.resolveGrantedScope(null, List.of("openid", "profile")))
                .isEqualTo("openid profile");
        assertThat(OAuth2ScopeSupport.resolveGrantedScope("  ", List.of("openid", "profile")))
                .isEqualTo("openid profile");
    }

    @Test
    void grantedScopeAcceptsSubsetOfAllowlist() {
        assertThat(OAuth2ScopeSupport.resolveGrantedScope(
                "profile openid", List.of("openid", "profile", "email")))
                .isEqualTo("profile openid");
    }

    @Test
    void grantedScopeRejectsValueOutsideAllowlistWithInvalidScope() {
        assertThatThrownBy(() -> OAuth2ScopeSupport.resolveGrantedScope(
                "openid admin", List.of("openid", "profile")))
                .isInstanceOfSatisfying(ApplicationPluginException.class, exception ->
                        assertThat(exception.getWireCode()).isEqualTo("invalid_scope"));
    }

    @Test
    void scopeFromProtocolDataReadsStoredScope() {
        assertThat(OAuth2ScopeSupport.scopeFromProtocolData(
                objectMapper, "{\"nonce\":\"n1\",\"scope\":\"openid profile\"}", "openid"))
                .isEqualTo("openid profile");
    }

    @Test
    void scopeFromProtocolDataFallsBackWhenAbsentOrMalformed() {
        assertThat(OAuth2ScopeSupport.scopeFromProtocolData(objectMapper, "{}", "openid profile"))
                .isEqualTo("openid profile");
        assertThat(OAuth2ScopeSupport.scopeFromProtocolData(objectMapper, "not-json", "openid profile"))
                .isEqualTo("openid profile");
        assertThat(OAuth2ScopeSupport.scopeFromProtocolData(objectMapper, null, "openid"))
                .isEqualTo("openid");
    }

    @Test
    void claimGrantedFollowsSharedMappingAndFailsClosedOnBlankScope() {
        assertThat(OAuth2ScopeSupport.isClaimGranted(null, "sub")).isTrue();
        assertThat(OAuth2ScopeSupport.isClaimGranted(null, "email")).isFalse();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid", "employee_no")).isFalse();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid profile", "dept_codes")).isTrue();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid profile", "email")).isFalse();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid email", "email")).isTrue();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid phone", "phone_number")).isTrue();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid phone", "email")).isFalse();
        assertThat(OAuth2ScopeSupport.isClaimGranted("openid profile email phone", "unknown_claim"))
                .isFalse();
    }
}
