package com.cu.identityhub.plugin.authentication.saml;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SamlProtocolContextServiceTest {

    private final SamlProtocolContextService service = new SamlProtocolContextService();

    @Test
    void createsUniqueRandomContextBoundToTraceAndTtl() {
        long before = Instant.now().getEpochSecond();
        SamlAuthContext first = service.createContext("trace-1", 3600);
        SamlAuthContext second = service.createContext("trace-2", 3600);
        long after = Instant.now().getEpochSecond();

        assertThat(first.getTraceId()).isEqualTo("trace-1");
        assertThat(first.getState()).isNotBlank();
        assertThat(first.getRequestId()).startsWith("_");
        assertThat(first.getState()).isNotEqualTo(second.getState());
        assertThat(first.getRequestId()).isNotEqualTo(second.getRequestId());
        assertThat(first.getExpiresAt()).isBetween(before + 3599, after + 3600);
        assertThat(first.getCreatedAt()).isBetween(before, after);
    }

    @Test
    void requestIdIsValidXmlNcNamePrefix() {
        String requestId = service.newRequestId();

        assertThat(requestId).startsWith("_");
        assertThat(requestId).matches("_[A-Za-z0-9_-]+");
    }
}
