package com.cu.identityhub.admin.settings;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyError;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.admin.settings.dto.SigningKeyPluginResp;
import com.cu.identityhub.admin.settings.dto.SigningKeyResp;
import com.cu.identityhub.core.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证签名密钥管理服务的聚合、转发、错误映射和审计日志边界。
 *
 * @author kewen
 * @since 2026-12-10
 */
class SigningKeyAdminServiceTest {

    @Test
    void listsKeysWithPluginDisplayName() {
        SigningKeyAdminTestFixture.FakeKeyManager manager = new SigningKeyAdminTestFixture.FakeKeyManager();
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(manager);

        List<SigningKeyPluginResp> views = service.listKeys();

        assertThat(views).hasSize(1);
        SigningKeyPluginResp plugin = views.get(0);
        assertThat(plugin.pluginDisplayName()).isEqualTo("OpenID Connect");
        assertThat(plugin.displayName()).isEqualTo("OIDC id_token 签名");
        assertThat(plugin.keys()).extracting(SigningKeyResp::keyId)
                .containsExactly("active", "next");
        assertThat(plugin.keys().get(0).publicMaterial()).isEqualTo("public-active");
        assertThat(plugin.toString()).doesNotContain("private");
    }

    @Test
    void forwardsLifecycleOperations() {
        SigningKeyAdminTestFixture.FakeKeyManager manager = new SigningKeyAdminTestFixture.FakeKeyManager();
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(manager);

        assertThat(service.rotate("oidc").status().name()).isEqualTo("NEXT");
        assertThat(service.activate("oidc", "next").status().name())
                .isEqualTo("ACTIVE");
        assertThat(service.disable("oidc", "next").status().name())
                .isEqualTo("DISABLED");
        assertThat(service.destroy("oidc", "next").status().name())
                .isEqualTo("DESTROYED");
        assertThat(service.emergencyRotate("oidc", "PRIVATE_KEY_LEAK").status().name())
                .isEqualTo("ACTIVE");
    }

    @Test
    void requiresEmergencyReason() {
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(
                new SigningKeyAdminTestFixture.FakeKeyManager());

        BusinessException exception = catchThrowableOfType(() ->
                        service.emergencyRotate("oidc", " "),
                BusinessException.class);

        assertThat(exception.getCode()).isEqualTo("SIGNING_KEY_REASON_REQUIRED");
    }

    @Test
    void rejectsUnknownPlugin() {
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(
                new SigningKeyAdminTestFixture.FakeKeyManager());

        BusinessException unknownPlugin = catchThrowableOfType(() ->
                        service.rotate("missing"),
                BusinessException.class);
        assertThat(unknownPlugin.getCode()).isEqualTo("SIGNING_KEY_PLUGIN_NOT_FOUND");
    }

    @Test
    void mapsSigningKeyContractErrors() {
        SigningKeyAdminTestFixture.FakeKeyManager manager = new SigningKeyAdminTestFixture.FakeKeyManager();
        manager.failWith(new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED, "denied"));
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(manager);

        BusinessException exception = catchThrowableOfType(() ->
                        service.rotate("oidc"),
                BusinessException.class);

        assertThat(exception.getCode()).isEqualTo("SIGNING_KEY_OPERATION_NOT_ALLOWED");
    }

    @Test
    void writesStructuredAuditLogWithoutPrivateMaterial() {
        SigningKeyAdminTestFixture.FakeKeyManager manager = new SigningKeyAdminTestFixture.FakeKeyManager();
        SigningKeyAdminService service = SigningKeyAdminTestFixture.service(manager);
        Logger logger = (Logger) LoggerFactory.getLogger(SigningKeyAdminService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            service.rotate("oidc");
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list)
                .anySatisfy(event -> assertThat(event.getFormattedMessage())
                        .contains("action=ROTATE", "pluginId=oidc", "keyId=rotated", "result=SUCCESS")
                        .doesNotContain("private"));
    }
}
