package com.cu.identityhub.host.audit.internal.sanitize;

import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证审计净化的敏感键、PII 掩码、长度与详情上限。
 *
 * @author kewen
 * @since 2026-12-14
 */
class AuditSanitizerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final AuditSanitizer sanitizer = new AuditSanitizer(objectMapper);

    @Test
    void dropsSensitiveKeysAndMasksPii() throws Exception {
        AuditEventCommand command = AuditEventCommand.builder()
                .category(AuditCategory.ADMIN_OP)
                .action("admin.user.updated")
                .outcome(AuditOutcome.SUCCESS)
                .actor(AuditActorType.ADMIN, "7", "管理员")
                .userAgent("x".repeat(800))
                .requestPath("/api/admin/v1/users/7?token=secret#fragment")
                .detail(Map.of(
                        "password", "plain",
                        "accessToken", "token",
                        "clientSecret", "secret",
                        "verificationCode", "123456",
                        "email", "alice@example.com",
                        "phone", "13812345678",
                        "note", "ok"))
                .build();

        AuditEventPayload payload = sanitizer.sanitize(command, 1001L, Instant.parse("2026-12-14T00:00:00Z"));
        JsonNode detail = objectMapper.readTree(payload.detailJson());

        assertThat(detail.has("password")).isFalse();
        assertThat(detail.has("accessToken")).isFalse();
        assertThat(detail.has("clientSecret")).isFalse();
        assertThat(detail.has("verificationCode")).isFalse();
        assertThat(detail.get("email").asText()).isEqualTo("a***@example.com");
        assertThat(detail.get("phone").asText()).isEqualTo("138****5678");
        assertThat(detail.get("note").asText()).isEqualTo("ok");
        assertThat(payload.userAgent()).hasSize(512);
        assertThat(payload.requestPath()).isEqualTo("/api/admin/v1/users/7");
    }

    @Test
    void truncatesOversizedDetail() throws Exception {
        Map<String, Object> detail = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 20; i++) {
            detail.put("note" + i, "y".repeat(1_000));
        }
        AuditEventCommand command = AuditEventCommand.builder()
                .category(AuditCategory.ADMIN_OP)
                .action("admin.user.updated")
                .outcome(AuditOutcome.SUCCESS)
                .detail(detail)
                .build();

        AuditEventPayload payload = sanitizer.sanitize(command, 1002L, Instant.now());

        assertThat(payload.detailJson()).isEqualTo("{\"_truncated\":true}");
    }

    @Test
    void selfReferentialIterableIsTruncatedInsteadOfOverflowing() {
        java.util.List<Object> self = new java.util.ArrayList<>();
        self.add(self);
        AuditEventCommand command = AuditEventCommand.builder()
                .category(AuditCategory.AUTHN)
                .action("authn.first_factor.succeeded")
                .outcome(AuditOutcome.SUCCESS)
                .detail(Map.of("items", self))
                .build();

        AuditEventPayload payload = sanitizer.sanitize(command, 1004L, Instant.now());

        assertThat(payload.detailJson()).contains("[TRUNCATED]");
    }

    @Test
    void dropsExtendedSensitiveKeysAndMasksNumericPhone() throws Exception {
        AuditEventCommand command = AuditEventCommand.builder()
                .category(AuditCategory.AUTHN)
                .action("authn.first_factor.failed")
                .outcome(AuditOutcome.FAILURE)
                .detail(Map.of(
                        "verifyCode", "111111",
                        "otpCode", "222222",
                        "captcha", "3333",
                        "apiKey", "key-1",
                        "privateKey", "key-2",
                        "authCode", "code-1",
                        "pass.word", "plain",
                        "phone", 13812345678L,
                        "note", "ok"))
                .build();

        AuditEventPayload payload = sanitizer.sanitize(command, 1005L, Instant.now());
        JsonNode detail = objectMapper.readTree(payload.detailJson());

        assertThat(detail.has("verifyCode")).isFalse();
        assertThat(detail.has("otpCode")).isFalse();
        assertThat(detail.has("captcha")).isFalse();
        assertThat(detail.has("apiKey")).isFalse();
        assertThat(detail.has("privateKey")).isFalse();
        assertThat(detail.has("authCode")).isFalse();
        assertThat(detail.has("pass.word")).isFalse();
        assertThat(detail.get("phone").asText()).isEqualTo("138****5678");
        assertThat(detail.get("note").asText()).isEqualTo("ok");
    }

    @Test
    void keepsResultCodeAndErrorCode() throws Exception {
        AuditEventCommand command = AuditEventCommand.builder()
                .category(AuditCategory.AUTHN)
                .action("authn.first_factor.failed")
                .outcome(AuditOutcome.FAILURE)
                .resultCode("USER_ERROR_PASSWORD")
                .detail(Map.of("resultCode", "USER_ERROR_PASSWORD", "errorCode", "E1"))
                .build();

        AuditEventPayload payload = sanitizer.sanitize(command, 1003L, Instant.now());
        JsonNode detail = objectMapper.readTree(payload.detailJson());

        assertThat(payload.resultCode()).isEqualTo("USER_ERROR_PASSWORD");
        assertThat(detail.get("resultCode").asText()).isEqualTo("USER_ERROR_PASSWORD");
        assertThat(detail.get("errorCode").asText()).isEqualTo("E1");
    }
}
