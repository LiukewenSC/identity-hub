package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.oidc.OidcAuthContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 OIDC 协议随机值与 PKCE S256 challenge。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcProtocolContextServiceTest {

    private final OidcProtocolContextService service = new OidcProtocolContextService();

    @Test
    void createsRandomBoundContextWithExpiry() {
        long before = Instant.now().getEpochSecond();
        OidcAuthContext first = service.createContext("trace-1", 3600);
        OidcAuthContext second = service.createContext("trace-2", 3600);

        assertThat(first.getTraceId()).isEqualTo("trace-1");
        assertThat(first.getState()).isNotBlank().isNotEqualTo(second.getState());
        assertThat(first.getNonce()).isNotBlank().isNotEqualTo(second.getNonce());
        assertThat(first.getCodeVerifier()).isNotBlank().isNotEqualTo(second.getCodeVerifier());
        assertThat(first.getExpiresAt() - first.getCreatedAt()).isEqualTo(3600);
        assertThat(first.getCreatedAt()).isBetween(before, Instant.now().getEpochSecond());
    }

    @Test
    void computesRfc7636S256Challenge() {
        assertThat(service.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
                .isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
    }
}
