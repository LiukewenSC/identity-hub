package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.host.file.internal.config.FileProperties;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略逐字段回退测试：只配类型或只配上限时另一字段回退内置默认，且部分配置不被绑定校验拒绝。
 *
 * @author kewen
 * @since 2026-12-15
 */
class FilePolicyResolverTest {

    @Test
    void policyWithOnlyAllowedContentTypesFallsBackToBuiltinMaxSize() {
        FileProperties properties = new FileProperties();
        FileProperties.Policy policy = new FileProperties.Policy();
        policy.setAllowedContentTypes(List.of("image/png"));
        properties.getPolicies().put("user-avatar", policy);

        Optional<FilePolicy> resolved = new FilePolicyResolver(properties).resolve("user-avatar");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().maxSizeBytes()).isEqualTo(5L * 1024 * 1024);
        assertThat(resolved.get().allowedContentTypes()).containsExactly("image/png");
    }

    @Test
    void policyWithOnlyMaxSizeFallsBackToBuiltinContentTypes() {
        FileProperties properties = new FileProperties();
        FileProperties.Policy policy = new FileProperties.Policy();
        policy.setMaxSizeBytes(1024L);
        properties.getPolicies().put("application-icon", policy);

        Optional<FilePolicy> resolved = new FilePolicyResolver(properties).resolve("application-icon");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().maxSizeBytes()).isEqualTo(1024L);
        assertThat(resolved.get().allowedContentTypes()).containsExactlyInAnyOrder(
                "image/png", "image/jpeg", "image/webp");
    }

    @Test
    void defaultPolicyAppliesToAuthenticationIconWithoutConfiguration() {
        Optional<FilePolicy> resolved =
                new FilePolicyResolver(new FileProperties()).resolve("authentication-icon");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().maxSizeBytes()).isEqualTo(5L * 1024 * 1024);
        assertThat(resolved.get().allowedContentTypes()).containsExactlyInAnyOrder(
                "image/png", "image/jpeg", "image/webp");
    }

    @Test
    void partialPolicyPassesBeanValidation() {
        FileProperties properties = new FileProperties();
        FileProperties.Policy policy = new FileProperties.Policy();
        policy.setAllowedContentTypes(List.of("image/png"));
        properties.getPolicies().put("user-avatar", policy);

        var violations = Validation.buildDefaultValidatorFactory().getValidator().validate(properties);

        assertThat(violations).isEmpty();
    }
}
